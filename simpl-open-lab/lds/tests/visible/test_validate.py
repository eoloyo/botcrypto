"""Visible — offline structural validation of the mapped SD (AC-001 offline portion, DEC-01).
The authoritative SHACL check against DataSchema.ttl via validation-be is the Step-6 gate."""
import copy
import json
import os
import sys
import unittest

LDS = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
sys.path.insert(0, LDS)
import lds_bridge  # noqa: E402

FIX = os.path.join(LDS, "fixtures", "lds-offers.json")
GATEWAY = {"domain": "lds-bridge.example.eu", "participant": "did:web:lds-bridge.example.eu",
           "contact": "bridge@lds-bridge.example.eu"}
BROKER = "http://localhost:18900/protocol"


def a_corpus():
    with open(FIX) as f:
        return next(o for o in json.load(f) if o["assetId"] == "lds-corpus-europarl-en-fr")


class Validate(unittest.TestCase):
    def setUp(self):
        self.sd = lds_bridge.map_offer(a_corpus(), GATEWAY, BROKER)

    def test_mapped_sd_is_structurally_valid(self):
        ok, errors = lds_bridge.validate_sd(self.sd)
        self.assertTrue(ok, msg=f"unexpected errors: {errors}")
        self.assertEqual(errors, [])

    def test_missing_general_service_properties_rejected(self):
        bad = copy.deepcopy(self.sd)
        del bad["credentialSubject"]["simpl:generalServiceProperties"]
        ok, errors = lds_bridge.validate_sd(bad)
        self.assertFalse(ok)
        self.assertTrue(any("generalServiceProperties" in e for e in errors))

    def test_missing_service_access_point_rejected(self):
        bad = copy.deepcopy(self.sd)
        bad["credentialSubject"]["simpl:generalServiceProperties"]["simpl:serviceAccessPoint"] = {"@value": ""}
        ok, errors = lds_bridge.validate_sd(bad)
        self.assertFalse(ok)
        self.assertTrue(any("serviceAccessPoint" in e for e in errors))

    def test_empty_name_rejected(self):
        bad = copy.deepcopy(self.sd)
        bad["credentialSubject"]["simpl:generalServiceProperties"]["simpl:name"] = ""
        ok, errors = lds_bridge.validate_sd(bad)
        self.assertFalse(ok)


if __name__ == "__main__":
    unittest.main()
