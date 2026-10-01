#!/usr/bin/env python3
"""Repair the Modrinth App instance database.

Modrinth App refuses to update an instance when it cannot back up the current
on-disk content of a tracked file, e.g.:

    ERROR theseus::install::runner: Install job <id> failed: Invalid input:
    Restore or repair mods/<file> before updating this instance; its current
    content cannot be backed up safely

That happens when `instance_files` disagrees with reality: a stale recorded
sha1/size, or `missing = 0` for a file that is not there. This tool finds those
rows, optionally removes them so the launcher re-scans the profile as a fresh
local file, and repairs a corrupt `-wal` sidecar that makes SQLite refuse the
whole database.

It never deletes anything from your Minecraft profiles. Files on disk are only
untracked.

Usage:
    python fix_modrinth_db.py                     # report only, changes nothing
    python fix_modrinth_db.py --apply             # report + untrack the bad rows
    python fix_modrinth_db.py --apply --instance phaseshift
    python fix_modrinth_db.py --apply --file fluxite-1.0.0.jar
    python fix_modrinth_db.py --vacuum            # also shrink the db file
    python fix_modrinth_db.py --restore app.db.bak-20260930-101934
"""

from __future__ import annotations

import argparse
import hashlib
import os
import shutil
import sqlite3
import struct
import subprocess
import sys
import tempfile
import time
from pathlib import Path

WAL_MAGIC_LE = 0x377F0682
WAL_MAGIC_BE = 0x377F0683
WAL_HEADER_SIZE = 32
FRAME_HEADER_SIZE = 24
CHUNK = 1 << 20

CONTENT_MISMATCH = "CONTENT_MISMATCH"
ABSENT = "ABSENT"
PROFILE_GONE = "PROFILE_GONE"
KINDS = (CONTENT_MISMATCH, ABSENT)
PROFILES = "%APPDATA%/ModrinthApp/profiles"


class Failure(Exception):
    pass


# --------------------------------------------------------------------------- #
# hashing / filesystem
# --------------------------------------------------------------------------- #

def sha1_of(path: Path) -> str:
    h = hashlib.sha1()
    with path.open("rb") as fh:
        for block in iter(lambda: fh.read(CHUNK), b""):
            h.update(block)
    return h.hexdigest()


def modrinth_running() -> list[str]:
    if os.name != "nt":
        return []
    try:
        out = subprocess.run(
            ["tasklist", "/FO", "CSV", "/NH"],
            capture_output=True, text=True, timeout=20,
            creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0),
        ).stdout
    except Exception:
        return []
    hits = []
    for line in out.splitlines():
        name = line.split('","')[0].strip('"').lower()
        if "modrinth" in name or "theseus" in name:
            hits.append(name)
    return hits


# --------------------------------------------------------------------------- #
# WAL analysis
# --------------------------------------------------------------------------- #

