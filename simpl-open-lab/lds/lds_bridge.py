#!/usr/bin/env python3
"""lds_bridge.py — the LDS (European Language Data Space) -> Simpl-Open discovery bridge.

Mirrors the destine_bridge.py precedent: harvest LDS offers, map LanguageDCAT-AP -> simpl:DataOffering,
validate, and keep the Simpl Federated Catalogue in sync.

  lds_bridge.py plan     <out-dir> [--fixture F] [--types CORPUS,MLMODEL]
                         harvest + map + validate; write offers.json, one SD per offer, state.json
  lds_bridge.py sync     <out-dir> [--fixture F] [--catalogue-url U]
                         reconcile against state (NEW/CHANGED/RETRACTED) and publish to the FC
  lds_bridge.py register <out-dir> <mgmt-url>
                         create the EDC asset/policy/contract-definition per offer on the broker/provider
  lds_bridge.py publish  <out-dir> <catalogue-url>
                         POST each generated SD to the Federated Catalogue

Spec/decisions: lds/spec/*.md. Contract: lds/tests/CONTRACT.md. No real LDS endpoint is reachable
in this lab, so harvesting uses a LanguageDCAT-AP fixture behind the Source seam (DEC-02); a real
per-connector DSP CatalogRequest client slots into DspCatalogRequestSource with no mapper change.
"""
import base64
import copy
import hashlib
import json
import os
import sys
import urllib.error
import urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))
SD_TEMPLATE = os.path.join(HERE, "..", "catalogue", "mock-data", "default-sd.json")
DEFAULT_FIXTURE = os.path.join(HERE, "fixtures", "lds-offers.json")

DEFAULT_GATEWAY = {
    "domain": os.environ.get("LDS_GATEWAY_DOMAIN", "lds-bridge.example.eu"),
    "participant": "did:web:" + os.environ.get("LDS_GATEWAY_DOMAIN", "lds-bridge.example.eu"),
    "contact": "bridge@" + os.environ.get("LDS_GATEWAY_DOMAIN", "lds-bridge.example.eu"),
}
DEFAULT_BROKER_DSP = os.environ.get("LDS_BROKER_DSP_URL", "http://localhost:18900/protocol")
CONSUMPTION = "https://w3id.org/edc/v0.0.1/ns/consumption"


# --------------------------------------------------------------------------- helpers

def _pick_lang(value, prefer="en"):
    """A DCAT language-tagged value (dict {lang: str}) or a plain string -> one string."""
    if isinstance(value, dict):
        if not value:
            return ""
        return value.get(prefer) or next(iter(value.values()))
    return value or ""


def _lang_codes(uris):
    """ms:language URIs (or codes) -> short codes, e.g. .../iso639-1/en -> en."""
    out = []
    for u in uris or []:
        out.append(u.rstrip("/").rsplit("/", 1)[-1] if isinstance(u, str) else str(u))
    return out


def _permissions(policy):
    perms = (policy or {}).get("permission", [])
    return perms if isinstance(perms, list) else [perms]


def _coarse_access_policy(policy):
    """ODRL odrl:Set -> a coarse Simpl access-policy string (lossy, advisory; DEC-07)."""
    for perm in _permissions(policy):
        constraints = perm.get("constraint", []) if isinstance(perm, dict) else []
        constraints = constraints if isinstance(constraints, list) else [constraints]
        for c in constraints:
            if isinstance(c, dict) and c.get("rightOperand"):
                return "restricted:" + str(c["rightOperand"])
    return "open"


def sd_id(lds_offer_id, gateway_domain):
    """Deterministic did:web id for an LDS offer (AC-003, DEC-10)."""
    digest = hashlib.sha256(lds_offer_id.encode()).digest()
    token = base64.b32encode(digest).decode().rstrip("=").lower()[:32]
    return "did:web:%s:DataOffering:%s" % (gateway_domain, token)


def raw_hash(raw_offer):
    """Stable content hash over the canonicalised offer, excluding any rawHash key (AC-032)."""
    d = {k: v for k, v in raw_offer.items() if k != "rawHash"}
    return hashlib.sha256(json.dumps(d, sort_keys=True, separators=(",", ":")).encode()).hexdigest()


def _sd_hash(sd):
    return hashlib.sha256(json.dumps(sd, sort_keys=True, separators=(",", ":")).encode()).hexdigest()


# --------------------------------------------------------------------------- mapping (CW-001..011)

