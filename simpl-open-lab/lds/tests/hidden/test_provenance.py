"""Hidden — provenance & honest attribution (AC-004, DEC-05/07/08). Nothing dropped is silently
lost: the SD description carries human provenance; the sidecar offers.json retains the raw ODRL and
every dropped field."""
import glob
import json
import os
import sys
import tempfile
import unittest

LDS = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
sys.path.insert(0, LDS)
import lds_bridge  # noqa: E402

FIX = os.path.join(LDS, "fixtures", "lds-offers.json")
GATEWAY = {"domain": "lds-bridge.example.eu", "participant": "did:web:lds-bridge.example.eu",
           "contact": "bridge@lds-bridge.example.eu"}
BROKER = "http://localhost:18900/protocol"


class Provenance(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.mkdtemp()
        self.out = os.path.join(self.tmp, "out")
        lds_bridge.plan(self.out, lds_bridge.FixtureSource(FIX), gateway=GATEWAY, broker_dsp_url=BROKER)
        with open(os.path.join(self.out, "offers.json")) as f:
            self.sidecar = {e["ldsOfferId"]: e for e in json.load(f)}

    def test_raw_odrl_preserved_in_sidecar(self):
        e = self.sidecar["lds-corpus-europarl-en-fr"]
        self.assertEqual(e["sourceConnectorDspUrl"], "http://localhost:18910/protocol")
        self.assertIn("permission", e["rawPolicy"])  # the authoritative ODRL is kept verbatim

    def test_dropped_fields_preserved(self):
        e = self.sidecar["lds-corpus-europarl-en-fr"]
        self.assertIn("parliament", " ".join(e["dropped"]["keywords"]).lower())
        self.assertEqual(e["dropped"]["lrType"], "CORPUS")
        self.assertEqual(e["dropped"]["languages"], ["en", "fr"])
        # model-card (it6:*) terms on the MLMODEL offer survive in the sidecar extras
        m = self.sidecar["lds-mlmodel-ner-multi"]
        extra_keys = " ".join(m["dropped"].get("extra", {}).keys())
        self.assertIn("it6:", extra_keys)

    def test_sd_description_carries_mirrored_provenance(self):
        files = glob.glob(os.path.join(self.out, "self-descriptions", "*.json"))
        self.assertTrue(files)
        found = False
        for p in files:
            with open(p) as f:
                sd = json.load(f)
            d = sd["credentialSubject"]["simpl:generalServiceProperties"]["simpl:description"]
            if "Mirrored from LDS" in d:
                found = True
        self.assertTrue(found)


if __name__ == "__main__":
    unittest.main()
