#!/usr/bin/env python3
"""Apply update zips found in the repository root.

Rules
-----
* Every *.zip in the repo root is applied in alphabetical order, then removed.
* Files are written to the same relative path they have inside the zip.
* A file named `_delete.txt` inside a zip lists repo paths to delete (one per line,
  blank lines and lines starting with '#' are ignored).
* Paths that are absolute, contain '..' or backslashes are rejected (zip-slip).
* `.git/` and `.github/workflows/` are never touched (the CI token cannot push
  workflow changes, and .git must stay intact).
* Symlinks inside zips are ignored.
* A zip that cannot be applied is renamed to `<name>.zip.bad` and the script exits 1.
"""
import os
import shutil
import stat
import sys
import zipfile
from pathlib import Path, PurePosixPath

ROOT = Path.cwd().resolve()
PROTECTED_PREFIXES = (".git/", ".github/workflows/")


def clean(name):
    """Return a safe posix relative path or None if it must be rejected."""
    if "\\" in name or name.startswith("/") or (len(name) > 1 and name[1] == ":"):
        return None
    parts = PurePosixPath(name).parts
    if not parts or any(p in ("..", "") for p in parts):
        return None
    rel = "/".join(p for p in parts if p != ".")
    return rel or None


def protected(rel):
    probe = rel + "/"
    return probe == ".git/" or any(probe.startswith(p) for p in PROTECTED_PREFIXES) or rel == ".github/workflows"


def inside_root(rel):
    target = (ROOT / rel).resolve()
    return target == ROOT or ROOT in target.parents


def apply_zip(zpath):
    written, deleted, skipped = 0, 0, []
    with zipfile.ZipFile(zpath) as zf:
        bad = zf.testzip()
        if bad:
            raise zipfile.BadZipFile("corrupt member: " + bad)
        for info in zf.infolist():  # validate everything before writing anything
            if not info.is_dir() and (clean(info.filename) is None or not inside_root(clean(info.filename))):
                raise ValueError("unsafe path in zip: %r" % info.filename)
        delete_lines = []
        for info in zf.infolist():
            if info.is_dir():
                continue
            mode = info.external_attr >> 16
            if mode and stat.S_ISLNK(mode):
                skipped.append((info.filename, "symlink"))
                continue
            rel = clean(info.filename)
            if rel is None or not inside_root(rel):
                raise ValueError("unsafe path in zip: %r" % info.filename)
            if rel == "_delete.txt":
                delete_lines = zf.read(info).decode("utf-8").splitlines()
                continue
            if protected(rel):
                skipped.append((rel, "protected path"))
                continue
            dest = ROOT / rel
            dest.parent.mkdir(parents=True, exist_ok=True)
            with zf.open(info) as src, open(dest, "wb") as out:
                shutil.copyfileobj(src, out)
            if rel.endswith(".sh") or rel.endswith(".py"):
                os.chmod(dest, 0o755)
            written += 1
        for line in delete_lines:
            line = line.strip()
            if not line or line.startswith("#"):
                continue
            rel = clean(line)
            if rel is None or not inside_root(rel):
                raise ValueError("unsafe path in _delete.txt: %r" % line)
            if protected(rel):
                skipped.append((rel, "protected path (delete)"))
                continue
            target = ROOT / rel
            if target.is_dir() and not target.is_symlink():
                shutil.rmtree(target)
                deleted += 1
            elif target.exists() or target.is_symlink():
                target.unlink()
                deleted += 1
            else:
                skipped.append((rel, "delete: not found"))
    return written, deleted, skipped


def main():
    zips = sorted(p for p in ROOT.glob("*.zip") if p.is_file())
    if not zips:
        print("apply_zips: no zip files in repo root, nothing to do")
        return 0
    failed = False
    for z in zips:
        print("apply_zips: applying %s" % z.name)
        try:
            written, deleted, skipped = apply_zip(z)
        except Exception as exc:  # noqa: BLE001 - report every failure kind
            print("apply_zips: FAILED %s: %s" % (z.name, exc))
            z.rename(z.with_name(z.name + ".bad"))
            failed = True
            continue
        print("apply_zips:   %d file(s) written, %d path(s) deleted" % (written, deleted))
        for rel, why in skipped:
            print("apply_zips:   skipped %s (%s)" % (rel, why))
        z.unlink()
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