def map_offer(raw, gateway=None, broker_dsp_url=None):
    """LanguageDCAT-AP edc:Asset -> simpl:DataOffering self-description (VC dict)."""
    gateway = gateway or DEFAULT_GATEWAY
    broker_dsp_url = broker_dsp_url or DEFAULT_BROKER_DSP
    props = raw.get("properties", {}) or {}
    asset_id = raw.get("assetId", "")
    connector = raw.get("sourceConnectorDspUrl", "")
    lr_type = raw.get("lrType") or props.get("ms:lrType", "")
    codes = _lang_codes(props.get("ms:language", []))
    keywords = props.get("dcat:keyword", []) or []
    fmt = props.get("dcatlds:format") or props.get("ms:mediaType") or ""
    licence = props.get("dct:license") or ""

    title = _pick_lang(props.get("dct:title"))
    base_desc = _pick_lang(props.get("dct:description"))
    provenance = (
        " | Mirrored from LDS (European Language Data Space). "
        "Source offer: %s @ %s. Languages: %s. Keywords: %s. Resource type: %s. "
        "Mirrored for discovery; authoritative terms and licence at LDS."
        % (asset_id, connector, ",".join(codes), "; ".join(keywords), lr_type)
    )

    with open(SD_TEMPLATE) as _tf:
        sd = json.load(_tf)
    cs = sd["credentialSubject"]
    cs["@id"] = sd_id(asset_id, gateway["domain"])
    cs["rdf:type"] = {"@id": "simpl:DataOffering"}

    gsp = cs["simpl:generalServiceProperties"]
    gsp["simpl:name"] = title
    gsp["simpl:description"] = (base_desc + provenance) if base_desc else provenance.lstrip(" |").strip()
    gsp["simpl:inLanguage"] = codes[0] if codes else ""
    gsp["simpl:offeringType"] = "data"
    gsp["simpl:serviceAccessPoint"] = {"@type": "xsd:anyURI", "@value": broker_dsp_url}  # retarget to broker (CW-005)

    cs["simpl:dataProperties"]["simpl:format"] = fmt

    op = cs["simpl:offeringPrice"]
    op["simpl:price"] = {"@type": "xsd:decimal", "@value": "0"}   # enriched default (DEC-08)
    op["simpl:priceType"] = "mirrored"
    op["simpl:currency"] = "EUR"
    op["simpl:license"] = {"@type": "xsd:anyURI", "@value": licence}

    pi = cs["simpl:providerInformation"]
    pi["simpl:contact"] = gateway["contact"]
    pi["simpl:providedBy"] = gateway["participant"]
    pi["simpl:signature"] = gateway["participant"]               # stand-in signer (DEC-06)

    sp = cs["simpl:servicePolicy"]
    sp["simpl:access-policy"] = _coarse_access_policy(raw.get("policy"))
    sp["simpl:usage-policy"] = "advisory; authoritative usage policy enforced at the LDS connector"

    for node in ("simpl:billingSchema", "simpl:contractTemplate", "simpl:slaAgreements"):
        for key in cs.get(node, {}):
            if key.endswith("Document"):
                cs[node][key] = "Mirrored - see LDS terms"
    return sd


def sidecar(raw, gateway=None):
    """Provenance/attribution record kept outside the SD so nothing is lost (AC-004, DEC-05/07/09)."""
    gateway = gateway or DEFAULT_GATEWAY
    props = raw.get("properties", {}) or {}
    lr_type = raw.get("lrType") or props.get("ms:lrType", "")
    return {
        "ldsOfferId": raw.get("assetId", ""),
        "simplSdId": sd_id(raw.get("assetId", ""), gateway["domain"]),
        "name": _pick_lang(props.get("dct:title")),
        "lrType": lr_type,
        "rawHash": raw.get("rawHash") or raw_hash(raw),
        "sourceConnectorDspUrl": raw.get("sourceConnectorDspUrl", ""),
        "dataAddress": raw.get("dataAddress", {}),
        "rawPolicy": raw.get("policy", {}),
        "dropped": {
            "keywords": props.get("dcat:keyword", []) or [],
            "languages": _lang_codes(props.get("ms:language", [])),
            "lrType": lr_type,
            "extra": {k: v for k, v in props.items() if k.startswith("it6:")},
        },
    }


# --------------------------------------------------------------------------- validation (DEC-01)

def _nonempty(v):
    if isinstance(v, dict):
        return bool(v.get("@value", "") or v.get("@id", ""))
    return bool(v)