def wal_checksum(data: bytes, s0: int, s1: int, big_endian: bool) -> tuple[int, int]:
    fmt = ">%dI" % (len(data) // 4) if big_endian else "<%dI" % (len(data) // 4)
    mask = 0xFFFFFFFF
    words = struct.unpack(fmt, data)
    for i in range(0, len(words) - 1, 2):
        s0 = (s0 + words[i] + s1) & mask
        s1 = (s1 + words[i + 1] + s0) & mask
    return s0, s1


def analyse_wal(wal: Path, db_pages: int) -> dict:
    """Inspect a WAL against the main file.

    A WAL is only trustworthy when every frame belongs to the same generation,
    every frame's rolling checksum validates, and the last commit agrees with
    the main file's page count. Anything else means the sidecar does not belong
    to this database and must not be handed back to SQLite.
    """
    info = {
        "path": wal, "status": "ok", "detail": "", "frames": 0, "valid": 0,
        "committed": 0, "page_size": 0, "db_pages": db_pages, "wal_pages": None,
    }
    raw = wal.read_bytes()
    if len(raw) < WAL_HEADER_SIZE:
        info.update(status="bad-header", detail="shorter than a WAL header")
        return info

    magic, _version, page_size, _ckpt, salt1, salt2, c1, c2 = struct.unpack(
        ">IIIIIIII", raw[:WAL_HEADER_SIZE])
    info["page_size"] = page_size
    if magic not in (WAL_MAGIC_LE, WAL_MAGIC_BE):
        info.update(status="bad-header", detail="bad magic 0x%08x" % magic)
        return info
    if page_size < 512 or page_size & (page_size - 1):
        info.update(status="bad-header", detail="bad page size %d" % page_size)
        return info

    big_endian = magic == WAL_MAGIC_BE
    if wal_checksum(raw[:24], 0, 0, big_endian) != (c1, c2):
        info.update(status="bad-header", detail="header checksum mismatch")
        return info

    frame_size = FRAME_HEADER_SIZE + page_size
    total = (len(raw) - WAL_HEADER_SIZE) // frame_size
    info["frames"] = total
    s0, s1 = c1, c2
    valid = 0
    committed = 0
    last_pages = None
    reason = ""

    for index in range(total):
        start = WAL_HEADER_SIZE + index * frame_size
        header = raw[start:start + FRAME_HEADER_SIZE]
        body = raw[start + FRAME_HEADER_SIZE:start + frame_size]
        pgno, dbsize, fs1, fs2, fc1, fc2 = struct.unpack(">IIIIII", header)
        if fs1 != salt1 or fs2 != salt2:
            reason = "frame %d carries a different salt" % (index + 1)
            break
        n0, n1 = wal_checksum(header[:8], s0, s1, big_endian)
        n0, n1 = wal_checksum(body, n0, n1, big_endian)
        if (n0, n1) != (fc1, fc2):
            reason = "frame %d fails its checksum" % (index + 1)
            break
        s0, s1 = n0, n1
        valid = index + 1
        if dbsize:
            committed = valid
            last_pages = dbsize

    info["valid"] = valid
    info["committed"] = committed
    info["wal_pages"] = last_pages

    if valid != total:
        info.update(status="stale-tail",
                    detail="%s (%d of %d frames belong to this log)"
                          % (reason, committed, total))
    elif committed != total:
        info.update(status="stale-tail",
                    detail="trailing %d uncommitted frames" % (total - committed))
    elif db_pages and last_pages and last_pages != db_pages:
        info.update(status="size-clash",
                    detail="its last commit says the database is %d pages, "
                           "the file on disk has %d" % (last_pages, db_pages))
    return info


def quarantine_wal(wal: Path, stamp: str) -> Path:
    """Move a WAL we refuse to trust aside instead of rewriting it.

    Rewriting a WAL to its valid prefix is unsafe: a prefix is only meaningful
    if it belongs to the same database generation, and a mismatching commit can
    make SQLite truncate the database to the size recorded in that commit.
    """
    target = wal.with_name(wal.name + ".bak-" + stamp)
    try:
        os.replace(wal, target)
    except PermissionError:
        shutil.copy2(wal, target)
        wal.unlink()
    return target


# --------------------------------------------------------------------------- #
# database
# --------------------------------------------------------------------------- #

def open_working_copy(db: Path, workdir: Path) -> tuple[sqlite3.Connection, Path]:
    copy = workdir / db.name
    shutil.copy2(db, copy)
    conn = sqlite3.connect(copy)
    conn.row_factory = sqlite3.Row
    return conn, copy


def require_schema(conn: sqlite3.Connection) -> None:
    have = {r[0] for r in conn.execute(
        "select name from sqlite_master where type='table'")}
    needed = {"instances", "instance_files", "instance_content_entries",
              "instance_content_locks", "instance_content_update_checks",
              "store_instance_files"}
    if not needed <= have:
        raise Failure("not a Modrinth App database (missing tables: %s)"
                      % ", ".join(sorted(needed - have)))
    if not conn.execute("pragma integrity_check").fetchone()[0] == "ok":
        raise Failure("integrity_check failed on the main database file")


def scan(conn: sqlite3.Connection, profiles: Path, args) -> list[dict]:
    instances = {r["id"]: r for r in conn.execute("select id, path, name from instances")}
    findings: list[dict] = []

    for row in conn.execute(
        "select id, instance_id, relative_path, sha1, size, missing "
        "from instance_files order by instance_id, relative_path"
    ):
        if args.instance:
            meta = instances.get(row["instance_id"])
            haystack = " ".join(filter(None, [
                row["instance_id"], meta["name"] if meta else "",
                meta["path"] if meta else "",
            ])).lower()
            if args.instance.lower() not in haystack:
                continue
        if args.file and not any(f.lower() in row["relative_path"].lower() for f in args.file):
            continue

        meta = instances.get(row["instance_id"])
        if meta is None:
            continue
        root = profiles / meta["path"]
        if not root.is_dir():
            findings.append(dict(kind=PROFILE_GONE, row=row, meta=meta,
                                 disk=None, actual=None))
            continue

        disk = root / row["relative_path"].replace("/", os.sep)
        if not disk.is_file():
            findings.append(dict(kind=ABSENT, row=row, meta=meta, disk=disk, actual=None))
            continue

        actual_size = disk.stat().st_size
        actual_hash = None
        if args.size_only:
            differs = actual_size != row["size"]
        else:
            actual_hash = sha1_of(disk)
            differs = actual_hash != row["sha1"] or actual_size != row["size"]
        if differs:
            findings.append(dict(kind=CONTENT_MISMATCH, row=row, meta=meta, disk=disk,
                                 actual=(actual_size, actual_hash)))
    return findings


def untrack(conn: sqlite3.Connection, findings: list[dict]) -> dict:
    counts = dict.fromkeys([
        "instance_content_update_checks", "instance_content_locks",
        "store_instance_files", "instance_content_entries", "instance_files",
    ], 0)
    with conn:
        for finding in findings:
            if finding["kind"] == PROFILE_GONE:
                continue
            file_id = finding["row"]["id"]
            entries = [r[0] for r in conn.execute(
                "select id from instance_content_entries where file_id = ?", (file_id,))]
            if entries:
                marks = ",".join("?" * len(entries))
                counts["instance_content_update_checks"] += conn.execute(
                    "delete from instance_content_update_checks "
                    "where content_entry_id in (%s)" % marks, entries).rowcount
            counts["instance_content_locks"] += conn.execute(
                "delete from instance_content_locks where file_id = ?", (file_id,)).rowcount
            counts["store_instance_files"] += conn.execute(
                "delete from store_instance_files where file_id = ?", (file_id,)).rowcount
            if entries:
                counts["instance_content_entries"] += conn.execute(
                    "delete from instance_content_entries where id in (%s)" % marks,
                    entries).rowcount
            counts["instance_files"] += conn.execute(
                "delete from instance_files where id = ?", (file_id,)).rowcount
    return counts


def install(conn: sqlite3.Connection, work_copy: Path, db: Path) -> None:
    if conn.execute("pragma wal_checkpoint(TRUNCATE)").fetchone()[0] != 0:
        raise Failure("could not checkpoint the working copy")
    if conn.execute("pragma integrity_check").fetchone()[0] != "ok":
        raise Failure("working copy failed integrity_check after edits")
    violations = len(list(conn.execute("pragma foreign_key_check")))
    if violations:
        raise Failure("working copy has %d foreign key violations" % violations)
    conn.close()
    for suffix in ("-wal", "-shm"):
        side = Path(str(work_copy) + suffix)
        if side.exists():
            side.unlink()
    shutil.copy2(work_copy, db)
    for suffix in ("-wal", "-shm"):
        side = Path(str(db) + suffix)
        if side.exists():
            side.unlink()


def backup(db: Path) -> Path:
    stamp = time.strftime("%Y%m%d-%H%M%S")
    target = db.with_name(db.name + ".bak-" + stamp)
    shutil.copy2(db, target)
    for suffix in ("-wal", "-shm"):
        side = Path(str(db) + suffix)
        if side.exists():
            shutil.copy2(side, Path(str(target) + suffix))
    return target


# --------------------------------------------------------------------------- #
# output
# --------------------------------------------------------------------------- #

def summarise(findings: list[dict]) -> None:
    tally: dict[str, dict[str, int]] = {}
    for finding in findings:
        label = finding["meta"]["name"] or finding["meta"]["path"]
        tally.setdefault(label, {}).setdefault(finding["kind"], 0)
        tally[label][finding["kind"]] += 1
    if not tally:
        return
    print("  by instance:")
    for label in sorted(tally):
        parts = ["%s %d" % (kind.lower().replace("_", " "), count)
                 for kind, count in sorted(tally[label].items())]
        print("    %-28s %s" % (label, ", ".join(parts)))
    print()


def report(findings: list[dict]) -> None:
    if not findings:
        print("  no inconsistent rows found")
        return
    for kind in KINDS + (PROFILE_GONE,):
        group = [f for f in findings if f["kind"] == kind]
        if not group:
            continue
        print("  %s (%d)" % (kind, len(group)))
        for finding in group:
            row, meta = finding["row"], finding["meta"]
            print("    %s / %s" % (meta["name"] or meta["path"], row["relative_path"]))
            print("      recorded : sha1=%s size=%s missing=%s"
                  % (row["sha1"], row["size"], row["missing"]))
            if kind == PROFILE_GONE:
                print("      actual   : profile folder is gone (informational only)")
            elif finding["kind"] == ABSENT:
                print("      actual   : not on disk at %s" % finding["disk"])
            else:
                size, digest = finding["actual"]
                print("      actual   : sha1=%s size=%s"
                      % (digest if digest else "(skipped, --size-only)", size))
            print()


# --------------------------------------------------------------------------- #

def restore(db: Path, backup_path: Path) -> int:
    if not backup_path.is_file():
        raise Failure("backup not found: %s" % backup_path)
    shutil.copy2(backup_path, db)
    for suffix in ("-wal", "-shm"):
        side = Path(str(db) + suffix)
        if side.exists():
            side.unlink()
    print("restored %s from %s" % (db, backup_path))
    return 0


def main_db_pages(db: Path) -> int:
    """Page count straight from the file header, without opening the database."""
    with db.open("rb") as fh:
        header = fh.read(100)
    if len(header) < 100 or header[:16] != b"SQLite format 3\x00":
        return 0
    page_size = int.from_bytes(header[16:18], "big")
    if page_size == 1:
        page_size = 65536
    return db.stat().st_size // page_size if page_size else 0


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(
        description="Repair stale or corrupt entries in the Modrinth App database.")
    parser.add_argument("--app-dir", type=Path,
                        default=Path(os.environ.get("APPDATA", "")) / "ModrinthApp",
                        help="Modrinth App data folder (default: %%APPDATA%%/ModrinthApp)")
    parser.add_argument("--apply", action="store_true",
                        help="actually untrack the offending rows (default: report only)")
    parser.add_argument("--instance", help="only rows whose instance id, name or folder matches")
    parser.add_argument("--file", action="append", default=[], metavar="NAME",
                        help="only rows whose relative path contains NAME (repeatable)")
    parser.add_argument("--size-only", action="store_true",
                        help="compare sizes only; skip hashing (much faster, less exact)")
    parser.add_argument("--kinds", default=",".join(KINDS), metavar="LIST",
                        help="finding kinds to consider (default: %s). Available: %s, %s"
                             % (",".join(KINDS), ",".join(KINDS), PROFILE_GONE))
    parser.add_argument("--force", action="store_true",
                        help="skip the 'close Modrinth App' check (only safe for a copy)")
    parser.add_argument("--vacuum", action="store_true",
                        help="run VACUUM to reclaim free pages (rewrites the whole file)")
    parser.add_argument("--restore", type=Path, metavar="BACKUP",
                        help="restore app.db from a previous .bak- file and exit")
    args = parser.parse_args(argv)

    db = args.app_dir / "app.db"
    profiles = args.app_dir / "profiles"
    try:
        kinds = {k.strip().upper() for k in args.kinds.split(",") if k.strip()}
        unknown = kinds - set(KINDS) - {PROFILE_GONE}
        if unknown:
            raise Failure("unknown finding kind(s): %s" % ", ".join(sorted(unknown)))
    except Failure as exc:
        print("ERROR: %s" % exc, file=sys.stderr)
        return 1

    try:
        if args.restore:
            return restore(db, args.restore)

        if not db.is_file():
            raise Failure("no database at %s" % db)

        running = modrinth_running()
        if running and not args.force:
            raise Failure("close Modrinth App first (found: %s); "
                          "use --force only on a copy" % ", ".join(running))
        if running:
            print("warning  : Modrinth App is running (%s)" % ", ".join(running))

        print("database : %s (%d bytes)" % (db, db.stat().st_size))

        wal = Path(str(db) + "-wal")
        wal_info = None
        if wal.exists():
            db_pages = main_db_pages(db)
            wal_info = analyse_wal(wal, db_pages)
            if wal_info["status"] == "ok":
                print("wal      : ok - %d frames, committed=%d%s"
                      % (wal_info["frames"], wal_info["committed"],
                         "" if not wal_info["wal_pages"]
                         else ", db pages at last commit=%d" % wal_info["wal_pages"]))
            else:
                print("wal      : %s - %s" % (wal_info["status"], wal_info["detail"]))
        else:
            print("wal      : absent")

        saved = backup(db) if args.apply else None
        if saved:
            print("backup   : %s" % saved)

        if wal_info and wal_info["status"] != "ok" and not args.apply:
            print("note     : re-run with --apply to also move that -wal aside")

        with tempfile.TemporaryDirectory(prefix="modrinth-db-") as tmp:
            workdir = Path(tmp)
            if wal_info and wal_info["status"] != "ok" and args.apply:
                moved = quarantine_wal(wal, time.strftime("%Y%m%d-%H%M%S"))
                shm = Path(str(db) + "-shm")
                if shm.exists():
                    shm.unlink()
                print("wal      : moved aside to %s, -shm dropped" % moved.name)

            conn, work_copy = open_working_copy(db, workdir)
            try:
                require_schema(conn)
                findings = scan(conn, profiles, args)
                actionable = [f for f in findings if f["kind"] in kinds]

                print()
                print("findings : %d inconsistent, %d informational"
                      % (len(actionable),
                         len(findings) - len(actionable)))
                summarise(findings)
                report(findings)

                if not actionable:
                    print("nothing to untrack")
                    if not (args.vacuum and args.apply):
                        return 0
                else:
                    if not args.apply:
                        print("dry run - re-run with --apply to untrack these rows")
                        return 2

                    absent = [f for f in actionable if f["kind"] == ABSENT]
                    if len(absent) > 20:
                        print("warning  : %d of those rows are files that are simply not "
                              "on disk. Untracking them is safe but broad; use "
                              "--kinds CONTENT_MISMATCH to skip them." % len(absent))
                    counts = untrack(conn, actionable)
                    print("removed  : " + ", ".join(
                        "%s=%d" % (k.replace("instance_", "").replace("_", " "), v)
                        for k, v in counts.items() if v))
                if args.vacuum:
                    print("vacuum   : reclaiming free pages")
                    conn.execute("vacuum")
                install(conn, work_copy, db)
            finally:
                conn.close()

        print()
        print("repaired. start Modrinth App and retry the update.")
        if saved:
            print("undo with: python %s --restore %s"
                  % (Path(sys.argv[0]).name, saved))
        return 0
    except Failure as exc:
        print("ERROR: %s" % exc, file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())