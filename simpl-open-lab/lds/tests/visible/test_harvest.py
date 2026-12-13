"""Visible — harvester + idempotency (US-004, AC-032, DEC-02)."""
import copy
import os
import sys
import unittest

LDS = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
sys.path.insert(0, LDS)
import lds_bridge  # noqa: E402

FIX = os.path.join(LDS, "fixtures", "lds-offers.json")


class Harvest(unittest.TestCase):
    def test_fixture_source_fetches_all(self):
        offers = lds_bridge.FixtureSource(FIX).fetch()
        self.assertEqual(len(offers), 3)
        for o in offers:
            self.assertIn("assetId", o)
            self.assertIn("rawHash", o)

    def test_type_filter(self):
        corpora = lds_bridge.FixtureSource(FIX, types=["CORPUS"]).fetch()
        self.assertEqual(len(corpora), 2)
        self.assertTrue(all(o["lrType"] == "CORPUS" for o in corpora))

    def test_raw_hash_stable_and_excludes_itself(self):
        o = lds_bridge.FixtureSource(FIX).fetch()[0]
        h1 = lds_bridge.raw_hash(o)
        # recomputing over an offer that already carries rawHash must not change the hash
        self.assertEqual(h1, lds_bridge.raw_hash(o))
        self.assertEqual(h1, o["rawHash"])

    def test_raw_hash_changes_on_content_change(self):
        o = copy.deepcopy(lds_bridge.FixtureSource(FIX).fetch()[0])
        o.pop("rawHash", None)
        before = lds_bridge.raw_hash(o)
        o["properties"]["dct:title"]["en"] = "Changed title"
        self.assertNotEqual(before, lds_bridge.raw_hash(o))

    def test_dsp_catalog_request_is_a_recognised_seam(self):
        src = lds_bridge.DspCatalogRequestSource(registry_url="http://localhost:18910/registry")
        self.assertIsInstance(src, lds_bridge.Source)
        with self.assertRaises(NotImplementedError):
            src.fetch()


if __name__ == "__main__":
    unittest.main()