def validate_sd(sd, mode="structural"):
    """Offline structural check (DEC-01). mode='validation-be' delegates to the real SHACL service."""
    if mode == "validation-be":
        return _validate_remote(sd)
    errors = []
    cs = sd.get("credentialSubject")
    if not cs:
        return False, ["missing credentialSubject"]
    if not str(cs.get("@id", "")).startswith("did:web:"):
        errors.append("credentialSubject @id is not a did:web")
    if cs.get("rdf:type", {}).get("@id") != "simpl:DataOffering":
        errors.append("rdf:type is not simpl:DataOffering")
    if cs.get("dct:conformsTo", {}).get("dct:schemaName") != "DataSchema":
        errors.append("dct:conformsTo.dct:schemaName is not DataSchema")

    gsp = cs.get("simpl:generalServiceProperties")
    if not gsp:
        errors.append("missing simpl:generalServiceProperties")
    else:
        if not _nonempty(gsp.get("simpl:name")):
            errors.append("simpl:name is empty")
        if not _nonempty(gsp.get("simpl:description")):
            errors.append("simpl:description is empty")
        if not _nonempty(gsp.get("simpl:inLanguage")):
            errors.append("simpl:inLanguage is empty")
        if gsp.get("simpl:offeringType") != "data":
            errors.append("simpl:offeringType is not 'data'")
        if not _nonempty(gsp.get("simpl:serviceAccessPoint")):
            errors.append("simpl:serviceAccessPoint has empty @value")

    if not _nonempty(cs.get("simpl:dataProperties", {}).get("simpl:format")):
        errors.append("simpl:dataProperties.simpl:format is empty")

    op = cs.get("simpl:offeringPrice", {})
    if not _nonempty(op.get("simpl:price")):
        errors.append("simpl:offeringPrice.simpl:price is empty")
    if not _nonempty(op.get("simpl:priceType")):
        errors.append("simpl:priceType is empty")
    if not _nonempty(op.get("simpl:currency")):
        errors.append("simpl:currency is empty")

    pi = cs.get("simpl:providerInformation", {})
    for f in ("simpl:providedBy", "simpl:signature", "simpl:contact"):
        if not _nonempty(pi.get(f)):
            errors.append("providerInformation.%s is empty" % f)

    sp = cs.get("simpl:servicePolicy", {})
    for f in ("simpl:access-policy", "simpl:usage-policy"):
        if not _nonempty(sp.get(f)):
            errors.append("servicePolicy.%s is empty" % f)

    return (len(errors) == 0), errors


def _validate_remote(sd, url=None):
    url = url or os.environ.get("VALIDATION_BE_URL", "http://localhost:8083/validate")
    try:
        req = urllib.request.Request(url, data=json.dumps(sd).encode(),
                                     headers={"Content-Type": "application/json"})
        opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))
        opener.open(req, timeout=30).read()
        return True, []
    except urllib.error.HTTPError as e:
        return False, ["validation-be HTTP %s: %r" % (e.code, e.read()[:300])]
    except Exception as e:  # noqa: BLE001
        return False, ["validation-be unreachable: %r" % e]


# --------------------------------------------------------------------------- harvest sources (DEC-02)

class Source:
    """A source of raw LanguageDCAT-AP offers."""
    def fetch(self):
        raise NotImplementedError


class FixtureSource(Source):
    def __init__(self, path=None, types=None):
        self.path = path or DEFAULT_FIXTURE
        self.types = set(types) if types else None

    def fetch(self):
        with open(self.path) as f:
            offers = json.load(f)
        if self.types:
            offers = [o for o in offers if o.get("lrType") in self.types]
        for o in offers:
            o["rawHash"] = raw_hash(o)
        return offers


class DspCatalogRequestSource(Source):
    """SEAM (OP-110, DEC-02): the documented primary mechanism — per-connector DSP CatalogRequest,
    connectors enumerated from the LDS Registry. Wire a real DSP client here with no mapper change."""
    def __init__(self, registry_url=None, connector_urls=None):
        self.registry_url = registry_url
        self.connector_urls = connector_urls or []

    def catalog_request(self, connector_url):
        raise NotImplementedError(
            "per-connector DSP CatalogRequest not wired in this lab (no reachable LDS); see OP-110 / DEC-02")

    def fetch(self):
        raise NotImplementedError(
            "DspCatalogRequestSource is a seam; use FixtureSource in the lab (DEC-02)")


# --------------------------------------------------------------------------- state store (DC-003)

