#!/bin/bash
# C1 art proof (bytes): reruns every generator C1's art can reach: the bosses family (every boss and minion script and
# gen_stages, the stage textures), the titans' build without its previews (build_all.py --no-preview), the armour's
# build (assets, previews, validate), the oil and the Steadfast icon (gen_weapons.py), the 25 weapons (weapons3d/build.py:
# models, textures, icons, previews), C2's station tabs (gen_station_tabs.py:
# it reads wave2/gen_guis.py's palettes and writes textures/gui/station_tabs.png alone) and the effect icons
# (gen_effects.py: textures/mob_effect/ but Steadfast's, and preview/effects.png); one "exit N" line each (19 when all
# pass).
# ./gradlew runData follows it (item models, which look for the 3D weapons' files; lang). Run from anywhere.
# Left out, though hashes.py hashes their outputs too: the other top-level generators (gen_*.py but gen_weapons,
# gen_station_tabs and gen_effects, blockmodel.py, model_preview.py, build_all.py), wave2/*, fx/gen_fx_textures.py, and
# the bosses' and titans' preview scripts (lineup, stage_preview, geo_preview and the like). None of them imports
# tools/art/armor/*, and of what this script runs only gen_weapons.py and gen_effects.py are imported elsewhere (by
# the top-level build_all.py, which reruns every top-level generator), so their outputs must stay as they are; a
# change to a module they import needs them added here. gen_station_tabs.py reads wave2/gen_guis.py's THEMES, so a
# palette change there shows up as a changed station_tabs.png.
# Every generator runs unbuffered (python -u), so its last lines (validate's count among them) come whole and in order.
# The script exits 1 if any generator failed: a crashed generator leaves its old files, which the hashes would call
# unchanged, so a chain "regen_all.sh > LOG && ./gradlew runData && hashes.py" stops there.
set -u
ART="$(cd "$(dirname "$0")/.." && pwd)"
fail=0

# gen LINES SCRIPT [ARGS...]: runs one generator, shows its last LINES lines and "exit N", counts a failure.
gen() {
  local lines=$1
  shift
  python -B -u "$@" 2>&1 | tail -"$lines"
  local rc=${PIPESTATUS[0]}
  echo "exit $rc"
  if [ "$rc" -ne 0 ]; then fail=$((fail + 1)); fi
}

cd "$ART/bosses"
for f in sentinel_construct ender_colossus astral_seraph nebula_leviathan sun_herald void_sovereign first_ascendant crystal_warden ember_acolyte riftling shield_drone starling gen_stages; do
  echo "=== $f"
  gen 3 $f.py
done
cd "$ART/titans"
echo "=== titans build_all --no-preview"
gen 4 build_all.py --no-preview
cd "$ART/armor"
echo "=== armor build_all"
gen 4 build_all.py
cd "$ART"
echo "=== gen_weapons"
gen 2 gen_weapons.py
echo "=== weapons3d build"
gen 10 weapons3d/build.py
echo "=== gen_station_tabs"
gen 2 gen_station_tabs.py
echo "=== gen_effects"
gen 2 gen_effects.py
echo "DONE: $fail generator(s) failed"
exit $((fail > 0))
