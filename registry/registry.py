#!/usr/bin/env python3
"""Content Rights Registry (phase 1) for Chameh.

Standalone, standard-library-only tool. It records poets, collections,
works, editions/sources, evidence, licences, rights assessments and
append-only decisions, and derives a fail-closed publication status.

It is NOT a dependency of the Chameh Android app: the app builds, tests
and runs without this directory, and no gating is added to the app here.
This tool records evidence and decisions; it does not grant any licence
and is not legal advice.
"""
from __future__ import annotations

import argparse
import json
import sqlite3
import sys
from datetime import datetime, timezone
from enum import Enum
from pathlib import Path

SCHEMA_VERSION = 1
CONTRACT_VERSION = 1


class Status(str, Enum):
    APPROVED = "approved"
    APPROVED_WITH_CONDITIONS = "approved_with_conditions"
    PENDING_REVIEW = "pending_review"  # issue wording: needs_review
    RESTRICTED = "restricted"
    REJECTED = "rejected"
    UNKNOWN = "unknown"

    @property
    def publishable(self) -> bool:
        """Fail-closed: only explicit approval (with recorded conditions) publishes."""
        return self in (Status.APPROVED, Status.APPROVED_WITH_CONDITIONS)


# Accept the issue vocabulary as aliases on input.
STATUS_ALIASES = {"needs_review": Status.PENDING_REVIEW}


def parse_status(value: str) -> Status:
    if value in STATUS_ALIASES:
        return STATUS_ALIASES[value]
    return Status(value)  # raises ValueError for anything else


CONTENT_KINDS = (
    "poem_text", "edition", "introduction", "commentary",
    "calligraphy", "image", "audio", "ai_summary",
)
SCOPE_TYPES = ("poet", "collection", "work", "source")
EVIDENCE_KINDS = (
    "law", "direct_licence", "publisher_page", "edition_colophon",
    "academic_source", "correspondence", "takedown_notice",
    "dataset_licence", "audit_report", "other",
)
# Evidence that may support an assessment must name its source and the
# date it was observed (issue #63); anything else is stored as a note only.
TABLES = (
    "poets", "collections", "works", "sources", "work_sources",
    "evidence", "licenses", "assessments", "assessment_evidence",
    "decisions", "history",
)