class StateStore:
    def __init__(self, path):
        self.path = path
        self.data = {}
        if os.path.isfile(path):
            with open(path) as f:
                self.data = json.load(f)

    def get(self, lds_offer_id):
        return self.data.get(lds_offer_id)

    def all(self):
        return list(self.data.values())

    def upsert(self, record):
        self.data[record["ldsOfferId"]] = record
        self.save()

    def save(self):
        os.makedirs(os.path.dirname(self.path) or ".", exist_ok=True)
        with open(self.path, "w") as f:
            json.dump(self.data, f, indent=2)


# --------------------------------------------------------------------------- reconcile (US-002)

def reconcile(source, state, out_dir, publisher=None, gateway=None, broker_dsp_url=None):
    gateway = gateway or DEFAULT_GATEWAY
    broker_dsp_url = broker_dsp_url or DEFAULT_BROKER_DSP
    sd_dir = os.path.join(out_dir, "self-descriptions")
    dl_dir = os.path.join(out_dir, "dead-letter")
    os.makedirs(sd_dir, exist_ok=True)
    report = {k: 0 for k in ("new", "changed", "skipped", "retracted", "deadletter", "published")}
    seen = set()
    sidecars = []

    for raw in source.fetch():
        oid = raw.get("assetId", "")
        seen.add(oid)
        prev = state.get(oid)
        rawh = raw.get("rawHash") or raw_hash(raw)
        live_prev = prev and prev.get("status") != "RETRACTED"

        if live_prev and prev.get("rawHash") == rawh:
            report["skipped"] += 1
            sidecars.append(sidecar(raw, gateway))
            continue

        sd = map_offer(raw, gateway, broker_dsp_url)
        ok, errors = validate_sd(sd)
        if not ok:
            os.makedirs(dl_dir, exist_ok=True)
            with open(os.path.join(dl_dir, (oid or "unknown") + ".json"), "w") as f:
                json.dump({"offer": raw, "errors": errors}, f, indent=2)
            report["deadletter"] += 1
            continue

        with open(os.path.join(sd_dir, (oid or "unknown") + ".json"), "w") as f:
            json.dump(sd, f, indent=2)
        if publisher is not None:
            publisher.publish(sd)
            report["published"] += 1

        report["changed" if live_prev else "new"] += 1
        state.upsert({
            "ldsOfferId": oid,
            "simplSdId": sd["credentialSubject"]["@id"],
            "rawHash": rawh,
            "sdHash": _sd_hash(sd),
            "version": (prev["version"] + 1) if live_prev else 1,
            "status": "PUBLISHED",
            "sourceConnectorDspUrl": raw.get("sourceConnectorDspUrl", ""),
            "lrType": raw.get("lrType", ""),
        })
        sidecars.append(sidecar(raw, gateway))

    # RETRACTED: in the store but gone from LDS (AC-012, DEC-04)
    for rec in list(state.all()):
        if rec["ldsOfferId"] not in seen and rec.get("status") != "RETRACTED":
            rec["status"] = "RETRACTED"
            state.upsert(rec)
            report["retracted"] += 1
            if publisher is not None and hasattr(publisher, "withdraw"):
                try:
                    publisher.withdraw(rec["simplSdId"])
                except Exception as e:  # noqa: BLE001
                    sys.stderr.write("withdraw failed for %s: %r\n" % (rec["simplSdId"], e))

    with open(os.path.join(out_dir, "offers.json"), "w") as f:
        json.dump(sidecars, f, indent=2)
    return report


def plan(out_dir, source, gateway=None, broker_dsp_url=None):
    state = StateStore(os.path.join(out_dir, "state.json"))
    return reconcile(source, state, out_dir, publisher=None,
                     gateway=gateway, broker_dsp_url=broker_dsp_url)


# --------------------------------------------------------------------------- FC publisher + connector register

class FcPublisher:
    """Publishes SDs to the Federated Catalogue ingest path (lab 06: catalogue-be POST/GET)."""
    def __init__(self, catalogue_url):
        self.base = catalogue_url.rstrip("/")

    def _call(self, method, path, body=None):
        data = json.dumps(body).encode() if body is not None else None
        req = urllib.request.Request(self.base + path, data=data, method=method,
                                     headers={"Content-Type": "application/json"})
        opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))
        return opener.open(req, timeout=60).read()

    def publish(self, sd):
        self._call("POST", "/self-descriptions", sd)

    def withdraw(self, sd_id):
        # DEC-04: withdraw only if the ingest path exposes it; probe and tolerate absence.
        try:
            self._call("DELETE", "/self-descriptions/" + urllib.request.quote(sd_id, safe=""))
            return True
        except Exception:  # noqa: BLE001
            return False


