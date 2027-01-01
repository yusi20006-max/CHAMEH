"""Unit tests for the Content Rights Registry (stdlib unittest only)."""
import ast
import json
import sqlite3
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from registry import (Registry, RegistryError, Status, parse_status,
                      resolve_contract_status)

SEED = Path(__file__).resolve().parents[1] / "seed_sources.json"


class RegistryTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.reg = Registry(Path(self.tmp.name) / "r.sqlite3")
        self.reg.add_poet("hafez", "حافظ")
        self.reg.add_collection("ghazal", "hafez", "غزلیات")
        self.reg.add_work("w1", "hafez", "غزل ۱", collection_id="ghazal")
        self.reg.add_evidence("ev1", "publisher_page", "صفحهٔ ناشر",
                              source_ref="publisher.example/edition",
                              observed_at="2027-01-01", stance="supports")
        self.reg.add_evidence("ev-bad", "other", "بدون منبع")

    def tearDown(self):
        self.reg.close()
        self.tmp.cleanup()

    def assess(self, scope_type, scope_id, status, kind="poem_text", **kw):
        return self.reg.assess(
            f"as-{scope_type}-{scope_id}-{kind}-{status}-{len(self.reg.list('assessments'))}",
            scope_type, scope_id, kind, status, rationale="دلیل ثبت‌شده",
            assessor="tester", evidence_ids=["ev1"], **kw)

    # -- fail-closed rules (#64) -----------------------------------------
    def test_unknown_by_default_and_not_publishable(self):
        r = self.reg.evaluate([("poet", "hafez"), ("work", "w1")], "poem_text")
        self.assertEqual(r["status"], "unknown")
        self.assertFalse(r["publishable"])

    def test_only_approved_statuses_publish(self):
        for status, publishable in [
                ("approved", True), ("approved_with_conditions", True),
                ("pending_review", False), ("needs_review", False),
                ("restricted", False), ("rejected", False), ("unknown", False)]:
            self.assertEqual(parse_status(status).publishable, publishable, status)

    def test_approval_does_not_inherit_from_poet_to_work(self):
        self.assess("poet", "hafez", "approved")
        r = self.reg.evaluate([("poet", "hafez"), ("work", "w1")], "poem_text")
        self.assertEqual(r["status"], "unknown")
        self.assertFalse(r["publishable"])

    def test_approval_does_not_cross_content_kinds(self):
        self.assess("work", "w1", "approved", kind="poem_text")
        for kind in ("image", "audio", "commentary", "ai_summary"):
            r = self.reg.evaluate([("work", "w1")], kind)
            self.assertEqual(r["status"], "unknown", kind)
            self.assertFalse(r["publishable"], kind)

    def test_broader_restriction_blocks_exact_approval(self):
        self.assess("poet", "hafez", "restricted")
        self.assess("work", "w1", "approved")
        r = self.reg.evaluate([("poet", "hafez"), ("work", "w1")], "poem_text")
        self.assertEqual(r["status"], "restricted")
        self.assertFalse(r["publishable"])

    def test_exact_approval_publishes_and_conditions_required(self):
        with self.assertRaises(RegistryError):
            self.assess("work", "w1", "approved_with_conditions")
        self.assess("work", "w1", "approved_with_conditions",
                    conditions="فقط غیرتجاری با انتساب")
        r = self.reg.evaluate([("poet", "hafez"), ("work", "w1")], "poem_text")
        self.assertTrue(r["publishable"])
        self.assertIn("غیرتجاری", r["conditions"])

    def test_latest_decision_wins_deterministically(self):
        self.assess("work", "w1", "approved")
        self.assess("work", "w1", "rejected")
        r = self.reg.evaluate([("work", "w1")], "poem_text")
        self.assertEqual(r["status"], "rejected")

    def test_manual_override_distinct_and_expires(self):
        self.assess("work", "w1", "pending_review")
        self.reg.manual_override("work", "w1", "poem_text", "restricted",
                                 rationale="شکایت موقت", decided_by="owner",
                                 expires_at="2027-02-01T00:00:00+00:00",
                                 decided_at="2027-01-15T00:00:00+00:00")
        r = self.reg.evaluate([("work", "w1")], "poem_text",
                              at="2027-01-20T00:00:00+00:00")
        self.assertEqual((r["status"], r["decision_kind"]),
                         ("restricted", "manual_override"))
        r = self.reg.evaluate([("work", "w1")], "poem_text",
                              at="2027-03-01T00:00:00+00:00")
        self.assertEqual(r["status"], "pending_review")  # expired override ignored
        with self.assertRaises(RegistryError):
            self.reg.manual_override("work", "w1", "poem_text", "approved",
                                     rationale="", decided_by="owner",
                                     expires_at="2027-02-01")

    # -- evidence & provenance (#63) --------------------------------------
    def test_assessment_requires_traceable_evidence(self):
        with self.assertRaises(RegistryError):
            self.reg.assess("x1", "work", "w1", "poem_text", "approved",
                            rationale="r", assessor="t", evidence_ids=[])
        with self.assertRaises(RegistryError):  # no source_ref/observed_at
            self.reg.assess("x2", "work", "w1", "poem_text", "approved",
                            rationale="r", assessor="t", evidence_ids=["ev-bad"])
        with self.assertRaises(RegistryError):  # missing evidence
            self.reg.assess("x3", "work", "w1", "poem_text", "approved",
                            rationale="r", assessor="t", evidence_ids=["nope"])

    def test_conflicting_evidence_is_kept(self):
        self.reg.add_evidence("ev2", "takedown_notice", "اعلامیهٔ حذف",
                              source_ref="publisher.example/takedown",
                              observed_at="2027-01-02", stance="contradicts",
                              link_status="broken")
        self.assertEqual(self.reg.get("evidence", "ev2")["stance"], "contradicts")
        self.assertIsNotNone(self.reg.get("evidence", "ev1"))

    def test_licence_scope_separates_software_from_content(self):
        self.reg.add_license("lic-api", "API terms", applies_to="api")
        self.reg.add_license("lic-content", "CC BY-NC-SA 4.0", applies_to="dataset",
                             conditions="non-commercial")
        self.assertEqual(self.reg.get("licenses", "lic-api")["applies_to"], "api")

    # -- storage, history, migration (#62/#65) ----------------------------
    def test_decisions_and_history_are_append_only(self):
        self.assess("work", "w1", "pending_review")
        with self.assertRaises(sqlite3.IntegrityError):
            self.reg.conn.execute("UPDATE decisions SET status='approved'")
        with self.assertRaises(sqlite3.IntegrityError):
            self.reg.conn.execute("DELETE FROM decisions")
        with self.assertRaises(sqlite3.IntegrityError):
            self.reg.conn.execute("DELETE FROM history")
        self.reg.conn.rollback()
        self.assertTrue(self.reg.history())

    def test_foreign_keys_and_uniqueness(self):
        with self.assertRaises(RegistryError):
            self.reg.add_work("w2", "no-such-poet", "x")
        self.reg.add_source("s1", "ویکی‌درج", source_name="ویکی‌درج",
                            source_url_slug="wikidorj")
        with self.assertRaises(RegistryError):
            self.reg.add_source("s2", "تکراری", source_name="ویکی‌درج",
                                source_url_slug="wikidorj")
        self.reg.link_work_source("w1", "s1")  # many-to-many work<->source

    def test_migration_is_idempotent(self):
        self.reg.migrate()
        self.reg.migrate()
        self.assertEqual(self.reg.get("poets", "hafez")["name"], "حافظ")

    def test_export_import_roundtrip(self):
        self.assess("work", "w1", "restricted")
        data = self.reg.export()
        other = Registry(Path(self.tmp.name) / "other.sqlite3")
        try:
            other.import_data(data)
            r = other.evaluate([("work", "w1")], "poem_text")
            self.assertEqual(r["status"], "restricted")
            with self.assertRaises(RegistryError):
                other.import_data({"schema_version": 999, "tables": {}})
        finally:
            other.close()

    # -- seed: eight SourceNames, none approved ---------------------------
    def test_seed_eight_sources_none_publishable(self):
        reg = Registry(Path(self.tmp.name) / "seed.sqlite3")
        try:
            data = json.loads(SEED.read_text(encoding="utf-8"))
            reg.seed(data)
            reg.seed(data)  # idempotent / rebuildable
            sources = reg.list("sources")
            self.assertEqual(len(sources), 8)
            for src in sources:
                r = reg.evaluate([("source", src["id"])], "poem_text")
                self.assertIn(r["status"], ("pending_review", "unknown"), src["id"])
                self.assertFalse(r["publishable"], src["id"])
            sayer = reg.evaluate([("source", "src-sayer")], "poem_text")
            self.assertEqual(sayer["status"], "unknown")
            hafez = reg.evaluate([("poet", "hafez")], "poem_text")
            self.assertEqual(hafez["status"], "pending_review")
        finally:
            reg.close()

    # -- contract & no-dependency (#66) ------------------------------------
    def test_contract_and_fallback(self):
        self.assess("work", "w1", "approved")
        payload = self.reg.contract([("work", "w1")], "poem_text",
                                    attribution="گنجور")
        self.assertEqual(payload["contract_version"], 1)
        self.assertEqual(resolve_contract_status(payload), Status.APPROVED)
        for bad in (None, {}, "junk", {**payload, "contract_version": 99},
                    {**payload, "status": "bogus"},
                    {**payload, "generated_at": "2020-01-01T00:00:00+00:00"}):
            self.assertEqual(resolve_contract_status(bad), Status.UNKNOWN, bad)

    def test_stdlib_only_and_no_app_dependency(self):
        tree = ast.parse((SEED.parent / "registry.py").read_text(encoding="utf-8"))
        imported = set()
        for node in ast.walk(tree):
            if isinstance(node, ast.Import):
                imported.update(a.name.split(".")[0] for a in node.names)
            elif isinstance(node, ast.ImportFrom) and node.module:
                imported.add(node.module.split(".")[0])
        self.assertLessEqual(imported, set(sys.stdlib_module_names) | {"__future__"})
        source = (SEED.parent / "registry.py").read_text(encoding="utf-8")
        for forbidden in ("app/src", "gradle", "android"):
            self.assertNotIn(forbidden, source.lower().replace(
                "the chameh android app", ""))


if __name__ == "__main__":
    unittest.main()
