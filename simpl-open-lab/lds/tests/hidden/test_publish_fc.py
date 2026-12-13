"""Hidden — publish to the Federated Catalogue (US-001/US-003, AC-002, AC-020/021).

Offline this exercises the publisher CONTRACT against an in-memory FC double (totalCount goes up,
records become 'active', ids present). The authoritative assertion against a real catalogue-be +
xfsc-advsearch is the Step-8 judge run; see tests/MANIFEST.md."""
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


class FcDouble:
    """Stands in for catalogue-be: POST /self-descriptions, GET /self-descriptions."""
    def __init__(self):
        self.records = {}

    def publish(self, sd):
        sid = sd["credentialSubject"]["@id"]
        self.records[sid] = {"id": sid, "status": "active"}

    def withdraw(self, sd_id):
        self.records.pop(sd_id, None)
        return True

    def total_count(self):
        return len(self.records)


class PublishFc(unittest.TestCase):
    def test_publish_increments_total_and_marks_active(self):
        tmp = tempfile.mkdtemp()
        fc = FcDouble()
        state = lds_bridge.StateStore(os.path.join(tmp, "state.json"))
        r = lds_bridge.reconcile(lds_bridge.FixtureSource(FIX), state, os.path.join(tmp, "out"),
                                 publisher=fc, gateway=GATEWAY, broker_dsp_url=BROKER)
        self.assertEqual(r["published"], 3)
        self.assertEqual(fc.total_count(), 3)                       # AC-002
        self.assertTrue(all(rec["status"] == "active" for rec in fc.records.values()))
        for v in state.all():
            self.assertIn(v["simplSdId"], fc.records)               # AC-020: searchable id present


if __name__ == "__main__":
    unittest.main()