SCHEMA = """
CREATE TABLE IF NOT EXISTS meta (key TEXT PRIMARY KEY, value TEXT NOT NULL);
CREATE TABLE IF NOT EXISTS poets (
    id TEXT PRIMARY KEY, name TEXT NOT NULL, ganjoor_id INTEGER,
    notes TEXT NOT NULL DEFAULT '');
CREATE TABLE IF NOT EXISTS collections (
    id TEXT PRIMARY KEY, poet_id TEXT NOT NULL REFERENCES poets(id),
    title TEXT NOT NULL, ganjoor_id INTEGER, notes TEXT NOT NULL DEFAULT '');
CREATE TABLE IF NOT EXISTS works (
    id TEXT PRIMARY KEY, poet_id TEXT NOT NULL REFERENCES poets(id),
    collection_id TEXT REFERENCES collections(id),
    title TEXT NOT NULL, ganjoor_id INTEGER, notes TEXT NOT NULL DEFAULT '');
CREATE TABLE IF NOT EXISTS sources (
    id TEXT PRIMARY KEY, name TEXT NOT NULL, kind TEXT NOT NULL DEFAULT 'edition',
    publisher TEXT NOT NULL DEFAULT '', published_at TEXT NOT NULL DEFAULT '',
    url TEXT NOT NULL DEFAULT '', edition_id TEXT NOT NULL DEFAULT '',
    source_name TEXT NOT NULL DEFAULT '', source_url_slug TEXT NOT NULL DEFAULT '',
    upstream TEXT NOT NULL DEFAULT '', upstream_commit TEXT NOT NULL DEFAULT '',
    retrieved_at TEXT NOT NULL DEFAULT '', notes TEXT NOT NULL DEFAULT '',
    UNIQUE(source_name, source_url_slug));
CREATE TABLE IF NOT EXISTS work_sources (
    work_id TEXT NOT NULL REFERENCES works(id),
    source_id TEXT NOT NULL REFERENCES sources(id),
    PRIMARY KEY (work_id, source_id));
CREATE TABLE IF NOT EXISTS evidence (
    id TEXT PRIMARY KEY, kind TEXT NOT NULL, title TEXT NOT NULL,
    source_ref TEXT NOT NULL DEFAULT '', url TEXT NOT NULL DEFAULT '',
    observed_at TEXT NOT NULL DEFAULT '', snapshot_ref TEXT NOT NULL DEFAULT '',
    quality TEXT NOT NULL DEFAULT 'unrated',
    stance TEXT NOT NULL DEFAULT 'neutral'
        CHECK (stance IN ('supports','contradicts','neutral')),
    claim TEXT NOT NULL DEFAULT '', link_status TEXT NOT NULL DEFAULT 'unchecked',
    notes TEXT NOT NULL DEFAULT '');
CREATE TABLE IF NOT EXISTS licenses (
    id TEXT PRIMARY KEY, name TEXT NOT NULL,
    applies_to TEXT NOT NULL DEFAULT 'content'
        CHECK (applies_to IN ('content','software','api','dataset')),
    territory TEXT NOT NULL DEFAULT '', use_type TEXT NOT NULL DEFAULT '',
    conditions TEXT NOT NULL DEFAULT '', valid_from TEXT NOT NULL DEFAULT '',
    valid_until TEXT NOT NULL DEFAULT '', url TEXT NOT NULL DEFAULT '',
    notes TEXT NOT NULL DEFAULT '');
CREATE TABLE IF NOT EXISTS assessments (
    id TEXT PRIMARY KEY, scope_type TEXT NOT NULL, scope_id TEXT NOT NULL,
    content_kind TEXT NOT NULL, status TEXT NOT NULL,
    rationale TEXT NOT NULL, assessor TEXT NOT NULL, assessed_at TEXT NOT NULL,
    license_id TEXT REFERENCES licenses(id));
CREATE TABLE IF NOT EXISTS assessment_evidence (
    assessment_id TEXT NOT NULL REFERENCES assessments(id),
    evidence_id TEXT NOT NULL REFERENCES evidence(id),
    PRIMARY KEY (assessment_id, evidence_id));
CREATE TABLE IF NOT EXISTS decisions (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    scope_type TEXT NOT NULL, scope_id TEXT NOT NULL,
    content_kind TEXT NOT NULL, status TEXT NOT NULL,
    kind TEXT NOT NULL DEFAULT 'assessment'
        CHECK (kind IN ('assessment','manual_override')),
    rationale TEXT NOT NULL, decided_by TEXT NOT NULL, decided_at TEXT NOT NULL,
    conditions TEXT NOT NULL DEFAULT '', expires_at TEXT NOT NULL DEFAULT '',
    assessment_id TEXT REFERENCES assessments(id));
CREATE TABLE IF NOT EXISTS history (
    id INTEGER PRIMARY KEY AUTOINCREMENT, at TEXT NOT NULL,
    actor TEXT NOT NULL, action TEXT NOT NULL,
    entity TEXT NOT NULL, entity_id TEXT NOT NULL, detail TEXT NOT NULL DEFAULT '');
-- Decisions and history are append-only: corrections are new records.
CREATE TRIGGER IF NOT EXISTS decisions_no_update BEFORE UPDATE ON decisions
    BEGIN SELECT RAISE(ABORT, 'decisions are append-only'); END;
CREATE TRIGGER IF NOT EXISTS decisions_no_delete BEFORE DELETE ON decisions
    BEGIN SELECT RAISE(ABORT, 'decisions are append-only'); END;
CREATE TRIGGER IF NOT EXISTS history_no_update BEFORE UPDATE ON history
    BEGIN SELECT RAISE(ABORT, 'history is append-only'); END;
CREATE TRIGGER IF NOT EXISTS history_no_delete BEFORE DELETE ON history
    BEGIN SELECT RAISE(ABORT, 'history is append-only'); END;
"""


def now_iso() -> str:
    return datetime.now(timezone.utc).isoformat(timespec="seconds")


class RegistryError(ValueError):
    pass


