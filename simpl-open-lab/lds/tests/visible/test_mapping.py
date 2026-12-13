"""Visible — the LanguageDCAT-AP -> simpl:DataOffering crosswalk (CW-001..011), against the
REAL shipped simpl:DataOffering fields. Traces to spec/01-frozen-input.md and spec/03-decisions.md."""
import json
import os
import sys
import unittest

LDS = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
sys.path.insert(0, LDS)
import lds_bridge  # noqa: E402

FIX = os.path.join(LDS, "fixtures", "lds-offers.json")
GATEWAY = {"domain": "lds-bridge.example.eu",
           "participant": "did:web:lds-bridge.example.eu",
           "contact": "bridge@lds-bridge.example.eu"}
BROKER = "http://localhost:18900/protocol"


def load():
    with open(FIX) as f:
        offers = {o["assetId"]: o for o in json.load(f)}
    return offers


class Mapping(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.offers = load()
        cls.corpus = lds_bridge.map_offer(cls.offers["lds-corpus-europarl-en-fr"], GATEWAY, BROKER)
        cls.cs = cls.corpus["credentialSubject"]

    def gsp(self):
        return self.cs["simpl:generalServiceProperties"]

    def test_type_and_conformsto(self):
        self.assertEqual(self.cs["rdf:type"]["@id"], "simpl:DataOffering")
        self.assertEqual(self.cs["dct:conformsTo"]["dct:schemaName"], "DataSchema")
        self.assertEqual(self.corpus["type"], "VerifiableCredential")

    def test_deterministic_id_ac003(self):
        again = lds_bridge.map_offer(self.offers["lds-corpus-europarl-en-fr"], GATEWAY, BROKER)
        self.assertEqual(self.cs["@id"], again["credentialSubject"]["@id"])
        self.assertTrue(self.cs["@id"].startswith("did:web:lds-bridge.example.eu:DataOffering:"))
        other = lds_bridge.map_offer(self.offers["lds-corpus-eurlex-de"], GATEWAY, BROKER)
        self.assertNotEqual(self.cs["@id"], other["credentialSubject"]["@id"])

    def test_name_cw001(self):
        self.assertEqual(self.gsp()["simpl:name"], "Europarl parallel corpus EN-FR")

    def test_description_provenance_cw002_cw010_ac004(self):
        d = self.gsp()["simpl:description"]
        self.assertIn("Sentence-aligned", d)                 # base description (CW-002)
        self.assertIn("Mirrored from LDS", d)                # mirrored marking (DEC-08)
        self.assertIn("lds-corpus-europarl-en-fr", d)        # original offer id (AC-004)
        self.assertIn("localhost:18910", d)                  # source connector (AC-004)
        self.assertIn("CORPUS", d)                           # dropped lrType preserved (CW-010)
        self.assertIn("parliament", d.lower())               # dropped keyword preserved (CW-010)
        self.assertIn("en,fr", d.replace(" ", ""))           # full language list preserved (DEC-09)

    def test_inlanguage_cw003(self):
        self.assertEqual(self.gsp()["simpl:inLanguage"], "en")  # primary, flattened

    def test_offeringtype_cw004(self):
        self.assertEqual(self.gsp()["simpl:offeringType"], "data")

    def test_service_access_point_is_broker_cw005(self):
        self.assertEqual(self.gsp()["simpl:serviceAccessPoint"]["@value"], BROKER)

    def test_format_cw006(self):
        self.assertEqual(self.cs["simpl:dataProperties"]["simpl:format"], "application/tmx+xml")

    def test_price_enriched_cw009_dec08(self):
        op = self.cs["simpl:offeringPrice"]
        self.assertEqual(op["simpl:price"]["@value"], "0")
        self.assertEqual(op["simpl:priceType"], "mirrored")
        self.assertEqual(op["simpl:currency"], "EUR")
        self.assertEqual(op["simpl:license"]["@value"], "https://creativecommons.org/licenses/by/4.0/")

    def test_provider_enriched_cw008(self):
        pi = self.cs["simpl:providerInformation"]
        self.assertEqual(pi["simpl:providedBy"], GATEWAY["participant"])
        self.assertEqual(pi["simpl:signature"], GATEWAY["participant"])
        self.assertEqual(pi["simpl:contact"], GATEWAY["contact"])

    def test_policy_coarsened_cw007_dec07(self):
        sp = self.cs["simpl:servicePolicy"]
        self.assertIn("CONSUMER", sp["simpl:access-policy"])      # restricted:CONSUMER
        self.assertIn("advisory", sp["simpl:usage-policy"].lower())

    def test_open_policy_second_offer(self):
        sd = lds_bridge.map_offer(self.offers["lds-corpus-eurlex-de"], GATEWAY, BROKER)
        self.assertEqual(sd["credentialSubject"]["simpl:servicePolicy"]["simpl:access-policy"], "open")

    def test_mirrored_contract_templates_cw011(self):
        for node in ("simpl:billingSchema", "simpl:contractTemplate", "simpl:slaAgreements"):
            doc = next(v for k, v in self.cs[node].items() if k.endswith("Document"))
            self.assertIn("Mirrored", doc)


if __name__ == "__main__":
    unittest.main()
