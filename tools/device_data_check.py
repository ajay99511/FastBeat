#!/usr/bin/env python3
"""Install / upgrade / uninstall checks for FastBeat's on-device data, driven over adb.

CI has no emulator, so the paths that lose user data -- an upgrade that fails a migration, an
uninstall with no backup, a restore that matches nothing -- can only be proven on a real device.
This script makes that a repeatable command instead of a memory exercise.

    python tools/device_data_check.py snapshot [--out before.json]
    python tools/device_data_check.py compare before.json after.json
    python tools/device_data_check.py upgrade   --apk app/build/outputs/apk/debug/FastBeat-debug.apk
    python tools/device_data_check.py reinstall --apk app/build/outputs/apk/debug/FastBeat-debug.apk

`snapshot` counts the rows in every user-data table. `upgrade` installs over the current app
(`adb install -r`, the path a Play update takes) and fails if any table lost rows. `reinstall`
uninstalls (data is gone, as it would be for a user), reinstalls, waits while you restore from
Me -> Backup & restore, then fails unless every table is back to at least its old size.

LIMITS, stated plainly:
  * Row counts need `run-as`, which only works on a DEBUGGABLE build. For a release build the
    script still installs/uninstalls and tells you to check the Me tab by eye.
  * A debug build and a release build are signed with different keys. Android refuses to install
    one over the other (INSTALL_FAILED_UPDATE_INCOMPATIBLE); the only way across is an uninstall,
    which deletes the data. That is exactly the case this tool's `reinstall` mode exists to rehearse.
  * play_events can legitimately come back smaller after a merge into a non-empty database (plan
    DR-A3), so `compare` reports it but does not fail on it.

Stdlib only, like tools/feature_map.py.
"""

from __future__ import annotations

import argparse
import json
import os
import shutil
import sqlite3
import subprocess
import sys
import tempfile
import time
from pathlib import Path

PACKAGE = "com.local.offlinemediaplayer"
ACTIVITY = f"{PACKAGE}/.MainActivity"
DB_NAME = "mediaplayer_db"
TABLES = [
    "playback_history",
    "media_analytics",
    "daily_playtime",
    "play_events",
    "playlists",
    "playlist_media_cross_ref",
    "bookmarks",
]
# Tables where a smaller count after restore is expected behaviour, not data loss.
SOFT_TABLES = {"play_events"}

REPO = Path(__file__).resolve().parent.parent


def find_adb() -> str:
    """adb from PATH, else from ANDROID_HOME / ANDROID_SDK_ROOT, else from local.properties sdk.dir."""
    found = shutil.which("adb")
    if found:
        return found
    roots = [os.environ.get("ANDROID_HOME"), os.environ.get("ANDROID_SDK_ROOT")]
    props = REPO / "local.properties"
    if props.exists():
        for line in props.read_text(encoding="utf-8").splitlines():
            if line.startswith("sdk.dir="):
                roots.append(line.split("=", 1)[1].replace("\\:", ":").replace("\\\\", "\\"))
    for root in filter(None, roots):
        for name in ("adb.exe", "adb"):
            candidate = Path(root) / "platform-tools" / name
            if candidate.exists():
                return str(candidate)
    sys.exit("adb not found: put platform-tools on PATH or set ANDROID_HOME")


class Adb:
    def __init__(self, serial: str | None):
        self.base = [find_adb()] + (["-s", serial] if serial else [])

    def run(self, *args: str, check: bool = True) -> subprocess.CompletedProcess:
        result = subprocess.run(self.base + list(args), capture_output=True)
        if check and result.returncode != 0:
            sys.exit(f"adb {' '.join(args)} failed:\n{result.stdout.decode(errors='replace')}{result.stderr.decode(errors='replace')}")
        return result

    def text(self, *args: str) -> str:
        return self.run(*args).stdout.decode(errors="replace").strip()


def require_device(adb: Adb) -> None:
    state = adb.run("get-state", check=False)
    if state.returncode != 0 or b"device" not in state.stdout:
        sys.exit("No device connected (or more than one: pass --serial). Check `adb devices`.")


def is_installed(adb: Adb) -> bool:
    return PACKAGE in adb.text("shell", "pm", "list", "packages", PACKAGE)


def snapshot(adb: Adb) -> dict | None:
    """Row count per table, or None when the installed build is not debuggable."""
    if not is_installed(adb):
        return {table: 0 for table in TABLES} | {"_note": "app not installed"}
    # Room runs SQLite in WAL mode, so recent writes may live only in the -wal file. All three files are
    # copied side by side below; sqlite3 replays the WAL when it opens the copy.
    probe = adb.run("exec-out", "run-as", PACKAGE, "ls", "databases", check=False)
    if probe.returncode != 0 or b"not debuggable" in probe.stdout + probe.stderr:
        return None
    if DB_NAME.encode() not in probe.stdout:
        return {table: 0 for table in TABLES} | {"_note": "no database yet (app never opened)"}
    with tempfile.TemporaryDirectory() as tmp:
        for suffix in ("", "-wal", "-shm"):
            data = adb.run("exec-out", "run-as", PACKAGE, "cat", f"databases/{DB_NAME}{suffix}", check=False)
            if data.returncode == 0 and data.stdout:
                (Path(tmp) / f"{DB_NAME}{suffix}").write_bytes(data.stdout)
        conn = sqlite3.connect(Path(tmp) / DB_NAME)
        try:
            counts = {table: conn.execute(f"SELECT COUNT(*) FROM {table}").fetchone()[0] for table in TABLES}  # noqa: S608 -- fixed table names
            counts["_schema_version"] = conn.execute("PRAGMA user_version").fetchone()[0]
        finally:
            conn.close()
    return counts


