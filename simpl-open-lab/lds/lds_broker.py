#!/usr/bin/env python3
"""lds_broker.py — the LDS<->Simpl broker connector (data plane, HLD phase 4, DEC-03).

A mirrored SD advertises this broker as its serviceAccessPoint, so a Simpl consumer negotiates inside
Simpl trust. On a Simpl-side agreement the broker opens a MATCHING DSP negotiation against the LDS
connector *as an LDS member*, obtains the LDS agreement + transfer, and relays the EDR/data back —
correlating the two sessions (AC-040..043).

No real LDS/EDC trust anchor is reachable in this lab, so the LDS side is a MockLdsConnector; a real
Eclipse EDC connector slots into EdcLdsConnector behind the same seam (same pattern as the harvester's
DspCatalogRequestSource). Run as a service for the pilot:

  lds_broker.py --port 18900 --fixture <lds-offers.json>
"""
import json
import os
import sys
import uuid
import http.server


class BrokerError(Exception):
    pass


# --------------------------------------------------------------------------- LDS connector seam

class LdsConnector:
    def catalog(self):
        raise NotImplementedError

    def negotiate(self, asset_id, policy=None):
        raise NotImplementedError

    def transfer(self, agreement_id):
        raise NotImplementedError

    def fetch_data(self, edr):
        raise NotImplementedError


class MockLdsConnector(LdsConnector):
    """Canned LDS connector over the fixture offers. fail=True simulates an LDS-side failure (AC-043)."""
    def __init__(self, fixture_path, fail=False):
        self.fail = fail
        with open(fixture_path) as f:
            self.offers = {o["assetId"]: o for o in json.load(f)}
        self._agreements = {}  # ldsAgreementId -> assetId

    def catalog(self):
        return list(self.offers.values())

    def negotiate(self, asset_id, policy=None):
        if self.fail:
            raise RuntimeError("LDS connector refused negotiation")
        if asset_id not in self.offers:
            raise RuntimeError("unknown LDS asset %s" % asset_id)
        agreement = "lds-agr-" + uuid.uuid4().hex[:8]
        self._agreements[agreement] = asset_id
        return agreement

    def transfer(self, agreement_id):
        if self.fail:
            raise RuntimeError("LDS connector refused transfer")
        asset_id = self._agreements.get(agreement_id)
        if not asset_id:
            raise RuntimeError("unknown LDS agreement %s" % agreement_id)
        return {"endpoint": "http://localhost:18910/edr/" + agreement_id,
                "authCode": uuid.uuid4().hex, "assetId": asset_id}

    def fetch_data(self, edr):
        asset_id = edr.get("assetId", "")
        offer = self.offers.get(asset_id, {})
        title = ""
        t = offer.get("properties", {}).get("dct:title")
        if isinstance(t, dict):
            title = t.get("en") or next(iter(t.values()), "")
        return ("mirrored LDS data for %s (%s)" % (asset_id, title)).encode()


class EdcLdsConnector(LdsConnector):
    """SEAM (DEC-03): a real Eclipse EDC connector acting as an LDS member. Wire the EDC Management +
    DSP client here; the Broker above is unchanged when this replaces MockLdsConnector."""
    def __init__(self, mgmt_url, dsp_url, api_key=None):
        self.mgmt_url = mgmt_url
        self.dsp_url = dsp_url
        self.api_key = api_key

    def negotiate(self, asset_id, policy=None):
        raise NotImplementedError("real EDC/DSP negotiation not wired in this lab (no reachable LDS)")

    def transfer(self, agreement_id):
        raise NotImplementedError("real EDC/DSP transfer not wired in this lab (no reachable LDS)")

    def fetch_data(self, edr):
        raise NotImplementedError("real EDR data-plane fetch not wired in this lab (no reachable LDS)")


# --------------------------------------------------------------------------- broker

