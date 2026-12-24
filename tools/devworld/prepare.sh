#!/usr/bin/env bash
# Prepares a REAL-TERRAIN dev world (seed 1448277976, normal overworld generation) for the showcase and dev servers.
#
# Why: runGameTestServer writes its seed-0 superflat level.dat over whatever world it opens (in this repo it opens
# run/world, but older checkouts used run/devworld, whose level.dat is flat since then). A showcase or bench run in such
# a world generates flat land without our structures. The region files of run/devworld are still the real seed's land;
# only its level.dat is wrong.
#
# What: copies run/devworld (regions, player data) to the target unless --fresh, and puts tools/devworld/level.dat in.
# That level.dat is the intact one of the retrogen test world (celestial_ascent/run/retroworld, made on 1.21.1 with
# this mod; 1.7 KB, no player data): seed 1448277976, minecraft:noise overworld. The script checks both before copying.
#
# Usage (from the repo root):
#   bash tools/devworld/prepare.sh                    run/saves/devworld   (./gradlew runClient -Pshowcase)
#   bash tools/devworld/prepare.sh --server bench     run/bench            (./gradlew runServer -PserverWorld=bench)
#   bash tools/devworld/prepare.sh --fresh ...        only the level.dat: every chunk is generated anew (benches)
#   bash tools/devworld/prepare.sh --save mytour      run/saves/mytour     (-PshowcaseWorld=mytour)
# The target is deleted first. The ruin tour's sites (client/RuinTour) lie in land run/devworld never generated.
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
LEVEL_DAT="$ROOT/tools/devworld/level.dat"
SEED=1448277976
target="$ROOT/run/saves/devworld"
fresh=0
while [ $# -gt 0 ]; do
  case "$1" in
    --server) target="$ROOT/run/$2"; shift 2 ;;
    --save) target="$ROOT/run/saves/$2"; shift 2 ;;
    --fresh) fresh=1; shift ;;
    *) echo "unknown argument: $1" >&2; exit 2 ;;
  esac
done
# The level.dat must be the real-terrain one: its seed and a noise (not flat) overworld generator.
python - "$LEVEL_DAT" "$SEED" <<'PY'
import gzip, struct, sys
data = gzip.open(sys.argv[1]).read()
pos = [0]
def rd(f):
    v = struct.unpack_from('>' + f, data, pos[0]); pos[0] += struct.calcsize('>' + f); return v[0]
def string():
    n = rd('H'); v = data[pos[0]:pos[0] + n].decode('utf-8', 'replace'); pos[0] += n; return v
def payload(t):
    if t in (1, 2, 3, 4, 5, 6): return rd({1: 'b', 2: 'h', 3: 'i', 4: 'q', 5: 'f', 6: 'd'}[t])
    if t == 7: n = rd('i'); pos[0] += n; return None
    if t == 8: return string()
    if t == 9: tt = rd('b'); n = rd('i'); return [payload(tt) for _ in range(n)]
    if t == 10:
        o = {}
        while True:
            tt = rd('b')
            if tt == 0: return o
            k = string(); o[k] = payload(tt)
    if t == 11: n = rd('i'); pos[0] += 4 * n; return None
    if t == 12: n = rd('i'); pos[0] += 8 * n; return None
    raise ValueError(t)
t = rd('b'); string()
wg = payload(t)['Data']['WorldGenSettings']
gen = wg['dimensions']['minecraft:overworld']['generator']['type']
if wg['seed'] != int(sys.argv[2]) or gen != 'minecraft:noise':
    sys.exit('tools/devworld/level.dat is not the real-terrain world: seed %s, overworld %s' % (wg['seed'], gen))
PY
rm -rf "$target"
mkdir -p "$target"
if [ "$fresh" = 0 ] && [ -d "$ROOT/run/devworld" ]; then
  cp -r "$ROOT/run/devworld/." "$target/"
fi
cp "$LEVEL_DAT" "$target/level.dat"
rm -f "$target/level.dat_old" "$target/session.lock"
echo "prepared $target (seed $SEED$([ "$fresh" = 1 ] && echo ', fresh'))"