class Registry:
    def __init__(self, path: str | Path):
        self.conn = sqlite3.connect(str(path))
        self.conn.row_factory = sqlite3.Row
        self.conn.execute("PRAGMA foreign_keys = ON")
        self.migrate()

    def migrate(self) -> None:
        """Idempotent migration to SCHEMA_VERSION (v1 creates all tables)."""
        self.conn.executescript(SCHEMA)
        self.conn.execute(
            "INSERT OR IGNORE INTO meta(key, value) VALUES ('schema_version', ?)",
            (str(SCHEMA_VERSION),))
        self.conn.commit()

    def close(self) -> None:
        self.conn.close()

    # -- internal helpers -------------------------------------------------
    def _log(self, actor: str, action: str, entity: str, entity_id: str,
              detail: str = "") -> None:
        self.conn.execute(
            "INSERT INTO history(at, actor, action, entity, entity_id, detail)"
            " VALUES (?,?,?,?,?,?)",
            (now_iso(), actor, action, entity, str(entity_id), detail))

    def _insert(self, table: str, row: dict, actor: str) -> str:
        cols = ", ".join(row)
        marks = ", ".join("?" for _ in row)
        try:
            self.conn.execute(f"INSERT INTO {table}({cols}) VALUES ({marks})",
                              tuple(row.values()))
        except sqlite3.IntegrityError as exc:
            raise RegistryError(f"{table}: {exc}") from exc
        self._log(actor, "create", table, row.get("id", ""))
        self.conn.commit()
        return str(row.get("id", ""))

    def _check_scope(self, scope_type: str, content_kind: str) -> None:
        if scope_type not in SCOPE_TYPES:
            raise RegistryError(f"unknown scope_type {scope_type!r}")
        if content_kind not in CONTENT_KINDS:
            raise RegistryError(f"unknown content_kind {content_kind!r}")

    # -- CRUD -------------------------------------------------------------
    def add_poet(self, id: str, name: str, ganjoor_id=None, notes: str = "",
                 actor: str = "cli") -> str:
        return self._insert("poets", dict(id=id, name=name,
                            ganjoor_id=ganjoor_id, notes=notes), actor)

    def add_collection(self, id: str, poet_id: str, title: str,
                       ganjoor_id=None, notes: str = "", actor: str = "cli") -> str:
        return self._insert("collections", dict(id=id, poet_id=poet_id, title=title,
                            ganjoor_id=ganjoor_id, notes=notes), actor)

    def add_work(self, id: str, poet_id: str, title: str, collection_id=None,
                 ganjoor_id=None, notes: str = "", actor: str = "cli") -> str:
        return self._insert("works", dict(id=id, poet_id=poet_id, title=title,
                            collection_id=collection_id, ganjoor_id=ganjoor_id,
                            notes=notes), actor)

    def add_source(self, id: str, name: str, actor: str = "cli", **fields) -> str:
        allowed = {"kind", "publisher", "published_at", "url", "edition_id",
                   "source_name", "source_url_slug", "upstream",
                   "upstream_commit", "retrieved_at", "notes"}
        unknown = set(fields) - allowed
        if unknown:
            raise RegistryError(f"unknown source fields {sorted(unknown)}")
        return self._insert("sources", dict(id=id, name=name, **fields), actor)

    def link_work_source(self, work_id: str, source_id: str,
                         actor: str = "cli") -> None:
        self._insert("work_sources", dict(work_id=work_id, source_id=source_id), actor)

    def add_evidence(self, id: str, kind: str, title: str, actor: str = "cli",
                     **fields) -> str:
        if kind not in EVIDENCE_KINDS:
            raise RegistryError(f"unknown evidence kind {kind!r}")
        allowed = {"source_ref", "url", "observed_at", "snapshot_ref", "quality",
                   "stance", "claim", "link_status", "notes"}
        unknown = set(fields) - allowed
        if unknown:
            raise RegistryError(f"unknown evidence fields {sorted(unknown)}")
        return self._insert("evidence", dict(id=id, kind=kind, title=title, **fields), actor)

    def add_license(self, id: str, name: str, actor: str = "cli", **fields) -> str:
        allowed = {"applies_to", "territory", "use_type", "conditions",
                   "valid_from", "valid_until", "url", "notes"}
        unknown = set(fields) - allowed
        if unknown:
            raise RegistryError(f"unknown license fields {sorted(unknown)}")
        return self._insert("licenses", dict(id=id, name=name, **fields), actor)

    def get(self, table: str, row_id: str) -> dict | None:
        if table not in TABLES:
            raise RegistryError(f"unknown table {table!r}")
        row = self.conn.execute(f"SELECT * FROM {table} WHERE id = ?",
                                (row_id,)).fetchone()
        return dict(row) if row else None

    def list(self, table: str) -> list[dict]:
        if table not in TABLES:
            raise RegistryError(f"unknown table {table!r}")
        return [dict(r) for r in self.conn.execute(f"SELECT * FROM {table}")]

    def history(self, entity: str | None = None) -> list[dict]:
        if entity:
            rows = self.conn.execute(
                "SELECT * FROM history WHERE entity = ? ORDER BY id", (entity,))
        else:
            rows = self.conn.execute("SELECT * FROM history ORDER BY id")
        return [dict(r) for r in rows]

    # -- assessments & decisions ------------------------------------------
    def assess(self, id: str, scope_type: str, scope_id: str, content_kind: str,
               status: str, rationale: str, assessor: str,
               evidence_ids: list[str], license_id: str | None = None,
               assessed_at: str | None = None, conditions: str = "") -> str:
        """Record an assessment; it must cite traceable evidence (#63)."""
        self._check_scope(scope_type, content_kind)
        st = parse_status(status)
        if not evidence_ids:
            raise RegistryError("assessment requires at least one evidence record")
        for ev_id in evidence_ids:
            ev = self.get("evidence", ev_id)
            if ev is None:
                raise RegistryError(f"evidence {ev_id!r} not found")
            if not ev["source_ref"] or not ev["observed_at"]:
                raise RegistryError(
                    f"evidence {ev_id!r} lacks source_ref/observed_at and cannot "
                    "support an assessment")
        if st is Status.APPROVED_WITH_CONDITIONS and not conditions:
            raise RegistryError("approved_with_conditions requires recorded conditions")
        at = assessed_at or now_iso()
        self._insert("assessments", dict(
            id=id, scope_type=scope_type, scope_id=scope_id,
            content_kind=content_kind, status=st.value, rationale=rationale,
            assessor=assessor, assessed_at=at, license_id=license_id), assessor)
        for ev_id in evidence_ids:
            self.conn.execute(
                "INSERT INTO assessment_evidence VALUES (?,?)", (id, ev_id))
        self.conn.commit()
        self._decide(scope_type, scope_id, content_kind, st, "assessment",
                     rationale, assessor, at, conditions, "", id)
        return id

    def _decide(self, scope_type, scope_id, content_kind, status, kind,
                rationale, decided_by, decided_at, conditions, expires_at,
                assessment_id) -> int:
        cur = self.conn.execute(
            "INSERT INTO decisions(scope_type, scope_id, content_kind, status,"
            " kind, rationale, decided_by, decided_at, conditions, expires_at,"
            " assessment_id) VALUES (?,?,?,?,?,?,?,?,?,?,?)",
            (scope_type, scope_id, content_kind, status.value, kind, rationale,
             decided_by, decided_at, conditions, expires_at, assessment_id))
        self._log(decided_by, "decide", "decisions", cur.lastrowid,
                  f"{scope_type}:{scope_id} {content_kind} -> {status.value} ({kind})")
        self.conn.commit()
        return int(cur.lastrowid)

    def manual_override(self, scope_type: str, scope_id: str, content_kind: str,
                        status: str, rationale: str, decided_by: str,
                        expires_at: str, conditions: str = "",
                        decided_at: str | None = None) -> int:
        """Manual override: distinct from automatic/assessment decisions,
        always with a reason, an owner and an expiry/review date (#64)."""
        self._check_scope(scope_type, content_kind)
        if not rationale or not decided_by or not expires_at:
            raise RegistryError("override requires rationale, decided_by, expires_at")
        return self._decide(scope_type, scope_id, content_kind, parse_status(status),
                            "manual_override", rationale, decided_by,
                            decided_at or now_iso(), conditions, expires_at, None)

    # -- rules engine -------------------------------------------------------
    def _latest_decision(self, scope_type: str, scope_id: str,
                         content_kind: str, at: str) -> dict | None:
        rows = self.conn.execute(
            "SELECT * FROM decisions WHERE scope_type=? AND scope_id=?"
            " AND content_kind=? ORDER BY decided_at DESC, id DESC",
            (scope_type, scope_id, content_kind)).fetchall()
        for row in rows:
            d = dict(row)
            if d["kind"] == "manual_override" and d["expires_at"] and d["expires_at"] < at:
                continue  # expired override no longer applies
            return d
        return None

    def evaluate(self, chain: list[tuple[str, str]], content_kind: str,
                 at: str | None = None) -> dict:
        """Deterministic, fail-closed status for the most specific scope.

        ``chain`` runs broad -> specific, e.g.
        [("poet","hafez"), ("collection","ghazal"), ("work","w1")] or
        [("source","wikidorj")].

        Rules (see README decision table):
        1. Approval never inherits: only a decision at the exact
           (most specific) scope + content_kind can approve. A poet-level
           approval does not approve works; poem_text approval does not
           approve image/audio/commentary.
        2. Restriction inherits downward: restricted/rejected at any
           broader scope blocks, even if the exact scope was approved.
        3. No applicable decision -> unknown. Unknown/pending/restricted/
           rejected are never publishable.
        """
        if not chain:
            raise RegistryError("chain must not be empty")
        for scope_type, _ in chain:
            self._check_scope(scope_type, content_kind)
        at = at or now_iso()
        decisions = [(s, self._latest_decision(s[0], s[1], content_kind, at))
                     for s in chain]
        for (scope_type, scope_id), d in decisions[:-1]:
            if d and parse_status(d["status"]) in (Status.RESTRICTED, Status.REJECTED):
                return self._result(parse_status(d["status"]),
                                    f"blocked by {scope_type}:{scope_id}", d)
        exact = decisions[-1][1]
        if exact is None:
            return self._result(Status.UNKNOWN, "no decision at exact scope", None)
        return self._result(parse_status(exact["status"]),
                            f"decision at {chain[-1][0]}:{chain[-1][1]}", exact)

    @staticmethod
    def _result(status: Status, reason: str, decision: dict | None) -> dict:
        return {"status": status.value, "publishable": status.publishable,
                "reason": reason,
                "decision_id": decision["id"] if decision else None,
                "decision_kind": decision["kind"] if decision else None,
                "conditions": decision["conditions"] if decision else ""}

    # -- seed / export / import / contract --------------------------------
    def seed(self, data: dict, actor: str = "seed") -> None:
        """Load seed data (idempotent: existing ids are skipped)."""
        for poet in data.get("poets", []):
            if not self.get("poets", poet["id"]):
                self.add_poet(actor=actor, **poet)
        for src in data.get("sources", []):
            if not self.get("sources", src["id"]):
                self.add_source(actor=actor, **src)
        for ev in data.get("evidence", []):
            if not self.get("evidence", ev["id"]):
                self.add_evidence(actor=actor, **ev)
        for lic in data.get("licenses", []):
            if not self.get("licenses", lic["id"]):
                self.add_license(actor=actor, **lic)
        for a in data.get("assessments", []):
            if not self.get("assessments", a["id"]):
                self.assess(**a)

    def export(self) -> dict:
        return {"schema_version": SCHEMA_VERSION,
                "tables": {t: self.list(t) for t in TABLES}}

    def import_data(self, data: dict) -> None:
        if data.get("schema_version") != SCHEMA_VERSION:
            raise RegistryError("unsupported export schema_version")
        for table in TABLES:
            for row in data["tables"].get(table, []):
                cols = ", ".join(row)
                marks = ", ".join("?" for _ in row)
                self.conn.execute(
                    f"INSERT OR IGNORE INTO {table}({cols}) VALUES ({marks})",
                    tuple(row.values()))
        self.conn.commit()

    def contract(self, chain: list[tuple[str, str]], content_kind: str,
                 attribution: str = "") -> dict:
        """Versioned, minimal exchange contract for a future Chameh
        integration (#66). Optional: the app must work without it."""
        result = self.evaluate(chain, content_kind)
        return {"contract_version": CONTRACT_VERSION,
                "scope": [{"type": t, "id": i} for t, i in chain],
                "content_kind": content_kind,
                "status": result["status"],
                "publishable": result["publishable"],
                "conditions": result["conditions"],
                "attribution": attribution,
                "generated_at": now_iso()}