def _mgmt(base, path, body):
    req = urllib.request.Request(base + path, data=json.dumps(body).encode(),
                                 headers={"Content-Type": "application/json", "x-api-key": "password"})
    opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))
    try:
        opener.open(req, timeout=30).read()
        return "created"
    except urllib.error.HTTPError as e:
        return "exists" if e.code == 409 else "HTTP %s: %r" % (e.code, e.read()[:200])


def register(out_dir, mgmt_url):
    """Create EDC asset/policy/contract-definition per offer on the broker/provider connector
    (mirrors destine_bridge.register). The broker is the Simpl-facing provider for mirrored offers."""
    base = mgmt_url.rstrip("/")
    edc = {"@vocab": "https://w3id.org/edc/v0.0.1/ns/"}
    with open(os.path.join(out_dir, "offers.json")) as f:
        offers = json.load(f)
    print("  policy open-access:", _mgmt(base, "/policydefinitions", {
        "@context": edc, "@id": "open-access",
        "policy": {"@context": "http://www.w3.org/ns/odrl.jsonld", "@type": "Set",
                   "permission": [{"action": "use"}]}}))
    print("  policy lds-consumer:", _mgmt(base, "/policydefinitions", {
        "@context": {**edc, "odrl": "http://www.w3.org/ns/odrl/2/"}, "@id": "lds-consumer",
        "policy": {"@context": "http://www.w3.org/ns/odrl.jsonld", "@type": "Set",
                   "permission": [{"action": "use", "constraint": {
                       "@type": "AtomicConstraint", "leftOperand": CONSUMPTION,
                       "operator": {"@id": "odrl:eq"}, "rightOperand": "CONSUMER"}}]}}))
    for o in offers:
        restricted = o["rawPolicy"] and "restricted" in _coarse_access_policy(o["rawPolicy"])
        print("  asset %s:" % o["ldsOfferId"], _mgmt(base, "/assets", {
            "@context": edc, "@id": o["ldsOfferId"],
            "properties": {"name": o.get("name", ""), "lds:lrType": o["lrType"],
                           "lds:sourceConnector": o["sourceConnectorDspUrl"]},
            "dataAddress": o.get("dataAddress") or {"type": "HttpData", "baseUrl": o["sourceConnectorDspUrl"]}}))
        print("  contract %s:" % o["ldsOfferId"], _mgmt(base, "/contractdefinitions", {
            "@context": edc, "@id": "cdef-" + o["ldsOfferId"], "accessPolicyId": "open-access",
            "contractPolicyId": "lds-consumer" if restricted else "open-access",
            "assetsSelector": [{"@type": "Criterion", "operandLeft": "https://w3id.org/edc/v0.0.1/ns/id",
                                "operator": "=", "operandRight": o["ldsOfferId"]}]}))


def publish(out_dir, catalogue_url):
    pub = FcPublisher(catalogue_url)
    sd_dir = os.path.join(out_dir, "self-descriptions")
    n = 0
    for name in sorted(os.listdir(sd_dir)):
        if name.endswith(".json"):
            with open(os.path.join(sd_dir, name)) as f:
                pub.publish(json.load(f))
            n += 1
            print("  published", name)
    print("%d SDs -> %s" % (n, catalogue_url))


# --------------------------------------------------------------------------- CLI

def _opt(args, flag, default=None):
    return args[args.index(flag) + 1] if flag in args else default


def main(argv):
    if len(argv) >= 3 and argv[1] == "plan":
        out = argv[2]
        types = _opt(argv, "--types")
        src = FixtureSource(_opt(argv, "--fixture"), types.split(",") if types else None)
        print(json.dumps(plan(out, src), indent=2))
    elif len(argv) >= 3 and argv[1] == "sync":
        out = argv[2]
        types = _opt(argv, "--types")
        src = FixtureSource(_opt(argv, "--fixture"), types.split(",") if types else None)
        cat = _opt(argv, "--catalogue-url")
        pub = FcPublisher(cat) if cat else None
        state = StateStore(os.path.join(out, "state.json"))
        print(json.dumps(reconcile(src, state, out, publisher=pub), indent=2))
    elif len(argv) >= 4 and argv[1] == "register":
        register(argv[2], argv[3])
    elif len(argv) >= 4 and argv[1] == "publish":
        publish(argv[2], argv[3])
    else:
        sys.exit(__doc__)


if __name__ == "__main__":
    main(sys.argv)