class Broker:
    def __init__(self, lds_connector, state=None):
        self.lds = lds_connector
        self.state = state
        self._by_neg = {}
        self._by_agr = {}

    def _record(self, corr):
        self._by_neg[corr["simplNegotiationId"]] = corr
        self._by_agr[corr["simplAgreementId"]] = corr
        if self.state is not None:
            self.state.setdefault("broker", {})[corr["simplNegotiationId"]] = corr

    def negotiate(self, request):
        """request = {assetId, consumerId, policy?}. Verify Simpl-side (advisory, DEC-07), then
        negotiate in LDS as the LDS member and correlate the two sessions (AC-041/042)."""
        asset_id = request.get("assetId")
        if not asset_id:
            raise BrokerError("negotiate: missing assetId")
        # Simpl-side verification is advisory in this lab (the authoritative policy is LDS-side).
        try:
            lds_neg = self.lds.negotiate(asset_id, request.get("policy"))
        except Exception as e:  # noqa: BLE001 — surface, never hang (AC-043)
            raise BrokerError("LDS negotiation failed: %r" % e)
        corr = {
            "simplNegotiationId": "simpl-neg-" + uuid.uuid4().hex[:8],
            "ldsNegotiationId": lds_neg,
            "ldsAgreementId": lds_neg,
            "simplAgreementId": "simpl-agr-" + uuid.uuid4().hex[:8],
            "assetId": asset_id,
            "consumerId": request.get("consumerId"),
            "transferId": None,
        }
        self._record(corr)
        return {"simplNegotiationId": corr["simplNegotiationId"],
                "ldsNegotiationId": corr["ldsNegotiationId"],
                "simplAgreementId": corr["simplAgreementId"]}

    def transfer(self, simpl_agreement_id):
        corr = self._by_agr.get(simpl_agreement_id)
        if not corr:
            raise BrokerError("transfer: unknown Simpl agreement %s" % simpl_agreement_id)
        try:
            edr = self.lds.transfer(corr["ldsAgreementId"])
            data = self.lds.fetch_data(edr)
        except Exception as e:  # noqa: BLE001
            raise BrokerError("LDS transfer failed: %r" % e)
        corr["transferId"] = "transfer-" + uuid.uuid4().hex[:8]
        return {"transferId": corr["transferId"], "edr": edr,
                "data": data.decode() if isinstance(data, bytes) else data}

    def correlation(self, simpl_negotiation_id):
        return self._by_neg.get(simpl_negotiation_id)


# --------------------------------------------------------------------------- pilot HTTP service

def _server(broker, port):
    class H(http.server.BaseHTTPRequestHandler):
        def _send(self, code, obj):
            body = json.dumps(obj).encode()
            self.send_response(code)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(body)))
            self.send_header("Connection", "close")
            self.end_headers()
            self.wfile.write(body)

        def _body(self):
            n = int(self.headers.get("Content-Length", 0))
            return json.loads(self.rfile.read(n) or b"{}")

        def do_GET(self):
            if self.path.rstrip("/").endswith("/catalog"):
                self._send(200, {"offers": broker.lds.catalog()})
            else:
                self._send(404, {"error": "not found"})

        def do_POST(self):
            try:
                if self.path.endswith("/negotiate"):
                    self._send(200, broker.negotiate(self._body()))
                elif self.path.endswith("/transfer"):
                    self._send(200, broker.transfer(self._body().get("simplAgreementId", "")))
                else:
                    self._send(404, {"error": "not found"})
            except BrokerError as e:
                self._send(409, {"error": str(e)})

        def log_message(self, *a):
            sys.stderr.write("broker: " + (a[0] % a[1:]) + "\n")

    return http.server.HTTPServer(("127.0.0.1", port), H)


def main(argv):
    port = int(argv[argv.index("--port") + 1]) if "--port" in argv else 18900
    fixture = argv[argv.index("--fixture") + 1] if "--fixture" in argv else \
        os.path.join(os.path.dirname(os.path.abspath(__file__)), "fixtures", "lds-offers.json")
    broker = Broker(MockLdsConnector(fixture))
    srv = _server(broker, port)
    sys.stderr.write("lds_broker on http://127.0.0.1:%d (mock LDS; %d offers)\n"
                     % (port, len(broker.lds.offers)))
    srv.serve_forever()


if __name__ == "__main__":
    main(sys.argv)