def resolve_contract_status(payload, max_age_days: int = 90,
                            at: str | None = None) -> Status:
    """Consumer-side fallback (#66): missing, malformed, stale or
    unknown-version payloads resolve to UNKNOWN (never approved).
    The app keeps its current behaviour when the registry is absent;
    this only governs how a *received* payload may be interpreted."""
    try:
        if not isinstance(payload, dict):
            return Status.UNKNOWN
        if payload.get("contract_version") != CONTRACT_VERSION:
            return Status.UNKNOWN
        generated = datetime.fromisoformat(payload["generated_at"])
        now = datetime.fromisoformat(at) if at else datetime.now(timezone.utc)
        if generated.tzinfo is None:
            generated = generated.replace(tzinfo=timezone.utc)
        if (now - generated).days > max_age_days:
            return Status.UNKNOWN
        return parse_status(payload["status"])
    except (KeyError, TypeError, ValueError):
        return Status.UNKNOWN


def main(argv: list[str] | None = None) -> int:
    p = argparse.ArgumentParser(prog="registry", description=__doc__)
    p.add_argument("--db", default="registry.sqlite3")
    sub = p.add_subparsers(dest="cmd", required=True)
    sub.add_parser("init")
    s = sub.add_parser("seed"); s.add_argument("file")
    s = sub.add_parser("add-source")
    s.add_argument("id"); s.add_argument("name")
    s.add_argument("--source-name", default=""); s.add_argument("--source-url-slug", default="")
    s = sub.add_parser("add-evidence")
    s.add_argument("id"); s.add_argument("kind"); s.add_argument("title")
    s.add_argument("--source-ref", default=""); s.add_argument("--observed-at", default="")
    s.add_argument("--url", default=""); s.add_argument("--stance", default="neutral")
    s = sub.add_parser("assess")
    s.add_argument("id"); s.add_argument("scope_type"); s.add_argument("scope_id")
    s.add_argument("content_kind"); s.add_argument("status")
    s.add_argument("--rationale", required=True); s.add_argument("--assessor", required=True)
    s.add_argument("--evidence", required=True, help="comma-separated evidence ids")
    s.add_argument("--conditions", default="")
    s = sub.add_parser("evaluate")
    s.add_argument("content_kind")
    s.add_argument("chain", help="broad->specific, e.g. poet:hafez,work:w1")
    s = sub.add_parser("list"); s.add_argument("table")
    sub.add_parser("history")
    s = sub.add_parser("export"); s.add_argument("file")
    s = sub.add_parser("import"); s.add_argument("file")
    args = p.parse_args(argv)

    reg = Registry(args.db)
    try:
        if args.cmd == "init":
            print(f"initialized {args.db} (schema v{SCHEMA_VERSION})")
        elif args.cmd == "seed":
            reg.seed(json.loads(Path(args.file).read_text(encoding="utf-8")))
            print("seeded")
        elif args.cmd == "add-source":
            print(reg.add_source(args.id, args.name, source_name=args.source_name,
                                 source_url_slug=args.source_url_slug))
        elif args.cmd == "add-evidence":
            print(reg.add_evidence(args.id, args.kind, args.title,
                                   source_ref=args.source_ref,
                                   observed_at=args.observed_at, url=args.url,
                                   stance=args.stance))
        elif args.cmd == "assess":
            print(reg.assess(args.id, args.scope_type, args.scope_id,
                             args.content_kind, args.status,
                             rationale=args.rationale, assessor=args.assessor,
                             evidence_ids=args.evidence.split(","),
                             conditions=args.conditions))
        elif args.cmd == "evaluate":
            chain = [tuple(part.split(":", 1)) for part in args.chain.split(",")]
            result = reg.evaluate(chain, args.content_kind)
            print(json.dumps(result, ensure_ascii=False))
            return 0 if result["publishable"] else 3
        elif args.cmd == "list":
            print(json.dumps(reg.list(args.table), ensure_ascii=False, indent=1))
        elif args.cmd == "history":
            print(json.dumps(reg.history(), ensure_ascii=False, indent=1))
        elif args.cmd == "export":
            Path(args.file).write_text(json.dumps(reg.export(), ensure_ascii=False,
                                                  indent=1), encoding="utf-8")
            print(f"exported to {args.file}")
        elif args.cmd == "import":
            reg.import_data(json.loads(Path(args.file).read_text(encoding="utf-8")))
            print("imported")
    except RegistryError as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 2
    finally:
        reg.close()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
