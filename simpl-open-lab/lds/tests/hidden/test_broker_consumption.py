"""Hidden — brokered cross-trust consumption (US-005, AC-040..043, DEC-03).
Exercised against the mock LDS connector; a real EDC connector slots in behind the same seam."""
import os
import sys
import unittest

LDS = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
sys.path.insert(0, LDS)
import lds_broker  # noqa: E402

FIX = os.path.join(LDS, "fixtures", "lds-offers.json")
ASSET = "lds-corpus-europarl-en-fr"


class BrokerConsumption(unittest.TestCase):
    def test_two_session_negotiation_and_relay(self):
        broker = lds_broker.Broker(lds_broker.MockLdsConnector(FIX))
        neg = broker.negotiate({"assetId": ASSET, "consumerId": "did:web:consumer.simpl.example"})
        self.assertIn("simplNegotiationId", neg)
        self.assertIn("ldsNegotiationId", neg)
        self.assertIn("simplAgreementId", neg)

        # the two trust frameworks are correlated (AC-042)
        corr = broker.correlation(neg["simplNegotiationId"])
        self.assertEqual(corr["ldsNegotiationId"], neg["ldsNegotiationId"])

        out = broker.transfer(neg["simplAgreementId"])
        self.assertIn("transferId", out)
        self.assertTrue(out["data"], "relayed data should be non-empty")
        self.assertIn("edr", out)
        # transferId now correlated across both sessions (AC-042)
        self.assertEqual(broker.correlation(neg["simplNegotiationId"])["transferId"], out["transferId"])

    def test_lds_side_failure_surfaces_not_hangs_ac043(self):
        broker = lds_broker.Broker(lds_broker.MockLdsConnector(FIX, fail=True))
        with self.assertRaises(lds_broker.BrokerError):
            broker.negotiate({"assetId": ASSET, "consumerId": "did:web:consumer.simpl.example"})

    def test_real_edc_connector_is_a_seam(self):
        conn = lds_broker.EdcLdsConnector(mgmt_url="http://localhost:19193/management",
                                          dsp_url="http://localhost:18910/protocol")
        self.assertIsInstance(conn, lds_broker.LdsConnector)
        with self.assertRaises(NotImplementedError):
            conn.negotiate(ASSET)


if __name__ == "__main__":
    unittest.main()