def print_counts(label: str, counts: dict | None) -> None:
    print(f"\n{label}")
    if counts is None:
        print("  (release build: not debuggable, row counts unavailable -- check the Me tab by eye)")
        return
    for key, value in counts.items():
        print(f"  {key:26} {value}")


def compare(before: dict | None, after: dict | None) -> bool:
    if before is None or after is None:
        print("\nCannot compare: one side has no counts (release build).")
        return True
    ok = True
    print(f"\n{'table':26} {'before':>8} {'after':>8}")
    for table in TABLES:
        b, a = before.get(table, 0), after.get(table, 0)
        mark = ""
        if a < b:
            mark = "  (expected after a merge, see DR-A3)" if table in SOFT_TABLES else "  <-- LOST ROWS"
            ok = ok and table in SOFT_TABLES
        print(f"{table:26} {b:>8} {a:>8}{mark}")
    print("\nPASS: no table lost rows." if ok else "\nFAIL: data was lost.")
    return ok


def install(adb: Adb, apk: Path, replace: bool) -> None:
    if not apk.exists():
        sys.exit(f"APK not found: {apk}")
    args = ["install"] + (["-r"] if replace else []) + [str(apk)]
    result = adb.run(*args, check=False)
    output = (result.stdout + result.stderr).decode(errors="replace")
    if "INSTALL_FAILED_UPDATE_INCOMPATIBLE" in output:
        sys.exit(
            "Install refused: the installed app is signed with a different key (debug vs release, or a\n"
            "Play-signed build). Android will only take this APK after an uninstall, which DELETES the\n"
            "app's data. Export a backup first, or use `reinstall` mode to rehearse exactly that.",
        )
    if "INSTALL_FAILED_VERSION_DOWNGRADE" in output:
        sys.exit("Install refused: this APK's versionCode is lower than the installed one. Build from a newer commit.")
    if result.returncode != 0 or "Success" not in output:
        sys.exit(f"Install failed:\n{output}")
    print(f"Installed {apk.name}")


def launch(adb: Adb, wait_s: int = 8) -> None:
    adb.run("shell", "am", "start", "-W", "-n", ACTIVITY, check=False)
    print(f"Launched; waiting {wait_s}s for the app to open its database and run migrations...")
    time.sleep(wait_s)


def cmd_snapshot(args, adb: Adb) -> int:
    require_device(adb)
    counts = snapshot(adb)
    print_counts("Current data", counts)
    if args.out:
        Path(args.out).write_text(json.dumps(counts, indent=2), encoding="utf-8")
        print(f"\nSaved to {args.out}")
    return 0


def cmd_compare(args, _adb) -> int:
    before = json.loads(Path(args.before).read_text(encoding="utf-8"))
    after = json.loads(Path(args.after).read_text(encoding="utf-8"))
    return 0 if compare(before, after) else 1


def cmd_upgrade(args, adb: Adb) -> int:
    require_device(adb)
    before = snapshot(adb)
    print_counts("Before upgrade", before)
    install(adb, Path(args.apk), replace=True)
    launch(adb)
    after = snapshot(adb)
    print_counts("After upgrade", after)
    return 0 if compare(before, after) else 1


def cmd_reinstall(args, adb: Adb) -> int:
    require_device(adb)
    before = snapshot(adb)
    print_counts("Before uninstall", before)
    print(
        "\nThis UNINSTALLS FastBeat and deletes its data on the device. Make sure a backup exists\n"
        "(Me -> Backup & restore -> Export backup, or an automatic-backup folder).",
    )
    if not args.yes and input("Type 'uninstall' to continue: ").strip() != "uninstall":
        print("Cancelled.")
        return 1
    if is_installed(adb):
        adb.run("uninstall", PACKAGE)
        print("Uninstalled.")
    install(adb, Path(args.apk), replace=False)
    launch(adb)
    fresh = snapshot(adb)
    print_counts("Fresh install (should be empty)", fresh)
    input(
        "\nNow on the device: grant media access, open Me -> Backup & restore, and restore\n"
        "(Import backup, or Choose folder -> Restore). Press Enter here when it reports the result...",
    )
    after = snapshot(adb)
    print_counts("After restore", after)
    return 0 if compare(before, after) else 1


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--serial", help="device serial when more than one is connected")
    sub = parser.add_subparsers(dest="command", required=True)
    p = sub.add_parser("snapshot", help="print row counts per table")
    p.add_argument("--out", help="also save the counts as JSON")
    p.set_defaults(func=cmd_snapshot)
    p = sub.add_parser("compare", help="compare two saved snapshots")
    p.add_argument("before")
    p.add_argument("after")
    p.set_defaults(func=cmd_compare)
    p = sub.add_parser("upgrade", help="install over the current app and check nothing was lost")
    p.add_argument("--apk", required=True)
    p.set_defaults(func=cmd_upgrade)
    p = sub.add_parser("reinstall", help="uninstall, reinstall, restore from backup, and compare")
    p.add_argument("--apk", required=True)
    p.add_argument("--yes", action="store_true", help="skip the uninstall confirmation prompt")
    p.set_defaults(func=cmd_reinstall)
    args = parser.parse_args()
    return args.func(args, None if args.command == "compare" else Adb(args.serial))


if __name__ == "__main__":
    sys.exit(main())
