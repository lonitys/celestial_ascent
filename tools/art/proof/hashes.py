"""C1 art proof (bytes): sha256 of every file under the mod's assets, the generated resources, both boss families'
previews, the armour and weapon previews and the timings, bytes as on disk, sorted by path; one "hash  path" line each.
B3b's E4h hash with C1's three more folders (tools/art/armor/preview, tools/art/preview, src/generated/resources).
Datagen's own cache (src/generated/resources/.cache) is left out: git-ignored and shipped nowhere, it is rewritten with
a new timestamp whenever a provider's output changes, and the outputs it describes are hashed anyway.
python -I tools/art/proof/hashes.py OUT"""
import hashlib
import os
import sys

REPO = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", ".."))
DIRS = [r"src\main\resources\assets\celestialascent", r"src\generated\resources", r"tools\art\bosses\preview",
        r"tools\art\titans\preview", r"tools\art\timings", r"tools\art\armor\preview", r"tools\art\preview"]
out = []
for d in DIRS:
    for root, dirs, files in os.walk(os.path.join(REPO, d)):
        dirs[:] = [x for x in dirs if x != ".cache"]   # datagen's own cache: git-ignored, rewritten when a provider's output changes
        for f in files:
            p = os.path.join(root, f)
            with open(p, "rb") as fh:
                out.append(f"{hashlib.sha256(fh.read()).hexdigest()}  {os.path.relpath(p, REPO)}")
out.sort(key=lambda s: s.split("  ", 1)[1])
with open(sys.argv[1], "w", encoding="utf-8", newline="\n") as fh:
    fh.write("\n".join(out) + "\n")
print(len(out), "files")
