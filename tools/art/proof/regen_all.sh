#!/bin/bash
# C1 art proof (bytes): regenerates every generated art file. The bosses family (every boss and minion script and the
# stage textures), the titans' build, the armour's build (assets, previews, validate) and the weapon sprites; one
# "exit N" line each (16 when all pass). ./gradlew runData follows it (item models, lang). Run from anywhere.
set -u
ART="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ART/bosses"
for f in sentinel_construct ender_colossus astral_seraph nebula_leviathan sun_herald void_sovereign first_ascendant crystal_warden ember_acolyte riftling shield_drone starling gen_stages; do
  echo "=== $f"
  python -B $f.py 2>&1 | tail -3
  echo "exit ${PIPESTATUS[0]}"
done
cd "$ART/titans"
echo "=== titans build_all --no-preview"
python -B build_all.py --no-preview 2>&1 | tail -4
echo "exit ${PIPESTATUS[0]}"
cd "$ART/armor"
echo "=== armor build_all"
python -B build_all.py 2>&1 | tail -4
echo "exit ${PIPESTATUS[0]}"
cd "$ART"
echo "=== gen_weapons"
python -B gen_weapons.py 2>&1 | tail -2
echo "exit ${PIPESTATUS[0]}"
echo DONE
