#!/bin/bash
# C1 art proof (bytes): regenerates every generated art file. The bosses family (every boss and minion script and the
# stage textures), the titans' build, the armour's build (assets, previews, validate) and the weapon sprites; one
# "exit N" line each (16 when all pass). ./gradlew runData follows it (item models, lang). Run from anywhere.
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
echo "DONE: $fail generator(s) failed"
exit $((fail > 0))
