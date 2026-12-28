"""C1 art proof (bytes): sha256 of every file under the mod's assets, the generated resources, both boss families'
previews, the armour and weapon previews (the 3D weapons' too) and the timings, bytes as on disk, sorted by path; one "hash  path" line each.
B3b's E4h hash with C1's three more folders (tools/art/armor/preview, tools/art/preview, src/generated/resources) and the
3D weapons' (tools/art/weapons3d/preview).
Datagen's own cache (src/generated/resources/.cache, that folder only) is left out: git-ignored and shipped nowhere, it
is rewritten with a new timestamp whenever a provider's output changes, and the outputs it describes are hashed anyway.

The hashes compare one working copy with itself (before and after a regeneration), never two checkouts: they are of the
bytes on disk, so line endings (core.autocrlf) and git-ignored leftovers differ from one checkout to another.
Every folder must exist: a missing one stops the run (exit 1) rather than hash nothing, and so does a folder below one
that cannot be read (os.walk would skip it silently). Prints each folder's count, then the total.
python -I tools/art/proof/hashes.py OUT"""
import hashlib
import os
import sys

REPO = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", ".."))
DIRS = ["src/main/resources/assets/celestialascent", "src/generated/resources", "tools/art/bosses/preview",
        "tools/art/titans/preview", "tools/art/timings", "tools/art/armor/preview", "tools/art/preview",
        "tools/art/weapons3d/preview"]
CACHE = os.path.join(REPO, *"src/generated/resources/.cache".split("/"))   # datagen's own cache: see above


def fail(err):
    """os.walk's error handler: a folder it cannot list stops the run."""
    raise err


def main(out_path):
    missing = [d for d in DIRS if not os.path.isdir(os.path.join(REPO, *d.split("/")))]
    if missing:
        raise SystemExit(f"hashes.py: missing folder(s) under {REPO}: {', '.join(missing)}")
    out = []
    for d in DIRS:
        n = len(out)
        for root, dirs, files in os.walk(os.path.join(REPO, *d.split("/")), onerror=fail):
            dirs[:] = [x for x in dirs if os.path.join(root, x) != CACHE]
            for f in files:
                p = os.path.join(root, f)
                with open(p, "rb") as fh:
                    out.append(f"{hashlib.sha256(fh.read()).hexdigest()}  {os.path.relpath(p, REPO)}")
        print(f"  {d}: {len(out) - n} files")
    out.sort(key=lambda s: s.split("  ", 1)[1])
    with open(out_path, "w", encoding="utf-8", newline="\n") as fh:
        fh.write("\n".join(out) + "\n")
    print(len(out), "files")


if __name__ == "__main__":
    main(sys.argv[1])
