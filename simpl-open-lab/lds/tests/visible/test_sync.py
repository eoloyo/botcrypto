"""Visible — the sync/reconciler state machine NEW -> PUBLISHED -> (CHANGED -> REPUBLISHED) ->
RETRACTED (US-002, AC-010..014, DEC-04)."""
import copy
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


class FakePublisher:
    def __init__(self):
        self.published = []
        self.withdrawn = []

    def publish(self, sd):
        self.published.append(sd["credentialSubject"]["@id"])

    def withdraw(self, sd_id):
        self.withdrawn.append(sd_id)
        return True


def load_offers():
    with open(FIX) as f:
        return json.load(f)


class Sync(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.mkdtemp()
        self.out = os.path.join(self.tmp, "out")
        self.state = lds_bridge.StateStore(os.path.join(self.tmp, "state.json"))

    def src_from(self, offers):
        p = os.path.join(self.tmp, "offers_in.json")
        with open(p, "w") as f:
            json.dump(offers, f)
        return lds_bridge.FixtureSource(p)

    def reconcile(self, offers, pub):
        return lds_bridge.reconcile(self.src_from(offers), self.state, self.out,
                                    publisher=pub, gateway=GATEWAY, broker_dsp_url=BROKER)

    def test_new_then_skip_then_change_then_retract(self):
        offers = load_offers()
        pub = FakePublisher()

        # NEW: all three published (AC-002 via publisher contract)
        r1 = self.reconcile(offers, pub)
        self.assertEqual(r1["new"], 3)
        self.assertEqual(r1["published"], 3)
        self.assertEqual(len(pub.published), 3)
        self.assertEqual(len([v for v in self.state.all() if v["status"] == "PUBLISHED"]), 3)
        self.assertTrue(os.path.isdir(os.path.join(self.out, "self-descriptions")))

        # UNCHANGED: all skipped (AC-010)
        pub2 = FakePublisher()
        r2 = self.reconcile(offers, pub2)
        self.assertEqual(r2["skipped"], 3)
        self.assertEqual(r2["new"], 0)
        self.assertEqual(len(pub2.published), 0)

        # CHANGED: one offer's content changes -> republished as a new version (AC-011)
        changed = copy.deepcopy(offers)
        changed[0]["properties"]["dct:description"]["en"] = "Revised description."
        pub3 = FakePublisher()
        r3 = self.reconcile(changed, pub3)
        self.assertEqual(r3["changed"], 1)
        self.assertEqual(r3["skipped"], 2)
        rec = self.state.get(changed[0]["assetId"])
        self.assertEqual(rec["version"], 2)
        self.assertEqual(len(pub3.published), 1)

        # RETRACTED: an offer disappears from LDS (AC-012, DEC-04)
        remaining = changed[1:]
        pub4 = FakePublisher()
        r4 = self.reconcile(remaining, pub4)
        self.assertEqual(r4["retracted"], 1)
        self.assertEqual(self.state.get(changed[0]["assetId"])["status"], "RETRACTED")
        self.assertIn(rec["simplSdId"], pub4.withdrawn)

    def test_invalid_offer_dead_lettered_not_aborting(self):
        offers = load_offers()
        offers.append({"assetId": "lds-broken", "lrType": "CORPUS",
                       "sourceConnectorDspUrl": "http://localhost:18910/protocol",
                       "properties": {}, "policy": {}, "dataAddress": {}})
        pub = FakePublisher()
        r = self.reconcile(offers, pub)
        # the broken one is dead-lettered; the 3 good ones still publish (AC-014)
        self.assertEqual(r["deadletter"], 1)
        self.assertEqual(r["published"], 3)
        self.assertTrue(os.path.isfile(os.path.join(self.out, "dead-letter", "lds-broken.json")))
        self.assertNotIn("lds-broken", [v for v in self.state.all()])


if __name__ == "__main__":
    unittest.main()
