# Bringing 1.1.0 (weapons, tools and boss counters) to a port branch

1.1.0 adds:
- 15 weapons and tools;
- titan elements;
- weapon evolution;
- boss weaknesses;
- 4 treasure enchantments;
- Celestial Oil and the Steadfast potion;
- Codex and JEI pages;
- 14 new GameTests.

It was built and verified on develop (MC 1.21.1, NeoForge 21.1.219).

**Reference material:**
- **The feature as a diff:** `git diff d351979 0f2d9c7`. d351979 is develop just before the merge; 0f2d9c7 is the merge commit. Exclude the changelog/version hunks; you set those yourself.
- **Spec:** `git show develop:docs/superpowers/specs/2026-11-18-weapons-design.md`.
- **Implementation notes:** `git show develop:docs/ports/NOTES-feature-weapons.md`. They list which files use loader APIs, plus gotchas.
- **The previous branch in your chain**, if your brief names one: it already has the feature adapted to a neighbouring version. Its diff for the feature is usually the best template.

## What to do

1. **Apply the feature.**
   - Apply the diff to your branch 3-way, then make it compile and work for your Minecraft version and loader. Use the port notes in `docs/ports/` on your branch for the API differences this branch already solved: data components vs NBT, enchantment formats, GameTest harness, GeckoLib version, networking, Forge vs NeoForge.
   - Keep ids, values, behaviour, texts and art exactly as on develop.
   - **Enchantments:** data-driven enchantment JSON exists from 1.21 on. On 1.20.x, implement the same four enchantments as Java `Enchantment` subclasses: same ids, max levels, applicability, exclusivity, treasure-only, not tradeable by librarians.
   - **Steadfast potion brewing:** use the loader's brewing API for your version.
   - **JEI:** if your branch has no JEI, skip only the JEI parts.
2. **Version:**
   - Set `mod_version=1.1.0`.
   - Make the changelog identical to develop's `release/curseforge/changelog.md`.
3. **Verify by running things**, and look at every screenshot with the Read tool:
   - `./gradlew build` passes, and datagen is rerun and committed.
   - All GameTests pass, the old ones plus the 14 `WeaponTests`. Report the count.
   - **Targeted showcase** (develop's `client/Showcase.java` has the new steps): the weapons wall (all 15 items × 3 stages), the titan element shots, every ability HUD shot, enchantments, steadfast, the JEI weapon pages if JEI exists, and the Codex weapons chapter.
     - Compare with develop's shots in `C:\modwork\ca_feature\weapons\run\screenshots\`.
     - Also check one armor shot and one boss shot, to make sure nothing regressed.
   - **Production server** (the official installer server for your target, as in PORTING.md) with your jar + GeckoLib (+JEI):
     - start it;
     - `give` a few weapons and an enchanted book;
     - summon a boss;
     - stop it;
     - the log must show no mod errors.
4. **Release jar:**
   - Build `celestialascent-1.1.0+<mc>-<loader>.jar` and copy it to `C:\modwork\celestial_ascent\release\curseforge\files\`.
   - Delete the `celestialascent-1.0.0+<mc>-<loader>.jar` of your target there.
5. **Notes:** write `docs/ports/NOTES-1.1.0-<loader>-<mc>.md`: what had to change for this version, and gotchas for the next branch. Commit everything on your branch.

## Rules

- Work only in your assigned worktree and branch. Commit often; never push or force.
- Don't touch other worktrees or `C:\modwork\celestial_ascent`, except the release jar copy and delete.
- Use your assigned server port.
- **Report** at most 250 words:
  - status;
  - test count;
  - what you verified visually;
  - anything that differs from develop, and why;
  - the jar path.

## Polish fixes (part of 1.1.0, required too)

After the feature merge, develop got the polish fixes `01c6fda..478dd30`. They are described in `git show develop:docs/ports/NOTES-polish.md`.

**Bring over:**
- **Sky Altar:** the "open night sky" line moves below the output slot; shorter DE text; regenerated GUI art.
- **Client event handlers:** handlers that shared a name and an event in one package get distinct names. Forge's EventBus collides on them.
- **GameTests:**
  - boss clean-up;
  - clear the Storm Titan's thunderstorm at run start, after boss tests and in `weaknessResistanceAndCap`;
  - `titanKillRecordsProgressAndOwnedLoot` alone in its own batch or environment.

**Only where ProjectE exists** (develop and forge-1.20.1):
- **EMC values:**
  - fixed values only on boss drops, world blocks and coins;
  - station recipes become `pe_custom_conversions`;
  - armor repair asks ProjectE for the value;
  - `test/EmcTests` checks output ≤ inputs for every recipe.

Skip whatever your branch already has in equivalent form.

**Check:**
- Take a Sky Altar screenshot with the warning showing, in EN and DE.
- Run the full GameTest suite 3 times in a row; it must pass every time.
