# Stars lane notes (Astral Seraph, Nebula Leviathan, Sun Herald)

Notes of the Stars lane for the phase-3 merge: per boss, what was decided where the spec was open, every shared file
touched and why, and the gotchas. The lane guide (`docs/bosses2/LANE-GUIDE.md`) is the manual; these notes only add.

## Astral Seraph

Done: stage a (mechanics, minion, texts, tests) and stage b (the full animation set, its intro and death effects, the
full showcase tour). Code: `stars/AstralSeraph.java`, `stars/CrystalWarden.java`, `test/AstralSeraphTests.java`; art
`tools/art/bosses/astral_seraph_anims.py` (every 2.0 clip; `astral_seraph.py` keeps the model, the shaders and the 1.x
"phase"), `tools/art/bosses/crystal_warden.py`; timings `tools/art/timings/astral_seraph.json`. Stage b's own section is
"Animations (stage b)" below.

### Moveset, numbers and timings

Damage stays in the seraph's 1.x range: single hits 9 (wing gust) to 18 (dive). The seraph had no damage over time in
1.x, so none of its new moves has any: the feather storm is three volleys of single hits, the radiant wells strike once
every 2 s. Every designed hit lands: hits of one run on one victim come 12 ticks apart (`HIT_GAP`: a player ignores a hit
no stronger than the last for 10 ticks, and exactly 10 apart a hit can still meet 11 ticks of it), and the halo disc
clears its own outward hit's immunity before its return hit. The moves that hit each victim once (the dive, the disc each
way, the nova, the choir's burst) mark it struck only when `strike` (`CelestialBoss`, from the base) says the hit landed:
a hit swallowed whole (immunity, a mod; a hit a shield blocks counts as landed since the base's 3a9c5d9) is tried
again while the victim is in reach (the disc and the nova reach a point for about two ticks, the dive in its next segment
if the victim stands in it, the burst from its other crystals).

| Attack | Stages | Windup / active / recovery | Damage | Range, cooldown, weight | What happens |
|---|---|---|---|---|---|
| `light_lances` | 1-3 | 16 / 26 / 16 | 16 per lance | 0-40, 80, 13 | 3 waves 12 ticks apart, one lance per enemy player (and the target) where it will be in 10 ticks (at most 0.6 off along each axis); a circle (r 1.8) fills while the crystal falls 18 blocks (14 ticks); the hit is the column it fell through; wave 0 lands on the impact |
| `wing_gust` | 1-3 | 14 / 4 / 14 | 9 + push 2.2 | 0-16, 70, 11 | a cone (32 degrees, 16 long) on the ground under it toward the target; at a flier, the cone lies at the flier's height and hits only there |
| `dive` | 1-3, gap closer | 16 / 10 / 16 | 18, once | 4-30, 90, 11 | rears up (6 ticks), swoops to the strip's start (there on the impact), skims along it 8 segments of 1.25 blocks, one a tick; the strip starts 2 blocks short of the target, on the ground or at a flier's height; `when(isEnemy)` |
| `halo_disc` | 1-3 | 14 / 20 / 14 | 11 out, 11 back | 4-20, 100, 11 | a lane 16 long from 2 blocks in front of it (at a flier's height for a flier); the disc flies out 8 ticks, hangs 3 (the last of them is the turn), back 8; hits within 1.6 of the disc on the lane, once each way; the lane a channel while it flies |
| `radiant_nova` | 2-3 | 20 / 28 / 16 | 14 | 0-24, 160, 10 | a ring (band 0.9) from under it races out 0.9 blocks a tick to 24; it hits only within 1 block of the ground (jump it) |
| `feather_storm` | 2-3 | 14 / 26 / 16 | 9 per volley | 0-16, 110, 10 | a cone (28 degrees, 14 long), three volleys 12 ticks apart, the cone a channel; at a flier, the cone at its height, as the gust's |
| `crystal_wardens` | 2-3 | 16 / 4 / 14 | - | 0-40, 600, 6 | two Crystal Wardens; `when` minions are on and fewer than 3 are alive (the cap of 4 holds anyway) |
| `judgement_beam` | 3 | 18 / 38 / 16 | 12 per strike | 0-32, 140, 10 | four strikes 12 ticks apart; each strike's circle (r 1.6) appears where the target is (ground, or a flier's height) 16 ticks before it lands; the hit is the column under the 22-block beam |
| `crystal_choir` | 3, ultimate | 18 / 6 / 14 | 12 burst (ultimate) | 0-30, 600, 9 | 3 star crystals on pedestals of starlit starstone 9 blocks round it (timed, tagged arena edits); each heals 1.5 % of its health a second; after 300 ticks the unbroken ones burst (reach 4; steady zones 40 ticks before); the burst's time is saved |

Effective totals per move, on one player, with vanilla's immunity frames (the fix round's tests check the lances' and
the disc's with real immunity frames):

| Move | Before the fix round (nominal / what landed) | Now (designed = what lands) |
|---|---|---|
| `light_lances`, standing still | 5 x 16 = 80 / 48 (every second wave swallowed) | 3 x 16 = 48 (1.x landed 48 too: 8 waves 4 ticks apart, 3 of them through the immunity) |
| `wing_gust` | 9 / 9 | 9 |
| `dive` | 18 / 18 | 18 |
| `halo_disc`, on the lane | 22 / 22 near it, 11 from ~9 blocks along, 11 or 0 past ~14.4 | 22 anywhere on the lane |
| `radiant_nova` | 14 / 14 | 14 |
| `feather_storm`, staying in the cone | 27 / 18 | 27 |
| `judgement_beam`, standing still | 72 / 36 | 48 (4 x 12); 0 while moving |
| `crystal_choir` burst, beside an unbroken crystal | 12 / 12 | 12 (ultimate) |
| radiant well (no arena edits), standing in it | 9 every 40 ticks | the same |

No move now deals more than designed; the beam's strikes went from 6 x 12 to 4 x 12 so that the stand-still total (48)
matches the lances' and stays under the nominal 72.

Combo `falling_light`: `dive` -> `wing_gust` -> `light_lances`, stage 2 and 3, weight 9, cooldown 400, range 4-30. No link
skips its windup (no `_chain` clips).

Arena: as stage 2 begins, 3 crystal pillars rise round the ground under it (radius 8, tried at 6.5 and 9.5 too), 120
degrees apart, a row every 3 ticks: two rows of starstone bricks, starlit starstone, a star crystal on top. Each pillar
is its own tag (`seraph_pillar_0..2`), standing with the fight. While any pillar keeps its crystal, the seraph takes 70 %
of the damage. A pillar without its crystal crumbles (its edits end) within half a second.

### Decisions where the spec was open

- **No variant.** The spec's Seraph entry names none (only the Frost Titan's does), and its nine moves are within the 8-10
  the spec asks for.
- **The combo runs from stage 2** (the spec gives no stage): in stage 1 the seraph has its three links but nothing else of
  weight, and a combo there would make stage 1 harder than the rest.
- **"While a pillar stands"** means while its crystal stands: the crystal (hardness 1.5, breakable by hand, in reach from
  the ground: it sits 3 blocks up) is the part players break, and the rest of the pillar then crumbles. Breaking the
  starstone under it pops the crystal too.
- **The 30 % less damage is 30 % less health lost**: it scales what armour, enchantments and effects leave, in
  `LivingDamageEvent.Pre` (`AstralSeraph.PillarWard`, lowest priority, a nested `@EventBusSubscriber`), after the 8 % cap,
  so a capped hit is reduced too, and a magic hit (past armour) the same. Armour piercing pierces the armour only, never
  the ward: a stage-3 Void weapon loses exactly 30 % to it too (in `getDamageAfterArmorAbsorb`, where the first round had
  it, the Void's ARMOR reduction modifier scaled the ward's share along with the armour's: 0.88 got through, not 0.7).
  The poise and the loot share count the health lost, so the cut hit. Damage that bypasses invulnerability (`/kill`) is
  not cut. **For phase 3:** while shielded, one capped hit no longer staggers it (8 % x 0.7 x armour stays under the 6 %
  poise).
  Since B1 Task 12: no `PillarWard`; the ward's cut is `AstralSeraph.reduceFinalDamage`, the boss's own step inside the
  safety net's (`CelestialBoss.finalDamage`), see LANE-GUIDE §3.11. Since Task 23 the poise share is 0.09: two capped
  hits stagger it shielded too (BALANCE.md Task 23).
- **Without arena edits** a refused pillar is a radiant well (a `Hazard`, radius 2.5, 400 ticks, strikes 9 every 40
  ticks), which never strikes during the stage change's scene (rule 4.6) and does not shield the seraph: there is
  nothing to break, so nothing can end a shield. A refused choir crystal is a well too (steady zone, Glowing for whoever
  stands in it), with no healing, and it bursts with the others.
- **The Crystal Warden floats** in look and in fall (no fall damage, no steps, its loop is `fly`), but moves on ground
  paths like every minion: `BossMinion` has no flight AI, and a flying minion that can strand itself over the void is
  worse than one that hovers a hand above the floor. It rams for 6 and weakens (Weakness I, 3 s): a warden saps
  strength. 30 health.
- **"Air: chases fliers"**: a flying target makes it fly faster (0.9 instead of 0.45), closer (orbit 4 instead of 9) and
  level with it (1.5 above instead of 6). It has no anti-air move, and the flying rule never asks a flying boss. The chase
  starts at once for a target that glides or flies, after 60 ticks (the flying rule's wait) for one only more than 6
  blocks above the ground (not while levitated), and ends once the target has been down 20 ticks: a drop off a ledge
  does not flip the hover.
- **Its moves aim at a flier where it flies** (`aimGround`): a target gliding, flying or more than 6 blocks up gets its
  zones at its own height (as the no-ground answer already did); the lances and the beam hit the whole column they come
  down through (18 and 22 blocks), measured by the feet as the zone is (no lower than its 3 blocks below: a player in a
  pit beside a circle, its head reaching in, is not hit); the dive skims at the flier's height; the gust's and the
  feathers' cones lie at the flier's height and hit with that zone (`enemiesIn(zone)`, rule 4.14). Without this a
  hovering flier could not be hit, while the chase brought the seraph into its reach. The first fix round hit with a 3D
  cone from the chest at the flier's eyes instead, which also caught teammates on the ground under its way (while
  chasing, ground players 6-14 blocks out along the aim) with no zone shown there; the zone itself is now the hit. The
  gust's clouds blow from the chest into the zone's middle. The nova stays a ground ring (jump it), the choir and the
  pillars stay on the ground.
- **Hiding**: it blinks next to the hidden target (the default teleport: it is a creature of light, it does not smash
  walls) and, if its wing gust can start, blows the target out of cover with it (`startAttackInternal`).
- **Rule 4.8, no ground**: zones are placed on the ground under a point looked for from the height of whom the attack
  aims at (`lowGround(p, refY)`: the seraph flies 6 blocks over the ground it strikes); with no ground there, the zone lies
  at that creature's height.
- **The choir's burst is saved** (`ChoirBurstAt`) and comes from `passiveTick`, as does its warning: a reload keeps it,
  and its warning belongs to no attack. Its wells (no arena edits) do not survive a reload, by design. Its death ends the
  choir (`die`): no burst left to come or saved, its warnings discarded (`CelestialBoss.die` takes every zone of the boss
  away too, so no warning was left on screen; the burst time was, in memory and in the save).
- **Rule 4.12**: its effects never hit its own minions (the default, `enemiesIn`).
- **Lances aim at the attack's target too**, not only at players: in the showcase (an armour stand) and against a mob
  that took its aggro the lances still fall where they should.
- **The choir's crystals stand on pedestals** (starlit starstone): a lone crystal block was too small to read as an
  ultimate's target in the showcase. Breaking the pedestal pops the crystal too.
- **The halo disc** is three thin gold plates turned 30 degrees apart (a twelve-pointed sun disc with a glowing rim),
  spinning; a single plate read as a gold block. **Blade feathers** are flat gold blades, not rods.
- **The judgement beam is warm gold** (yellow stained glass, full bright, a glowing outline in the seraph's colour), not
  a white rod (the user dislikes white rods and flashes).

### Framework additions and shared files touched

No framework class changed (`boss/*`, `core/Fx`). The pillars' ward is a game-bus listener of the seraph's own, a
nested `@EventBusSubscriber` (`AstralSeraph.PillarWard`, `LivingDamageEvent.Pre`), not a framework hook. (Since B1 Task
12 it is the framework hook `reduceFinalDamage`, see LANE-GUIDE §3.11.) Shared files, all additive:

| File | Change | Why |
|---|---|---|
| `stars/Stars.java` | `CRYSTAL_WARDEN` entity type and its attributes appended | the minion's registration (guide section 1: append) |
| `client/ContentClient.java` | the warden's `MinionRenderer` line | its renderer |
| `datagen/EntityLootGen.java` | one empty loot table line | every monster type needs one (`EntityLootGen.java:63`) |
| `datagen/LangGen.java`, `LangGenDe.java` | only `astralSeraph()`: the warden's name, four hints | texts (then `runData`) |
| `tools/art/bosses/validate.py` | `MINIONS` and `check_minion` (the bosses family's minion contract) | guide section 9: the first lane in ports the titans' minion check; the Empire lane may add theirs to the same dict |
| `client/Showcase.java` | `seraphShots()` and its helpers, one call after `frostShots()` | the showcase |
| `test/AstralSeraphTests.java` | new | the seraph's tests (owned) |

The `-PwriteTimings` run rewrote every timings file, but only `astral_seraph.json` changed in content (the others only
in line endings, put back).

### Borrowed clips (stage a)

`fullAnimationSet()` stays false; the seraph's 1.x clips stay until stage b. Borrowed for the new attacks:

| Attack (ticks) | Plays (clip ticks) |
|---|---|
| `halo_disc` (48) | `attack.wing_gust` (30) |
| `feather_storm` (56) | `attack.wing_gust` (30) |
| `crystal_wardens` (34) | `attack.radiant_nova` (50) |
| `judgement_beam` (72) | `attack.light_lances` (40) |
| `crystal_choir` (38) | `attack.radiant_nova` (50), as in 1.x |

The old attacks keep their own 1.x clips, now shorter than the retimed attacks: `light_lances` 40 of 58, `wing_gust` 30
of 32, `dive` 30 of 42, `radiant_nova` 50 of 64 (stage b replaces them all). For stage b: the halo bone should vanish
(scale) while `halo_disc` flies, and come back on the catch.

All of these are replaced in stage b: every attack plays its own `attack.<id>`, as long as its attack (below).

### Animations (stage b)

`fullAnimationSet()` is true; `AnimationTests` checks the set strictly, validate.py checks it against the timings (the
leads, the lengths, the stage poses). Every clip is in `astral_seraph_anims.py`, on `animkit` (`animkit.attacks` for the
attack clips: `ATTACKS.clip`/`ATTACKS.beat`, no copy of the contract); `astral_seraph.py` keeps the model and shaders
byte-identical and takes `clips()` from it, plus the 1.x "phase" (the grounding pulse's fallback; a flier never gets it).

| Clip | Ticks | What it is |
|---|---|---|
| `idle`, `idle_p2`, `idle_p3` | 80, 60, 40 (loops) | the hover: serene, a slow breath through the wings, the hands at rest; alert, two slow beats a loop, the arms opening and closing; fierce, two strong beats, the arms spread and clawing, a shiver, the halo racing |
| `fly`, `fly_p2`, `fly_p3` | 28, 24, 20 (loops) | the glide, one wingbeat a loop (forward and down, then feathered back and up, the tips a beat behind), the body rocking forward on the downstroke, the robe and arms trailing; wider and quicker; fierce, the arms out |
| `intro` | 120 | wrapped in its six wings (the cocoon), the halo small; the cocoon bursts open on 15 (beat `unfurl`); settles into its hover by 38 (the veterans' cut at 40 lands near the base pose); rises and proclaims, arms up and out, wings spread, the halo blazing (44-96); settles by 112 |
| `phase2` | 70 | jolted, curls into its wings as the veil wings grow, bursts open (16), arms flung up and out, holds it beating, settles by 60 |
| `phase3` | 70 | struck forward as the crown wings break out, rears up, arms to the sky, wings swept into a crown (14), brings its arms down commanding with a great beat (20), holds it beating, settles by 60 |
| `stagger` | 50 | knocked back in the air, slumps (wings drooping, arms and head hanging, the halo tilted and dimmed), feeble beats, a hard beat back into its hover |
| `death` (held) | 140 | reels (beat `blow` 2), shudders with its wings out of time, each wing pair fails on its beat (`wings` 32, 44, 56: a jerk up, then it hangs limp), a last reach to the sky, falls face down (`fall` 72, its chest ends on the timings point `death_core`), hangs, dissolves from the wing tips inward (`dissolve` 96, gone by 112) |
| `attack.light_lances` | 58 | arms raised to the sky, swept down at the ground on each wave (`waves` 16, 28, 40), raised again between |
| `attack.wing_gust` | 32 | rears back, wings drawn forward and up, one great beat down and back on 14 |
| `attack.dive` | 42 | rears up (0-6, `swoop` 6), swoops pitching forward, skims nearly level, arms reaching ahead, wings swept back (16 to `skim_end` 23), flares up to brake |
| `attack.halo_disc` | 48 | reaches up behind its head to the halo, winds up, flings it forward and down on 14 (`throw`), the hand follows it out, beckons at the `turn` (24), sweeps it back behind its head on the `catch` (33) |
| `attack.radiant_nova` | 64 | curls into its wings, arms crossed, bursts open on 20, arms out over the ring, holds to the `ring_end` (47) |
| `attack.feather_storm` | 56 | wings cocked back, flicked forward on each volley (`volleys` 14, 26, 38), cocked again between |
| `attack.crystal_wardens` | 34 | hands raised before it, calling, flung out low to its sides on 16 |
| `attack.crystal_choir` | 38 | hands high over its head, wings swept into a crown, singing; the hands spread forward and out on 18 as the crystals rise |
| `attack.judgement_beam` | 72 | the right arm raised to the sky, the left pointing at its target; the raised arm brought down on each strike (`strikes` 18, 30, 42, 54) |

Decisions:
- **One base pose for every stage** (the rest pose). Its "main" has no blend (`animTransition()` 0, the spinning halo),
  so nothing hides a jump between two clips. A stage-1 attack also plays in stages 2 and 3 and ends on stage 1's base
  pose, where "main" takes over at once with the stage's loop at its first frame: a stage posture of its own would pop
  there on every stage-1 attack. So the stages share the base pose (every loop starts on it, every attack starts and
  ends on it), and differ in how they move (the wingbeat's size and tempo, the arms, the halo's spin, the stage-3
  shiver) and in the parts the renderer grows in. This is the spec's "each phase changes the posture" as far as a
  blend-less model allows; the stage-2/3 attacks still name their `ends` (the contract asks), their `stage_base` adds
  nothing. The glide loops start mid-stroke on the base pose too (an attack's end hands over to "fly" at its first frame
  as often as to "idle"), so the glide has no held lean: the body rocks forward with each downstroke instead.
- **The thrown halo**: the "halo" bone (and the crystal halo riding on it) is scaled to 0 from the throw (14) to the
  catch (33), with a flash before it leaves and a flare as it returns; the inner ring stays. Asserted on the baked file
  (`halo_check`: at the clip ticks that show server ticks 14 to 32, the halo's scale is 0).
- **In the air**: the intro, the stage changes and the death all happen where it hovers. The intro never goes below
  the base pose (it may start low over its altar). The death falls about 2 blocks in the clip; the server keeps
  `DEATH_ROOM` (3 blocks) of air under it until the fall begins (`deathFx`: a seraph killed near the ground, after a
  dive, rises 0.25 blocks a tick as the blow throws it up), so the fall never sinks into the ground. The stagger sags
  at most 4 pixels.
- **Effects** (small golden blade feathers, each scaled down from the feather storm's blade): the intro's ring of 10
  feathers flies off as the cocoon opens (`onIntro`,
  `laterUnlessRemoved(sceneTickOf(INTRO, 15))`), out to its sides and behind it (nothing at the players or across the
  card). The death (`deathFx`, `DeathBeats` as on the Frost Titan): a glint on the blow, two feathers falling from each
  wing as its pair fails, a rush of air as it falls, a ring of 12 feathers and a burst of starlight from `death_core` as
  it dissolves. All small and outside the body. With cinematic scenes off there is no intro; the plain death's effects
  fire on the faster clip's beats (tested).
- **Stage 3's crystal halo rides on the halo** (its child), so every halo scale grows it too: the stage-3 clips scale
  the halo at most 1.16-1.22 (the 48-pixel crystal halo swallowed the figure at 1.6).
- **The 1.x clips** (`anim_idle` ... `anim_death` in `astral_seraph.py`) stay in the file as reference, unexported; only
  "phase" is still exported.

Clipping (`python tools/art/animkit/check.py astral_seraph`): the arms sink up to about 2.7 into the torso at the
shoulders in most clips (the upper sleeve passes under the layered pauldrons and touches the chest box; the 1.x "phase"
clip shows the same 2.1), the curled nova's forearms touch the middle wing tips' arm boxes (1.6); nothing else past
the 1.0 threshold. Feather planes have no thickness, so the check sees only the wings' arm boxes.

Shared files touched in stage b (stage a's table above still holds):

| File | Change | Why |
|---|---|---|
| `tools/art/bosses/validate.py` | the Empire lane's hunks (0baa668/49b8c33), copied as they are: `from animkit.clip import Clip`, head x/y keys allowed in `Clip.HEAD_FREE` clips, the docstring line | the seraph's scene and stagger clips key the head; not their minion-check port (ours is in since stage a) |
| `tools/art/bosses/bosslib.py` | the Empire lane's `export_anims` hunks, copied as they are: a converted boss's file written compact (`_converted`) | the seraph's file is 1.0 MB indented, 350 KB compact; not their `shield_drone` SPIN_WRAP line |
| `client/Showcase.java` | `seraphShots()` grows the tour: named poses in its attack table, then `seraphIntroShots`, `seraphSceneShots`, `seraphDeathShots`, `seraphBlendShots`, `seraphSequence`, `seraphLoopShots` and two cameras (`seraphClose`, `seraphCard`), all called from `seraphShots()` | the full tour (guide section 7) |

Every other animation file rebuilds byte-identical (every boss and minion of both families, rebuilt from its script and
compared). The `-PwriteTimings` run again rewrote the other timings files in line endings only (put back).

Showcase (`-PshowcaseOnly="(hud_)?boss2_(astral_seraph|minion_crystal_warden).*"`): `hud_boss2_astral_seraph_intro`
and `_de`, `_intro_t4..t100`, every attack's zone shot, `_impact` and named poses (`_pose_t<k>` after the impact,
`_pose_m<k>` before it: the halo gone at `halo_disc_impact` and `_pose_t10`, back at `_pose_t20`), `_phase2_t*`,
`_phase3_t*`, `_stage2`, `_stage3`, `_stagger[_t*]`, `_death_1/2/3` (+ `_t46`, `_t84`) and `_plain`, `_blend_start_t*`,
`_blend_end_t*`, `_blend_stagger_t*`, `_idles`, `_idle_p1/2/3`, `_fly_p1/2/3`, the arena, the flier shots and the
minion. Shots under a title card (intro, stage changes, death) are taken from below and in front (`seraphCard`), so the
seraph hovers above the card; the first pass from chest height had it behind the card. A seraph without AI keeps its
body turned away from the camera, so the hover shots use one with its AI and no target (it hovers in place and turns
to the camera).

### Gotchas

- **NeoForge's `actuallyHurt` ignores the amount it is passed**: the health loss is read from the damage container
  (`damageContainers.peek().getNewDamage()`); overriding `actuallyHurt` and scaling its amount does nothing. Nor does a
  cut belong in `getDamageAfterArmorAbsorb`: the container records `newDamage - getDamageAfterArmorAbsorb(...)` as the
  ARMOR reduction, and every ARMOR reduction modifier (the Void weapons' pierce, other mods' armour piercing) then scales
  the cut along with the armour. "Less health lost" goes in `LivingDamageEvent.Pre` (`setNewDamage`), after armour,
  enchantments and effects, which no reduction modifier touches.
- **`CelestialBoss.die` already takes every zone of the boss away** (`discardTelegraphs(null)`, steady ones too); what a
  boss must end itself on death is its own state (a saved time, a list of zones it keeps).
- **Immunity frames swallow designed hits**: a player ignores a hit no stronger than the last for 10 ticks. Space a run's
  hits on one victim 12 ticks apart (10 apart, the order of the player's and the scheduler's ticks can leave 11), or
  clear that victim's immunity for the run's own next hit (the disc). Tests must not reset `invulnerableTime`: that
  hid it here (`tracker`, before the fix round).
- **A zone made inside `laterUnlessDead` belongs to whatever attack runs then** (`currentRunOwner()`), and that attack's
  early end takes it away while the delayed hit still lands. A warning for something no attack owns is a steady zone
  (`telegraph(t.steady(), color, ticks)`), or comes from `passiveTick` (the choir's warning does both). A steady zone
  fades out over its last 5 ticks (the renderer: a hazard ending), so a steady warning lives a few ticks past its hit
  and the hit takes it away (`CHOIR_WARN_SPARE`); the showcase caught it fading 2 ticks before the burst.
- **GameTests next to each other share their players**: the lances fall on every player within 40 blocks and the nova
  reaches 24, so their hits give a neighbouring test's player immunity frames; such tests have batches of their own.
- **Test players have no physics**: a hit's knockback stays in their velocity for good, and a move that leads its target
  (the lances) follows it; a test of a player standing still clears the velocity each tick.
- **Off the floor, chunks may not tick**: the choir's crystals rise 9 blocks round the seraph, partly past the 16x16 floor;
  a player sent beside one, and the seraph circling or blinking to it, could freeze there. The choir tests stand the
  player by the crystal nearest the middle and hold the seraph in place (`holdInPlace`).
- **A scripted flight must not be `mobile()`**: `FlyingBoss` keeps steering toward its orbit during a mobile attack and
  blends that into the attack's movement. The dive is a locked attack that moves itself with `move(MoverType.SELF, ...)`
  each tick (velocity zero): exact path, no drift into the recovery (which must hold still).
- **A flying boss in GameTests** stands on the floor (helper y 2) with no AI until the forced attack: with AI and a target
  it flies off at once to circle the target, off the floor. Tests that let it fly keep the target in the floor's middle.
- **No static `BlockState` of a mod block in a boss class**: the class may load before the block registry; read it
  lazily (`crystal()`).
- **Amethyst-cluster blocks as arena edits**: `set` does not check that a block can survive, and its flags send no
  neighbour updates. The star crystals always go on a full block placed first in the same group (the pillar's starlit
  starstone, the choir's pedestal), over sturdy ground (`freeSpot`).
- **`arena().positions(tag)` drops a broken block**, which is how "a pillar stands" is read (also after a reload). A pillar
  still rising looks broken (no crystal yet): `pillarsRising` keeps the crumble check off until it is up.
- **A hazard started in `onPhaseChange` pulses during the scene**: guard its pulses with `inScene()` (rule 4.6).
- **A swallowed hit, on demand, in a test**: `AstralSeraphTests.swallowNextHit(p)` cancels the player's next hit from a
  seraph (`LivingIncomingDamageEvent`, a listener registered once for the server's life that acts only on flagged
  players). Immunity frames cannot stand in: they last 10 ticks, longer than any hit-once move reaches a point.
- **`AiRuleTests.flyingBossChasesInstead`** still holds (no grounding, air timer 0) with the faster chase.

Stage b:
- **A blend-less boss has no posture per stage** (see "Animations (stage b)"): with `animTransition()` 0, a stage-1
  attack's end hands over to the stage's loop at its first frame at once, so the loops of all stages must start on one
  pose. The contract's stage-pose check passes either way; the pop would only show in game.
- **A swept-back wing cannot hang by its "up" alone**: GeckoLib turns a bone about z after y, so on a wing swept back
  (a large y) a big negative z only tilts it in the frontal plane and it stays horizontal (the first limp wings of the
  death stuck out like a T). Limp wings take little or negative sweep; check the wing tip's direction with FK
  (`animkit.rig.Rig`) before keying.
- **Stage 3's crystal halo is a child of the halo**: scaling the halo for a flare scales the 48-pixel crystal halo too;
  keep stage-3 halo flares small.
- **A scheduled effect shows to a GameTest a tick late**: `Scheduler` runs on `ServerTickEvent.Post`, after the GameTest
  ticker in the same server tick, so a display spawned by `laterUnlessRemoved(n)` is first seen by the test's tick
  callback at scene tick n + 1 (`deathFx` effects, which run in the entity's tick, are seen on their tick).
- **A seraph without AI keeps its body turned** (yaw 0 from the summon's `Rotation`, never turned): showcase shots of a
  hover use one with its AI and no target, which hovers in place and turns to the camera.
- **Title cards cover the middle of the view**: scene shots of a flier are taken from below, looking a little under it
  (`Showcase.seraphCard`), so it hovers above the card.
- **The key-frame sheet's frame** is centred on a standing model (`animkit.sheet.sheet(..., center=)`): the death's
  sheet is centred lower so its fall stays in view.

### Effects (stage c)

Fx 2.0 (LANE-GUIDE §3.10) in place of the seraph's particle clouds and block displays; particles stay as small accents
(a few glints, the gust's clouds, crystal chips). Everything is gold (`GOLD` 0xFFD36B; the thin aims `PALE_GOLD`).
Code: `stars/AstralSeraph.java`; tests `test/SeraphFxTests.java` (13, one of them the three bosses' ambient accents) and the scene tests in `AstralSeraphTests` (now on
the Fx feathers); showcase `seraphFxShots()` (`-PshowcaseOnly="boss2_astral_seraph_fx.*"`, 37 shots, mostly at night on
the starstone island over the void).

| Move / moment | What it draws |
|---|---|
| `light_lances` | while each circle fills, a thin pale aim from the sky (`guideSpec`); `PILLAR_LEAD` (2) ticks before the hit the lance, a pillar of gold light 18 high, shoots down onto the circle (`lanceSpec`); where it lands star shards burst over the circle (STAR debris), the ground flashes (a light pool), a few glints |
| `wing_gust` | at the impact a fan of 7 rays of gold light from its chest down over the whole cone, three sprays of golden feathers of light blown down it, a few clouds |
| `dive` | a streak of light along the skim at its chest's height, its head with the seraph (a tube's head comes in a quarter of its life: `4 x segments` ticks), fading back to front after |
| `halo_disc` | the halo itself stays the gold sun disc (the thrown object, block displays, as before); a streak of light behind it out along the lane (head with the disc), a ring of light where it hangs, a streak back with it; each goes as the disc turns or is caught |
| `radiant_nova` | light gathering in a pool under it through the windup; a ring of light racing out over the arena (`novaSpec`: a ring pool with the new `Fx2.SPREAD`, 0.9 a tick, band 1.8), started a tick before the impact |
| `feather_storm` | each volley a fan of 5 rays down the cone and three sprays of golden feathers fanning over it |
| `crystal_wardens` | star shards flung out low to its sides where the wardens appear |
| `judgement_beam` | each strike: a thin aim while its circle fills, then a pulsing pillar of warm gold light 22 high (`judgementSpec`), a flash and shards where it lands |
| `crystal_choir` | a column of light shoots up from each crystal as it lights; a glow round each pedestal for the choir's 300 ticks (`choirGlowSpec`, gone with its crystal); each heal a pulse of light from each crystal into the seraph; the burst a shell of light over each burst circle (its overshoot ends at the circle's edge) and shards |
| pillars (stage 2) | a column of light up from each crystal as it lights; each ward's thread a thin pale beam from the crystal to the seraph every second |
| radiant wells (no arena edits) | a pool of light over each well for its whole time (`wellSpec`); a short beam of light strikes up through whom it burns |
| stage change | in place of the framework's ground ring (`stageBurst`, overridden): a ring of light racing out under it as far as the shockwave pushes; on the clip's burst (phase2 16, phase3 20: `PHASE2_BURST`, `PHASE3_BEAT`) a shell of light swelling off it (a spreading bubble) and four sprays of feathers out to its sides and behind it; the harmless lances fall as pillars of light |
| intro | the opening cocoon throws four sprays of feathers of light to its sides and behind it |
| death | a glint of light on the blow; feathers falling from each wing pair as it fails; on the dissolve a burst of light (a bubble) from where its chest has fallen, five sprays of feathers round it, starlight falling |
| ambient | in place of vanilla's wax sparkles round it (`ambientParticle()` gone): every 24 ticks a single feather of light drifts off one of its wings, in turn (36 ticks: never stored for late joiners). Its other dull accents (wax sparkles, the gust's clouds) are gone too; crystal chips and a few glow sparkles stay |

**Hits.** A lance and a judgement strike hit the column over their circle (`enemiesInColumn`, the framework's: from 3
below to 18 or 22 above), as the circle shows it; what lands there is a modest pillar of light and a pool of light
exactly the circle's size (the fix round below: a pillar as wide as its circle read as a beige slab). The nova's ring is its hit:
each step strikes the band of the ring drawn (`novaBand`: `Fx2Hits.poolInner` to `poolRadius`, k + 1 ticks into it),
exactly where the old steps' band was (0.9 either side of 0.9 k). Damage numbers and the hazard/blow classes are
unchanged. The gust, the dive, the disc, the feathers and the choir keep their zones: their effects draw what the zone
hits (the rays fill the cone, the streak follows the skim, the burst's shell ends at its circle).

**Framework and shared files** (small, additive):
- `core/Fx2.java`: the flag `SPREAD` (1 << 7): a pool or a dome spreads at constant speed over its whole life (a ring
  pool keeps its band), fading over its last few ticks instead of shrinking or popping; FEATHER's javadoc (`.color`).
  The coordinator's flag allocation for the merge: bit 7 stays `SPREAD` (the Storm/Magma lane's `CLOSING` moves to bit
  11); quality 8-10, Storm/Magma 11-12, Empire 13-14, Stars 15-16 (any new flag of this lane), Frost/Tide 17-18.
- `core/Fx2Hits.java`: `poolRadius`, `poolInner`, `poolEnd`, `domeScale`, `domePop` follow `SPREAD` (`spreadShare`,
  `spreadFade`); nothing changes without the flag (the golden tests hold).
- `client/fx/DebrisPainter.java`: a feather with a colour is tinted and drawn full bright (feathers of light).
- `boss/CelestialBoss.java`: `stageBurst` protected (the Titans lane makes the same one-word change), so a boss draws
  its own stage-change burst; `attackEndedEarly()` for onEnd (whether the attack is cut short: its delayed hits dropped,
  so its effects stop). The other lanes copy it verbatim: keep its name and place.
- `client/Showcase.java`: `seraphFxShots()` and two helpers, one call from `seraphShots()`.
- `test/Fx2PaintTests.java`: the Seraph's real stage-3 mixes in `bossStageThreeMixesHoldAtHigh` (and a log line of each
  mix's cost).

**Budget**: see the fix round below (the real running effects at four players, `StarsFxMixTests`).

**Known limits.**
- No moving sheet kind exists, so the thrown halo stays its block-display disc; its light is the streaks and the ring.
- Light is additive: by day the thin streaks (the dive's, the disc's) and the glows barely show against a bright sky;
  at night everything glows (the fights are on sky islands at night).
- The nova's zone (its fill front rides with the ring) dominates the ring by day from above; at eye height the ring's
  glowing rim reads.
- Feathers drift at the feather's own pace (they reach their landing in 6 to 10 ticks), so the gust's and the storm's
  feathers arrive after their (instant) hits; the rays show the hit's moment.
- The beams' glow ends show the renderer's soft polygon flare (as in the gallery).

### Effects fix round (stage c review)

The review rated the lane "ready after fixes". What changed for the seraph (tests in brackets):
- **Pillars** (the beige slab): a lance is a modest beam (`PILLAR_WIDTH` 1.0, core 0.45; a judgement strike 1.2 and
  0.55, pulsing) onto its circle's middle, and where it lands a pool of light exactly the circle's size (`impactSpec`),
  star shards and a flash; the hit is the circle's column again (`lancePillarLightsWhatItStrikes`,
  `judgementPillarLightsWhatItStrikes`, `judgementStrikesItsCircleOnly`: 0.1 inside struck, 0.25 outside not). The
  renderer caps a beam's flares now (LANE-GUIDE §3.10), so no pillar grows a cap over its top.
- **Hotter light**: the nova, its wall and the shells are `NOVA_GOLD` 0xFFF0C4 (the old gold read brown in the ring);
  the nova's ring starts a tick before the zone fills (it leads). (A low wall of light riding on the ring, a rim
  dome 1.4 high, was tried and dropped: seen from eye height its whole top is edge-on and read as a white disc.)
- **Rim shells** (`StarFx.bubble`: a sphere of light drawn as a rim, clear face-on): the death's dissolve
  (`_death_t98`), the stage-3 burst (`_phase3_t23`), the choir's burst and the stage burst's feathers' shell.
- **Feathers fly over the cone**: the gust and the feather storm throw their feathers up and out over the cone
  (`coneFeathers`) instead of along the ground.
- **By day**: beams lay a ribbon under their glow and streaks (light tubes) a band (the renderer's daylight boost).
- **Ambient accents** never run during the intro (`StarFx.ambientDue`).
- **The stage burst keeps the explosion boom** (`GENERIC_EXPLODE`, volume 1.6, pitch 0.7) with the amethyst resonance
  over it; the ground ring is its own (`StarFx.stageRing`).
- Code: one `StarFx` (shared `PLAYER_HALF`, `SHELL_SWELL`, `AMBIENT_EVERY`, `stageRing`, `bubble`) for the three
  bosses; `beamTargets` is gone (the pillars hit columns).
- Showcase: `-PshowcaseOnly="boss2_astral_seraph_fx.*"` adds `fallen_nova_t12` and `fallen_lances_eye` (the Fallen
  Stars itself, `Showcase.fxWorld`).

### Effects polish pass (after the four lanes' merge)

- **The thrown halo is a disc of light** (it was the known limit "no moving sheet kind"): two flat spinning cones of
  golden light back to back (`discSheet`: a lens with a bright rim, `DISC_GOLD` 0xFFB52E, deeper than its own gold since
  a light sheet pales edge-on), already open as it leaves the hand (started 10 ticks in its past; it fades in over 6, the
  shared fade-in), re-aimed every tick onto where the disc will be two ticks on (`Fx2.Handle.aim`, as the Empire's
  shots), stopped as it is caught or cut; it does not fade in (second round: the fade-in is opt-in), it stands whole as it
  hits from its first step. Its hit is still the circle round it on the lane (unchanged). The block-display
  plates are gone. In a frozen shot the disc shows two ticks ahead of its streak's head (the lead is for live play).
- **By day** after the daylight unification: the lances, the judgement pillars and the feathers read as before
  (`lances_day`, `judgement_day`, `feathers_day`, `nova_day`); nothing changed for them.

## Nebula Leviathan

Done: stage a (mechanics, minion, texts, tests) and its review fix round ("Fix round (stage a)" below), and stage b
(the full animation set, its intro, stage-change and death effects, the full showcase tour; "Animations (stage b)"
below), with the persisting channelled moves (rule 20) and the shield fix of `EdgeGuard`. Code:
`stars/NebulaLeviathan.java`, `stars/Starling.java`, `test/NebulaLeviathanTests.java`; art
`tools/art/bosses/nebula_leviathan_anims.py` (every 2.0 clip; `nebula_leviathan.py` keeps the model, the shaders and
the 1.x "phase"), `tools/art/bosses/starling.py`; timings `tools/art/timings/nebula_leviathan.json`.

### Moveset, numbers and timings

Damage stays in the leviathan's 1.x range: single hits 6 (the coil's squeeze) to 24 (devour); the breath, 4 every 3
ticks in 1.x (one in four landed), is now 8 every 12 ticks. Every designed hit lands: hits of one run on one victim
come 12 ticks apart (`HIT_GAP`), the tide's crushes 40. The bite, the tail's sweep, the burrow's burst and the swallow
hit each victim once and mark it struck only when `strike` says the hit landed; a swallowed hit is tried again on the
next active ticks while the victim is still in the zone (4 for the bite, the sweep and the swallow, 6 for the burst).

| Attack | Stages | Windup / active / recovery | Damage | Range, cooldown, weight | What happens |
|---|---|---|---|---|---|
| `void_bite` | 1-3 | 14 / 4 / 14 | 20 + Wither II 3 s | 3-16, 60, 13 | a circle (r 2.2) at its target fills; it rears back (8 ticks), then lunges so that its jaws (2.4 in front of it) close over the circle on the impact; `when(isEnemy)` |
| `nebula_breath` | 1-3 | 14 / 26 / 16 | 8 per pulse + Darkness 4 s | 0-14, 110, 11 | a cone (25 degrees, 14 long) from under its maw toward its target, a channel while it breathes; three pulses 12 ticks apart |
| `coil` | 1-3 | 20 / 38 / 14 | 6 per squeeze + Slowness II | 0-18, 150, 9 | a ring (r 4) round its target fills while it swoops to the ring's edge (from tick 6); it laps round it (4.5 out, a lap every 16 ticks) and squeezes four times, 12 apart |
| `tail_whip` | 1-3 | 16 / 4 / 14 | 14, once, + thrown 0.8 | 0-18, 90, 10 | it turns its back on its target and backs to 6 blocks from it (by tick 12); a cone (70 degrees each side, 12 long) from there through the target; safe in front of its head |
| `star_rain` | 2-3 | 22 / 26 / 16 | 14 per star | 0-40, 140, 10 | three waves 12 ticks apart; per enemy player (and the target) an aimed star (where it will be in 10 ticks, at most 0.6 off) and a stray one 3.5-6.5 blocks from it; a circle (r 2.4) fills while the star falls 24 blocks (20 ticks); the hit is the column it fell through |
| `burrow_dive` | 2-3, gap closer | 30 / 6 / 16 | 18, once, thrown up 0.8 | 6-40, 160, 10 | rears up (4), plunges 6 blocks under the level it fights at (to tick 10), marks the circle (r 2.5) under its target at tick 10, swims under the ground to below it, rises the last 4 ticks so its head is at the surface on the impact, bursts out (the column over the circle, up to 5 above) and rises 3 over it; passes through blocks while it burrows; `when(isEnemy && within HOME_LEASH - 4 of home)` |
| `starspawn` | 2-3 | 16 / 4 / 14 | - | 0-40, 600, 6 | two Starlings; `when` minions are on and fewer than 3 are alive |
| `devour` | 3, ultimate | 50 / 4 / 20 | 24 + Wither II 4 s (ultimate) | 0-26, 380, 9 | it sinks to 1.5 over the ground (by tick 12) and inhales from tick 6: everyone in its reach (r 20, a channel) is drawn toward the circle (r 5) before its maw, which fills; the swallow hits the circle and spits its victims out (0.6) |
| `gravity_tide` | 3 | 16 / 122 / 16 | 12 per crush | 0-16, 260, 8 | its reach (r 16 round the ground under it) fills, then six waves of 20 ticks: pull, push, pull, push, pull, push; at the end of each pull wave its core (r 3.5, filling through the wave) crushes who the pull brought in |

Effective totals per move, on one player (the 1.x numbers with vanilla's immunity frames):

| Move | 1.x (nominal / what landed) | Now (designed = what lands) |
|---|---|---|
| `void_bite` | 20 / 20 | 20 |
| `nebula_breath`, staying in the cone | 44 (11 x 4, 3 ticks apart) / 12 | 24 (3 x 8) |
| `coil`, staying in the ring | 36 (6 x 6, 10 ticks apart) / 18-36 by tick order | 24 (4 x 6) |
| `tail_whip` | - | 14 |
| `star_rain`, standing still | 8 stars of 14 a player, scattered 3 blocks (most missed) | 42 (3 aimed stars); its strays only hit who walks into them |
| `burrow_dive` | - | 18 |
| `devour`, in the circle | 24 / 24 | 24 (ultimate) |
| `gravity_tide`, held in the core | - | 36 (3 x 12); 0 walking against the pulls |

Combo `constrict`: `coil` -> `void_bite` -> `nebula_breath`, stage 2 and 3, weight 9, cooldown 400, range 0-18. No link
skips its windup (no `_chain` clips).

Arena: as stage 3 begins (`onPhaseChange(2)`), the island's rim breaks away: every column within 24 of home and more
than 6 from it whose top lies within 3 of the island's level, whose island is 3 to 16 blocks thick with air under it,
and that lies within 2 of a void column (nothing to stand on within 24 below the island's top). Each column becomes air
from its top down (tag `leviathan_rim`, standing with the fight), in 7 batches 2 ticks apart from tick 16 of the stage
change (`RIM_START`; the last on tick 28, within the plain 30-tick stage change too), swept round home, the top blocks
falling away (`Fx.fly`). On the leviathan's sanctum (radius 13) that is its outer 2 rings.

### Decisions where the spec was open

- **No variant.** The spec's entry names none; its nine moves are within the 8-10 the spec asks for.
- **The combo runs from stage 2** (the spec gives no stage), as the Seraph's: stage 1 is the learning stage.
- **No gap closer in stage 1.** The spec makes `burrow_dive` the gap closer and puts it in stage 2; in stage 1 the
  ranged rule raises the projectile ward (tested).
- **`void_bite` is a circle, not a line**: the spec's "lunging bites" lunge, but the jaws close over one spot (a strip
  would be the Seraph's dive again); the lunge comes in the windup's last 6 ticks, so it is at the circle on the impact
  and stays there, low, through its recovery (the opening).
- **`tail_whip`'s "behind it"**: a flier always faces its target, so a sweep behind it would never reach it. It turns
  its back on its target and backs toward it, and sweeps the wide cone behind it through the target; the turn is the
  tell, the safe spot is in front of its head (past the cone's apex).
- **`gravity_tide`'s damage**: the spec gives only "pull and push waves". The pushes carry no damage (on an island
  their threat is the edge, worse once the rim is gone); the pulls end in a crush of its core, so standing still in a
  pull costs, walking against it costs nothing.
- **Pulls and pushes are escapable everywhere** (trap 10). The server replaces a dragged player's velocity with its own
  each tick, so a per-tick drag p settles at p f / (1 - f) (f: 0.546 on stone, the block's friction times 0.91 on
  other blocks, 0.8 in water, 0.91 in the air). `dragFor` caps p so that this drift is at most 3/4 of the player's own
  push in its medium: walking on land (its movement speed without the sprint's share, so Slowness and Speed count,
  scaled by its block's grip: on ice a fifth), 0.0196 in water, its flying speed in creative flight, 0.0196 drifting in
  the air. On stone the devour and the tide keep their full 0.06 (it settles at 0.072, walking pushes 0.098); a jumping
  player is hardly dragged (0.0015) and keeps its jump; a glider is not dragged at all. The hints "Run from its maw!"
  and "walk against it!" hold in every medium (`pullsNeverBeatTheirWalk`, on the brief's model; to be confirmed by hand
  in game: test players have no physics).
- **`ownPush` is the brief's walking push**: 0.098 a tick for a player walking on stone (its movement speed 0.1 times
  the input's 0.98, times its block's grip), as the corrected brief gives it (walking 0.098, sprinting 0.127, wading
  0.0196). The sprint's share is left out on purpose, so the cap holds for a player who only walks; the margin is the
  cap's 3/4 (on stone 0.75 x 0.098 x 0.454 / 0.546 = 0.061, which still leaves the drags their full 0.06).
- **Rule 4.8, no ground**: zones lie on the ground under a point looked for from the height of whom the attack aims at
  (`lowGround(p, refY)`, 16 deep); with no ground there (it often circles beyond its island's edge, over the void),
  the zone lies at that creature's height, the island's level. Its tail's cone from over the void, its tide and devour
  centred under it, still lie where its target stands.
- **Fliers** (trap 3 and 8): `aimGround` as the Seraph's. A target gliding, flying or more than 6 blocks up gets the
  bite's circle, the breath's and the tail's cones, the coil's ring, the devour's circles and the tide at its own
  height, hit by `enemiesIn(zone)`: a teammate on the ground under them is never hit. The stars and the burrow's burst
  hit the column over their circle (from 3 below it), so a flier over a ground circle is hit by a star, never a ground
  player under a flier's circle. Tested for the bite, breath, tail, coil, burrow, devour and tide with a ground player
  under the flier (the devour's and the tide's: not dragged either), and for the stars with a pig under it (the stars
  aim at every player, so a player there would get stars of its own).
- **"Dives under the island"**: it passes through blocks (`noPhysics`) from its plunge to the last active tick; no
  arena edit (it swims through the ground). Cut short underground, or under its island in the void, it surfaces: it
  rises through the ground to the level it went under (`SURFACE_SPEED` 0.5 a tick) and out of any block, also after a
  reload mid-burrow (saved: `SurfaceTo`) and in its death scene. It never stops inside blocks: after `SURFACE_LIMIT`
  (80 ticks, 40 blocks of rising: under a mountain) it is set down on the ground at its home, or on the first free spot
  over it; with no room there either, it rises on until it is free. The burrow's end must lie within the home leash
  (rule from guide 8), so a target farther away gets the ward.
- **The rim's "at least 3 blocks thick"**: read as "an island column", 3 to 16 blocks of solid island under the top with
  air under it. A thinner rim (a ragged lip, a player's bridge or platform) and a cliff (solid deeper than 16) never
  break. When its batch comes, a column is spared if a living creature is within 2.5 blocks of it (a player, a pet; not
  its own minions), so nobody drops into the void: the patch kept round a player reaches the island inside the 2-block
  rim. It is spared too if something hangs on one of its blocks (an item frame, a painting: the blocks behind it, as
  vanilla's survival check reads them; a leash knot's fence), so their items do not drop into the void. A column within
  4 blocks of where a creature in the air will come down (its position and velocity followed as vanilla moves it,
  `landing`) waits for the last batch and is spared if that still holds then. Only walkers count: players not in
  creative-style flight and mobs with a ground navigation; fliers (bees, parrots, allays, phantoms, ghasts, bats, vexes)
  do not fall, and their simulated "fall" kept rim columns standing in the first version.
- **The rim waits for the shockwave's throw.** The stage change's shockwave throws everyone within about 9 blocks 1.5
  out and 0.525 up: 12-14 blocks, coming down after about 14 ticks. The base shortens that throw so it lands on ground
  (`SafePush`, a8b7e21), but on an island that ground may be rim. The first batch therefore breaks on tick 16
  (`RIM_START`), once the throw is down, and the spares above then see who stands where; 7 batches 2 ticks apart, so
  the last lands on tick 28. A scene of n ticks takes the AI ticks 0 to n - 1 from its start, and a `later(n)` runs
  after AI tick n, when the leviathan acts again: the plain 30-tick stage change takes batches up to tick 29 (the first
  fix round's 8th batch on tick 30 came a tick after it). Tested: `rimBatchesFitTheStageChange` (the numbers, both
  scene modes) and `rimBreaksWithinThePlainStageChange` (scenes off: the rim is gone the first tick the leviathan is
  out of its stage change). This holds with the base's shortened throw and without it.
- **Without arena edits** the refused rim becomes up to 12 nebula rifts (one per 30 degrees round home, on the refused
  rim column nearest the middle of its stretch): `Hazard`s (steady zones, r 2.5) that strike 6 every 20 ticks who
  stands on them, never during a scene. Their spots are saved (`Rifts`), and `passiveTick` starts them again every
  600 ticks while stage 3 lasts, also after a reload (trap 5). Their death ends them. A rift started on a spot first
  discards any rift zone already there (trap 11): a chunk unload calls no `remove()`, so the old leviathan's zones stay
  on in chunks that stay loaded, and the reloaded one used to show each rift twice.
- **The coil's slow lets go with the coil** (trap 7): each squeeze slows (Slowness II) until just after the next one
  (14 ticks), so the last one's slow is over before the coil's recovery ends, and the combo's bite (or any next move)
  meets a player at full speed. The drag reads the player's Slowness too, so a slowed player is dragged less.
- **Hiding**: from stage 2 it answers with its burrow (it comes up under the target through its cover, no arena edit);
  in stage 1, or with the burrow on cooldown, the default blink.
- **Rule 4.12**: its effects never hit its own minions (the default, `enemiesIn`), and its drag never pulls them.
- **The Starling floats** like the Crystal Warden (its look and its fall; ground paths, its loop `fly`): a small star
  serpent of the leviathan's own scales, 24 health, a 5 bite that withers (Wither I, 3 s) like its parent's.
- **`devour` keeps the 1.x pull's 0.06** (1.x: 0.07 horizontally, 0.03 up): horizontal only now, capped as above. Its
  spit is 0.6 (1.x 1.5 up 0.8): on an island a big throw after an ultimate would be a death in the void.
- **The tail's throw is 0.8** (lift 0.3), the burst's 0.8 straight up, both shortened where they would land over the
  void (below).
- **Nothing of the leviathan's moves a player off solid ground into the void** (the coordinator's rule for this boss):
  - *drags* (the inhale, the tide): none on a tick with no ground a step (a block) ahead along the drag
    (`groundAhead`: `SafePush.landsOnGround` on a one-block flat step, ground at most 3 below or water). At the edge
    the drag stops with the player's middle a block from it; its drift carries it about 0.1 on. Creative-style fliers
    cannot fall and are dragged as before.
  - *throws* (the tail's, the swallow's spit, the burst's lift): the throw is added to the velocity the victim has (the
    hit's knockback included) and the sum goes through `SafePush.of` (`thrust`): shortened to 3/4, 1/2, 0.3, 0.15 until
    it lands on ground, else only its lift. The burst counts too: its 0.8 up lengthens the flight of the hit's
    knockback. Since the base's fix 1 (d0a9ad9) `SafePush.of` follows the victim itself: its gravity, Slow Falling, down
    to the ground under it when it is in the air (a jump), safe ground under both its near and far landing.
  - *a hit's own knockback* (vanilla's 0.4 out, 0.4 up from the ground: about 2.6 blocks with its slide; every hit, from
    a star, a rift or a squeeze, from wherever the leviathan is): `EdgeGuard`, a nested `@EventBusSubscriber` on
    `LivingKnockBackEvent`, cancels the knockback and sets the velocity `SafePush.knockback` works out (the base's copy
    of vanilla's, its random direction for a hit with none included, made safe by `SafePush.of`). It acts on hits whose
    victim's last attacker, set by `hurt` the same tick just before the knockback, is a leviathan or a Starling (their
    bite's knockback too). Over ground it is vanilla's. A hit with no direction comes from right over or under its
    victim: the burst comes up under it. Tested: `knockbackNeverThrowsOffTheIsland` (a leviathan's hit at the edge
    shortened, the same hit inland vanilla's 0.4, a zombie's at the edge unchanged, 16 hits from right over an edge
    player all landing on the island) and `airborneVictimsAtTheEdgeComeDownOnTheIsland` (an edge player mid-jump, 1.2
    up and falling at 0.3, hit plainly and swept by the tail: its velocity, followed down to the island's level by the
    test, comes down on the island; the full knockback would land 1.4 out, past the edge).
  - *the devour's circle*: its maw reaches 2.4 out, and it orbits 12 out on a sanctum of radius ~15, so its maw is often
    over the void. The circle's centre is drawn back toward its target, half a block at a time, until there is ground
    under it (`devourCentre`); its inhale pulls toward that centre, so never toward the void.
  - *the rim*: as above, it waits for the shockwave's throw and spares where somebody stands or will land.
  Tested on a floating island (test players have no physics: the velocities and the landing are checked):
  `tidePullStopsAtTheEdge`, `devourCircleStaysOnTheIsland`, `tailNeverThrowsOffTheIsland`,
  `rimSparesWhereAFlungPlayerWillLand`, `rimSparesWhatHangsOnIt`.

### Framework additions and shared files touched

One framework class changed, by four lines: `boss/ZoneGround` (a fix, below). The fix round uses the base's
`boss/SafePush` (a8b7e21) as it is, unchanged. Shared files:

| File | Change | Why |
|---|---|---|
| `stars/Stars.java` | `STARLING` entity type and its attributes appended | the minion's registration |
| `client/ContentClient.java` | the Starling's `MinionRenderer` line | its renderer |
| `datagen/EntityLootGen.java` | one empty loot table line | every monster type needs one |
| `datagen/LangGen.java`, `LangGenDe.java` | only `nebulaLeviathan()`: the Starling's name, five hints | texts (then `runData`) |
| `tools/art/bosses/validate.py` | `starling` in `MINIONS` | its minion contract |
| `boss/ZoneGround.java` (0ecb2d6) | `sample`: a zone with no surface under any of its columns is drawn flat (`isFlat`). **Render only**: client drawing, no hit test or zone placement changes (`groundY` is untouched). **It changes the default for every boss**: any boss's big zone with no ground under it draws flat now. **For phase 3**: promote it to the base (`feature/bosses-2`) as a framework fix | a zone reaching past 3 blocks is laid as a carpet on the ground within 3 blocks under it, so a big zone in the open air (a cone or ring at a flier's height, 8 blocks up) drew nothing at all while it hit: the flier was hit by a zone it was never shown. Now it is drawn flat at its height, as small zones always were. Zones with ground under any column draw as before (over an island's edge only their part over the island). It also shows the Seraph's air cones (gust, feathers), which had the same gap |
| `client/Showcase.java` | `leviathanShots()` and its helpers (`leviathanAttackShot`, `leviathanForce`, `leviathanIsland`, `leviathanArenaShots`, `showLeviathan`, `showStarling`, `leviathanMinionShots`), one call after `seraphShots()` | the showcase |
| `test/NebulaLeviathanTests.java` | new | the leviathan's tests (owned) |

The aim helpers (`lowGround`, `aimGround`, `aloft`, `enemiesInColumn`), `moveToward` and the chase are copies of the
Seraph's, in the leviathan's own class: a shared Stars helper would have meant changing the reviewed Seraph. For phase
3: they could move into `FlyingBoss` together.

The `-PwriteTimings` run rewrote every timings file, but only `nebula_leviathan.json` changed in content (the others
only in line endings, put back).

### Borrowed clips (stage a)

`fullAnimationSet()` stays false; the leviathan's 1.x clips stay until stage b. Borrowed for the new attacks:

| Attack (ticks) | Plays (clip ticks) |
|---|---|
| `tail_whip` (34) | `attack.coil` (60) |
| `burrow_dive` (52) | `attack.star_rain` (50) |
| `starspawn` (34) | `attack.star_rain` (50) |
| `gravity_tide` (154) | `attack.coil` (60) |
| `devour` (74) | `attack.nebula_breath` (50), as in 1.x |

All of these are replaced in stage b: every attack plays its own `attack.<id>`, as long as its attack. Stage a's
notes: the old attacks kept their own 1.x clips, then shorter than the retimed attacks: `void_bite` 26 of 32,
`nebula_breath` 50 of 56, `coil` 60 of 72, `star_rain` 50 of 76. For stage b: the burrow's clip must plunge head first (to tick 10),
stay out of sight (it is under the ground until the impact) and burst up on the impact; the tail whip's turn is the
body's (its yaw turns away from the target over 12 ticks) with the tail lashing on the impact; the coil laps round
its target (its body curved round a 4.5 circle).

### Showcase (stage a)

`-PshowcaseOnly="boss2_(nebula_leviathan|minion_starling).*"` (`Showcase.leviathanShots`): every attack's zones 2
ticks before its impact (`boss2_nebula_leviathan_<attack>`), its `_impact` and named poses (`_pose_m<k>` before the
impact, `_pose_t<k>` after) from a fighter's eye, wide frames after it (`_t<k>`) and before it (`_m<k>`: the burrow
under the ground with its circle at `_m12`, the devour's inhale at `_m30`); at a flier, a floating stand 8 blocks up
(`_flier`: the bite's circle and lunge at its height, the breath's and the coil's zones in the air, the burrow
bursting up through its circle); the arena on a floating island like its sanctum (radius 13): `_arena_before`,
`_arena_phase2`, `_arena_phase3` (its rim broken away), `_arena_during` (the tide on the smaller island),
`_arena_after` (as before), `_stage3` (on the island, toward its far rim, under the card), `_arena_rifts` and
`_arena_rifts_close` (mob griefing off: twelve rifts round the rim); the Starling: `boss2_minion_starling` (close),
`_group` (under the leviathan), `_spawn_t6/_t12`, `_swing` (the tell), `_swing_impact`, `_death_t7/_t12`, `_night`.
A frozen frame shows a fast-moving boss a tick or two behind (the client's interpolation stops with the freeze): the
bite's `_impact` shows it just short of its circle, its `_t2` at it.

The fix round retook the arena shots (`-PshowcaseOnly="boss2_nebula_leviathan_(arena|stage3|rifts).*"`, backed up in
`run/screenshots/nebula_leviathan_fix_round/`): `_stage3`, 24 ticks into the change, now shows the rim mid-fall (its
batches from tick 16), the camera still on the island (the base's shortened shockwave: stage a's shot had it thrown off
the island and looking up at its edge); `_arena_phase3` and `_stage3_end` with the rim gone, `_arena_after` as before.

### Fix round (stage a)

What the quality review asked for, and where it went (details in the bullets above):

| Finding | Fix | Tests |
|---|---|---|
| the rim broke while the stage change's shockwave had players in the air | batches from tick 16, 2 apart (the last on 28 since the re-review); a column waits while somebody in the air will land within 4 of it; columns things hang on are spared | `rimBatchesFitTheStageChange`, `rimSparesWhereAFlungPlayerWillLand`, `rimSparesWhatHangsOnIt`; `rimBreaksAwayAndIsRestored` checks the rim still stands on tick 15 |
| the drags could carry an unresisting player off the island | no drag without ground a step ahead; the devour's circle drawn back onto ground; throws through `SafePush.of`; hits' knockback through `EdgeGuard` | `tidePullStopsAtTheEdge`, `devourCircleStaysOnTheIsland`, `tailNeverThrowsOffTheIsland`; `tailWhipRuns` now asserts the full throw over ground |
| `tail_whip` hit once, no retry | `strike` over its 4 active ticks, marked only when it lands | `tailWhipLandsThroughImmunity` (real immunity frames) |
| surfacing gave up after 80 ticks inside blocks | set down on the ground at home, else rise on until free | `surfacingNeverEndsInBlocks` |
| rift zones doubled after a reload | a rift discards any rift zone on its spot first | `arenaChangesOffFallsBack` (one zone per rift after the reload, all fresh) |
| no "ground player under a flier" tests for the stars, devour, tide | pinned | `starsAtAFlierSpareTheGround` (a pig), `devourAtAFlierSparesTheGround`, `tideAtAFlierSparesTheGround` |
| notes | `ZoneGround` row (render only, every boss's default, phase 3 to the base); `ownPush`'s 0.098 (the corrected brief's walking push since the re-review) | - |

Beyond the review: the hit's own knockback (vanilla's 0.4, every hit) could also throw a player at the rim into the
void; the coordinator's rule covers "no effect of this boss", so `EdgeGuard` shortens it the way `SafePush` shortens
the shockwave. It also covers the Starlings' bites.

Re-review ("ready after fix 1"), the local items:

| Finding | Fix | Tests |
|---|---|---|
| `EdgeGuard` let a hit with no direction through, and vanilla then gave a full 0.4 in a random direction | the knockback always cancelled and given as `SafePush.knockback` works it out (vanilla's random direction included, made safe); before fix 1 merged, `EdgeGuard` picked that direction itself | `knockbackNeverThrowsOffTheIsland` (16 hits from right over an edge player) |
| no test pinned `EdgeGuard` | - | `knockbackNeverThrowsOffTheIsland`: shortened at the edge, vanilla's 0.4 inland, a zombie's unchanged |
| `ownPush`'s note was stale | 0.098 is the corrected brief's walking push | - |
| the 8th rim batch, on tick 30, came a tick after the plain stage change | 7 batches, the last on tick 28 | `rimBatchesFitTheStageChange` (now n - 1), `rimBreaksWithinThePlainStageChange` |
| fliers' simulated fall kept rim columns standing | only walkers count (players not flying, mobs with a ground navigation; no `FlyingMob`, `FlyingAnimal`, bat, vex) | `rimSparesWhereAFlungPlayerWillLand` (a bee and a phantom held over the east and north edges: those columns break) |

Fix 1 (the base's entity-aware `SafePush`, d0a9ad9) is merged: `thrust` goes through the new `SafePush.of` (it follows
the victim itself), `EdgeGuard` uses `SafePush.knockback`, and `airborneVictimsAtTheEdgeComeDownOnTheIsland` pins a
victim mid-jump at the edge. `NebulaLeviathan.landing(e, y)` stays, for the rim only: `SafePush.landing(e, v)` follows
a creature down to the ground within 7 blocks under where it is now (else its own height), while the rim asks where a
creature high over the island comes down onto a given column's level.

### Channelled moves persist (rule 20)

Since the base's `BossAttack.persists()` (05101a7): `nebula_breath` (a cone aimed in `onStart`), `coil` (a ring placed
in `onStart`), `star_rain` (stars on every player; `starTargets` takes a null target), `devour` (its inhale and
swallow through the zones and centre set in `onStart`) and `gravity_tide` (waves and crushes through its zones) are
marked `.persists()`: the first player to die in a group no longer cancels them for the others. Their `onTick` and
`onImpact` never read the live target (`dragFor` reads only the victim, `devourCentre` runs in `onStart`). The targeted
ones keep the default: `void_bite` (the lunge), `tail_whip` (a single sweep), `burrow_dive` (it reads its target at the
mark, tick 10) and `starspawn`. Tested: `everyAttackIsTested` pins the flag per attack, and one test per marked attack
kills its target (a pig) mid-move while a survival player stands in its zone: the attack runs to its end and still
hurts that player (`breathOutlivesItsTarget`, `coilOutlivesItsTarget`, `starRainOutlivesItsTarget`,
`devourOutlivesItsTarget`, `gravityTideOutlivesItsTarget`).

### EdgeGuard and shields (stage b)

`EdgeGuard` no longer sets `hurtMarked`. Vanilla's `hurt` calls `markHurt()` before the knockback for every hit it
sends to the victim's client, and skips it for a hit a shield blocks whole, so that knockback never reaches the
blocker's screen; `EdgeGuard` marked every knockback it reshaped, so a player fully blocking a Starling bite or a
leviathan hit was pushed back 0.4 on screen. It still sets `hasImpulse` (vanilla's `knockback` would). Tested:
`blockedHitIsNotPushedOnScreen` (a shield-blocked hit counts as landed, takes no health, leaves the player unmarked;
an open hit is marked and knocked back vanilla's 0.4; `raiseShield` copied from `Bosses2Tests`, private there).

Later (during the herald's stage b) the base's `boss/BossKnockback` took over: `EdgeGuard` is gone, the tests above
now pin the framework listener (see the herald's section, "Knockback").

### Animations (stage b)

`fullAnimationSet()` is true; `AnimationTests` checks the set strictly, validate.py checks it against the timings (the
leads, the lengths, the stage poses). Every clip is in `nebula_leviathan_anims.py`, on `animkit` (`animkit.attacks`
for the attack clips: `ATTACKS.clip`/`ATTACKS.beat`, no copy of the contract); `nebula_leviathan.py` keeps the model
and shaders byte-identical and takes `clips()` from it, plus the 1.x "phase" (the grounding pulse's fallback; a flier
never gets it). The 1.x clips stay in `nebula_leviathan.py` as reference, unexported, and the anims module reuses its
chain model (`wave_joint`, `heading`, `REST`, `joints_from_headings`).

| Clip | Ticks | What it is |
|---|---|---|
| `idle`, `idle_p2`, `idle_p3` | 80, 60, 40 (loops) | the hover: a wave travelling down the body once a loop (stage 1: the 1.x idle's motion), the jaw breathing, frills and fins drifting; alert, a stronger and quicker wave, fins working, frills flicking; enraged, a fast wave, the jaw snapping in its snarl, a shiver, frills shivering |
| `fly`, `fly_p2`, `fly_p3` | 40, 32, 24 (loops) | the swim: one wave a loop, the body rocking forward with it, the pectoral fins stroking twice, frills and whiskers streaming back as it surges; stronger and quicker; fast, the jaw open and snapping |
| `intro` | 120 | coiled tight in a ball inside the rift behind it (0-12), uncoils out of it from `uncoil` 12, each element of its body unwinding a tick after the one before, drawn out of the rift by 26; settles (near the base pose by 38, before the veterans' cut at 40); rears up and roars (`roar` 60), sweeps its body through a great S, settles by 112 |
| `phase2`, `phase3` | 70 | jolted (0-3), coils in, head bowed, frills and fins folded (3-12), bursts out straight and stretched on `flare` 16, head up, jaw wide, frills (scaled 1.2), fins and fan spread, holds it roaring and shimmering, settles into the new stage's posture by 60 |
| `stagger` | 50 | knocked back, the head jerking up (0-4), slumps, head hanging, body sagging and sinking 6 pixels, jaw open, frills and fins limp (4-12), feeble twitches, shakes its head and lifts back up (38-50) |
| `death` (held) | 140 | the blow rears it up (`blow` 2), death throes (great thrashing waves, the jaw snapping, 6-40), weakening and sinking (40-70), goes slack on `slack` 70 with a last shudder and hangs in a loose U, head drooping, sunk 9 pixels; unravels into stardust tail first, each part shrinking away over 4 ticks on its `unravel` beat (82, 85 ... 106), its head lifting in a last look up; its body and head last (110, gone by 114) |
| `attack.void_bite` | 32 | rears back, the front of its body folding into a striking S, jaw gaping (0-8, `lunge` 8), lunges, body whipping straight, head thrust down at the circle (8-13), snaps shut on 14 with a shake, low through the recovery |
| `attack.nebula_breath` | 56 | rears its head back, jaw shut, frills folded (0-12), thrusts forward with the maw wide on 14, breathes, the head sweeping a little across the cone, recoiling on each pulse (`pulses` 14, 26, 38), shuts its jaw and shakes its head |
| `attack.coil` | 72 | gathers (0-6), swoops (`swoop` 6), its body curling round to its right toward the ring's middle (Java laps it round with the ring's centre on its right), the head turned in and down (6-20); on each squeeze (`squeezes` 20, 32, 44, 56) the coil clenches tighter and the jaw snaps; uncoils by 72 |
| `attack.tail_whip` | 34 | cocks its tail far round to its left, the head looking back over its shoulder (0-12, `turn` 12), trembles, lashes across to its right from 14, crossing behind it on the impact (16) and overshooting by 19, each element 0.4 ticks behind the one before; swings back and settles |
| `attack.star_rain` | 64 | rears up into an arch, head thrown back, roaring, frills and fins flared (0-10), holds the roar, its tail lashing, jolting as each wave lands (`waves` 22, 34, 46) |
| `attack.burrow_dive` | 52 | rears up (`rear` 4), plunges head first, the body arching after it (to `mark` 10), swims under the ground with fast strokes, turns straight up (`rise` 26), bursts out on 30, head thrown back, jaw and frills wide, nearly upright, levels out by 52 |
| `attack.starspawn` | 34 | curls in on itself, head bowed (0-12), trembles, bursts open on 16 as the Starlings appear, head back, roaring, frills and fins spread, body uncurling past straight |
| `attack.devour` | 74 | rears back a little (to `pull` 6), lowers its head and opens its maw wider and wider (to `sink` 12), inhales, gaping, frills flared forward, straining and trembling, the throat pumping; lunges (44-49) and snaps shut on 50, gulps and shakes |
| `attack.gravity_tide` | 154 | coils round into a ring to its right, the head raised (0-16); through each pull wave (`waves` 16, 56, 96) the ring clenches and the maw gapes, snapping shut on the crush (`crushes` 35, 75, 115); through each push wave (36, 76, 116) the ring loosens, frills and fins flare and it roars |

Decisions:
- **A posture per stage.** Its "main" blends 5 ticks (`animTransition()` 5), so unlike the seraph it changes posture
  with the stage (spec section 3): stage 1 hovers in its rest S-curve; stage 2 is alert (the front of its body raised
  6 degrees, the neck 8, jaw parted 5, frills and fins spread, raised 1 pixel); stage 3 enraged (front 10, neck 14,
  jaw 12 in a snarl, frills and fins flared wide, raised 2 pixels) (`POSE`). Loops start on their stage's pose, the
  stage changes end on the new one, and the stage-2/3-only attacks fade it out and back in through `stage_base` (the
  contract's `ends`). A stage-1 attack played in stage 3 starts from rest: the "attack" controller's 4-tick blend
  takes it there, "main"'s 5-tick blend back.
- **Offsets from the rest S-curve.** The model's chain bones carry the rest S-curve (the 1.x idle's wave at phase 0
  plus a static vertical S); the 1.x clips wrote absolute angles minus the rest. The 2.0 clips write offsets from the
  rest, and a travelling wave as its offset from its own phase 0 (`rel_wave`), so every loop starts exactly on its
  stage's pose. A wave stronger than the rest's oscillates round a slightly reversed S (by the extra share); the loops
  keep their lateral amplitude within 1.3 of the rest's and show speed by tempo and fin strokes, so it does not show.
- **The coil curls to its right**, as Java laps it (counterclockwise seen from above, the ring's centre on its right);
  the tide's ring the same way.
- **The tail's lash crosses behind it on the impact**: its sweep starts 2 ticks before (each element 0.4 ticks behind
  the one before), so the tail is in the cone through the active ticks.
- **The intro: a nebula rift.** As the intro begins a rift opens 3.6 blocks behind it (`onIntro`): three dark plates
  (black concrete) before three of purple light (full-bright purple glass, 16 % larger), upright, facing the way it
  faces, turned 30 degrees apart in their plane (a twelve-pointed star 4.4 blocks across), Fx displays opening from a
  point over 8 ticks. It lies coiled in it (the clip moves it 2 blocks back) and uncoils out of it toward the players
  on `introUncoil()`, with a puff of nebula at its head; the rift closes from `introClose()` (the clip's 28, shown its
  lag later: scene tick 34) and is gone 5 ticks later (39), before the veterans' 40-tick intro ends, so both intros
  get it. A roar at 60. Nothing comes toward the players or across the title card. `laterUnlessRemoved`: a leviathan
  killed mid-intro still closes its rift; the plates have lifetimes of their own (Fx displays, dropped on load: trap
  11) and go with the leviathan (`remove`).
- **The stage change: the scales flare.** On `phaseFlare()` (the clip's `flare` 16 at the stage change's speed: scene
  tick 22 cinematic, 12 plain) starlight (a pale blue dust, a glow) bursts along its whole body, head to tail
  (`SPINE`, its parts' middles in the rest pose: the flare pose is stretched near rest), with a resonant chime; the
  clip flares its frills, fins and fan at the same moment. The start's nebula puff is smaller than in stage a (16 +
  16 instead of 40 + 40), so the boss stays clear under the card.
- **The death: it unravels into stardust over the island.** `deathFx` with `DeathBeats` (the Frost pattern): a puff
  of nebula from its head on the blow, a low moan as it goes slack, and as each part unravels (tail first) a burst of
  stardust at that part's middle (starlight, nebula, and purple grains of falling dust that drift down onto the
  ground under it), its head and body last and largest, with rising chimes. The parts' middles at their beats and the
  head at the last beat are Java's points `dust_0`..`dust_9` and `death_head` (`DEATH_DUST`, `DEATH_HEAD`), asserted
  by the anim script (`death_check`) within 1.5 pixels. Until it goes slack it keeps `DEATH_ROOM` (2 blocks) of air
  under it, rising 0.2 a tick (its slack body hangs at most 18 pixels under its feet, `check.py`), not while it rises
  out of ground it died in. It never moves sideways and pushes nothing (trap 12); over the void its loot and XP go
  through the base's `safeDropSpot` (the nearest recipient on ground, else its home's ground).
- **Rule 4.12 holds**: no scene effect touches anything.

Clipping (`python tools/art/animkit/check.py nebula_leviathan`): no pair of its groups (head against the middle and the
back of its body, the front against the middle and the back) passes the 1.0 threshold in any clip, the coils and the
tide's ring included. Lowest points: the death 18 pixels under its feet, the stagger 21, the burrow (underground on
purpose) 54.

Shared files touched in stage b (stage a's table above still holds): `client/Showcase.java` only
(`leviathanShots()` grows the tour: more named poses in its attack table, then `leviathanTour()` with
`leviathanIntroShots`, `leviathanSceneShots`, `leviathanDeathShots`, `leviathanBlendShots`, `leviathanSequence`,
`leviathanLoopShots` and two cameras (`leviathanClose`, `leviathanCard`), all called from `leviathanShots()`). No
framework class, no shared art file (`bosslib.py`, `validate.py` unchanged: the seraph's stage b already brought the
compact export and the head rule).

Every other animation file rebuilds byte-identical (every boss and minion of both families, rebuilt from its script
and compared). The `-PwriteTimings` runs again rewrote the other timings files in line endings only (put back).

### Showcase (stage b)

`-PshowcaseOnly="(hud_)?boss2_(nebula_leviathan|minion_starling).*"` (`[AnimCheck] PASS` first, 4824 frames): stage a's
steps (their attack table grown by named poses: the bite's rear `_pose_m4`/`_m8`, the breath's `_pose_m4`/`_t12`, the
coil's `_pose_m8`/`_t12`, the whip's `_pose_m6`/`_t2`, the stars' `_pose_m12`, the burrow's `_pose_m24`/`_t4`, the
starspawn's `_pose_m4`, the devour's `_pose_m20`/`_t3`, the tide's `_pose_t19` (a crush) and `_t28` (a push)), then
`leviathanTour()`: `hud_boss2_nebula_leviathan_intro` and `_de`, `_intro_t4` .. `_t110` (coiled in its rift, uncoiling
out of it, the rift closing by `_t31`, settled at `_t40`, the roar at `_t60`), `_phase2_t10/16/24/56`,
`_phase3_t12/16/30/56`, `_stage2`, `_stage2_end`, `_stagger`, `_stagger_t4/26/42`, `_death_1/2/3` (30, 80, 96) with
`_t106`/`_t112` and `_plain`, `_blend_start_t*` and `_blend_end_t*` (devour from idle_p3 and back), `_blend_stagger_t*`,
`_idles`, `_idle_p1/2/3`, `_fly_p1/2/3`, besides the arena, flier and Starling shots of stage a. 136 shots, backed up
in `run/screenshots/nebula_leviathan_stage_b/`.

What the shots changed:
- **Its whole body in view.** A leviathan with its AI on looks at the camera player and turns its body to face it, so
  every scene shot first showed its head with the body hidden behind it. The scene, stagger, death and hover shots
  now use a leviathan without AI turned 70 degrees (`LV_ANGLED`), its AI switched on with the health change or the
  hit that starts the scene (the scene then holds its yaw); the card camera (`leviathanCard`) looks from below and to
  the side, so it hovers in profile above the card. Its intro turns it to face the players as it begins, so the
  intro shots stand the camera player at a decoy spot along that yaw for the first 2 ticks (`leviathanDecoy`), then
  move it to the card camera. The swim shots take their side from its body's yaw (it faces its target as it circles,
  not the way it flies).
- The rift's purple rim plates sat in front of the dark ones (a display's translation is applied after its
  rotation): moved behind them before the first shot.
- The flare's starlight is small and close to the body (pale specks along it, visible at `_phase2_t16`); left so.
- Another lane wrote the lock as its own at 10:25 while this lane's first pass still held it (to 10:29): the shots
  taken after 10:25 (the scenes, the death, the loops) were retaken in the later passes.

### Gotchas

- **A GameTest forces only its structure's chunks**: an entity that leaves them (the leviathan circling 12 blocks round
  its target, a Starling walking off an island) freezes in a chunk that does not tick entities. The island tests force
  the chunks round the floor (`forceAround`, let go in the test and in `@AfterBatch`).
- **Test players never tick**: no physics, and their effects never run down (`Slowness` from the coil stays at its
  full duration). Read an effect's duration where it is given, never its end. Their damage immunity does count down
  (`ServerPlayer.tick`, run by the level, lowers `invulnerableTime`; only the connection's `doTick` with the physics
  never runs), so real immunity frames can be tested (`tailWhipLandsThroughImmunity`).
- **Test players are never on the ground** unless told (`onGround` comes from the client's move packets): to the rim's
  "who is in the air" check, a test player standing on the island would be a creature about to land where it is. The
  island tests set `onGround` each tick (`stand`), as a standing player's client would.
- **A boss in a test may start ticking late**: once in about ten runs `rimBreaksWithinThePlainStageChange` saw no stage
  change at all within 36 ticks of setting the health, the leviathan alive and never in a scene (no exception), most
  likely not ticking yet at that far, freshly loaded spot of the GameTest grid. The test now sets the health once the
  leviathan's own `tickCount` reaches the start tick, waits with `succeedWhen` instead of a fixed delay, and its
  message carries the boss's ticks, stage, health and scene should it happen again.
- **A hit's knockback is set inside `hurt`**, after `setLastHurtByMob`: a `LivingKnockBackEvent` listener can tell the
  hit is the leviathan's by the victim's last attacker and its timestamp (this tick), with no hook in `strike`.
- **`teleportNear` needs room for the boss**: a 5x5 hut is too small for the 2.6-wide leviathan (the blink then fails
  and the hiding rule asks again); the hiding tests use a 7x7 hut.
- **`noPhysics` is not saved**: a boss that passes through blocks must save that it is in them and get out on load
  (`SurfaceTo`).
- **A boss under its island in the void is not in a block**, so "rise while it collides" is not enough: it would fly
  into the island's underside and stay under it. It rises to the level it went under first.
- **A fill takes at most 32768 blocks**: the showcase island clears the void under it in a fill of its own.
- **A big zone in the air drew nothing** (fixed in `ZoneGround.sample`, above): the showcase's flier shots caught the
  breath's cone missing at the flier's height while the bite's small circle showed.
- **Particles reach 32 blocks**: `sendParticles` sends nothing to a player farther away, so a wide showcase camera 37
  blocks from the tide saw none of its rings; its shots come from closer.

Stage b:
- **Chain signs** (FK on the built model): `y+` on a chain element turns its front to its right and swings its tail end
  to its left (`+x`); `x-` raises its front and lowers its tail end; the neck's `x-` raises the head. A coil round a
  centre on its right is a negative yaw on the segments and a positive one on the neck.
- **Scaling a chain element scales everything behind it** (its children): the death unravels tail first, and the
  body, the last part, takes the neck, head, jaw and pectoral fins with it.
- **A scene clip that does not exist yet** falls back to "phase" (40 ticks) in `sceneClipTicks`, so before the clips
  are exported the plain stage change runs at 40/30 instead of 2: the first `-PwriteTimings` run fails
  `plainScenesFitTheirClips` (and `AnimationTests`) until the anim script has written the file.
- **`sceneSpeed` of a scene that is not running reads the config now**: a test that turns cinematic scenes off and
  back on reads a plain scene's ticks while it runs (`plainScenesFitTheirClips` keeps them as the death begins).
- **The key-frame sheets centre on a standing model**: the serpent (its tail 6 blocks behind its hitbox) needs a
  centre per view, the rest pose's middle in that view (`nebula_leviathan_anims._sheet`), and a top view for its
  coils.
- **A display's translation is applied after its rotation**: an offset along the plate's own z is along the way the
  plate faces (the leviathan's), so the rift's purple rim plates go at negative z, behind the dark ones (the first try
  put them in front, covering them).
- **A lock script must judge only its own lock format**: the stars lane's first showcase wait read another lane's
  owner.txt (`titans (titans worktree) ...`), whose words in brackets GNU `date -d` takes as a comment (so "today
  00:00"), judged it stale and removed it while that lane's client ran; it was put back within two minutes. The script
  now trusts only a `YYYY-MM-DD HH:MM:SS` time in the file and releases the lock only while owner.txt is its own.

### Effects (stage c)

Fx 2.0 (LANE-GUIDE §3.10) in place of its particle clouds, its falling starstone and its rift of block displays;
particles stay as small accents (a few motes, chips of the ground). Its colours: the nebula material's own (violet, rose
and teal gas with stars), its streaks and rays violet (`VIOLET` 0xB98CFF, aimed stars) and teal (`TEAL` 0x6FE8DA,
strays). Code: `stars/NebulaLeviathan.java`; tests `test/LeviathanFxTests.java` (7), and checks added to
`NebulaLeviathanTests` (the intro's rift, the rim's falling rock and the stage ring in `rimBreaksAwayAndIsRestored`, the
rifts' swirls and a late joiner in `arenaChangesOffFallsBack`); showcase `leviathanFxShots()`
(`-PshowcaseOnly="boss2_nebula_leviathan_fx.*"`, 35 shots, at night on its island over the void, three by day).

| Move / moment | What it draws |
|---|---|
| `void_bite` | its jaws snapping shut over the circle: a shell of nebula closing on it (drawn so its swell ends at the circle's edge), a flash of nebula over the ground |
| `nebula_breath` | a jet of nebula from its maw down the cone (a tube, thin at the maw, as wide as the cone toward its end), its head out by the first pulse (`BREATH_JET_LEAD` 8 ticks before the impact), whole through the third; a coloured cloud of star dust filling the cone's far half (a stardust volume) from the first pulse, drifting on past the last |
| `coil` | a low, spinning wall of nebula standing on the ring's edge (a short funnel nearly as wide at its foot as its top), open by the impact, closing after the last squeeze; each squeeze a flash of nebula pressed over the ring |
| `tail_whip` | the sweep, the instant it lands: a fan of 9 violet and teal rays over the whole 140-degree cone, star shards flung down it |
| `star_rain` | each star a falling star: a thin streak of starlight from 24 up and 7 to one side (the whole shower comes in one way), its head (the star: the beam's flare) falling over its last 6 ticks onto its circle's middle (`starStreak`: a beam's head comes in a sixth of its 36-tick life) and landing with the hit, put out 3 ticks after (`STAR_STREAK_HOLD`, it fades); where it lands star fragments burst over the circle (22 ticks), an aimed star's ground flashes nebula |
| `burrow_dive` | as it dives in, rock thrown up and a flash of nebula over the hole; as it breaks the surface, a tall shell of nebula bursting up through the circle (as high as the burst reaches, its swell ending at the circle's edge), rock flung up out of the circle and raining round it, a flash over the circle, a cloud of star dust where it rises |
| `starspawn` | star shards flung out to its sides where the starlings come |
| `devour` | a vortex of nebula lying on its side, its narrow end at its maw, its wide end out over the circle and beyond, from the inhale on, spinning into its maw and closing into it as it swallows; now and then a thread of its pull (a thin violet or teal beam) from each pulled player to its maw; the swallow a shell of nebula snapping shut on the circle and a flash |
| `gravity_tide` | each pull wave a whirlpool of nebula over its whole reach, spinning down into its core; each push wave a ring of nebula racing out to the reach's edge (`tideWave`: a spreading ring pool, `Fx2.SPREAD`); each crush a shell of nebula slamming shut over the core (no wider than it) |
| the rim (stage 3) | every third broken column's rock breaks away and tumbles down into the void (ROCK debris falling 40 blocks, fading as it falls) |
| rifts (no arena edits) | a small whirlpool of nebula on each rift for its whole time (`riftSpec`, 600 ticks: late joiners get them), stopped as the rifts are started again |
| stage change | in place of the framework's ground ring (`stageBurst`, overridden): a ring of nebula racing out under it as far as the shockwave pushes; on its flare (the clip's 16) star shards shed along its whole body, head to tail |
| intro | its rift is a vortex of nebula standing upright behind it, facing the way it faces (a funnel lying on its side, barely deep: a spinning disc with a dark eye), opening as the intro begins and closing into its eye after the clip's close (it was six block displays); as it uncoils, star shards shaken off its head |
| death | a puff of nebula on the blow; as each part unravels, a puff of nebula, star fragments falling from it onto the ground under it, and with its head a cloud of star dust drifting down |
| ambient | in place of vanilla's dust squares round it (`ambientParticle()` gone): every 24 ticks two small star shards fall from a point along its body (not while it is in the ground). Its other dull accents (portal and dust squares) are gone; only chips of broken ground stay |

**Hits.** None of its hits is a moving front or a beam, so its hits stay its zones; what it draws lies on them (tested):
a star's streak ends on its circle's middle exactly on the hit's tick (the column over the circle still hits), the
breath's jet stays inside its cone all along, the coil's wall stands on its ring's edge, the shells (bite, swallow,
crush) end at their circle's edge (`SHELL_SWELL` 1.12: a dome swells that far past its radius as it pops; the Seraph's
choir burst uses it too). Damage, zones and hazard/blow classes are unchanged.

**Budget**: see the fix round below (the real running effects at four players, `StarsFxMixTests`).

**Shared files**: `client/Showcase.java` (`leviathanFxShots()` and two helpers, one call from `leviathanShots()`),
`test/Fx2PaintTests.java` (its mixes replace the placeholder "Nebula" mix), `test/FailedTestCleanupTests.java` (see
"Gotchas" below).

**Known limits.**
- A streak is a straight beam: the star comes in on a slant, but nothing tumbles; its fragments come at the landing.
- The rim's rock is every third column's, four pieces each (packets: one per column); the other columns still crumble
  in block particles.
- The devour's threads are short beams, re-sent every 4 ticks: they stand where the player was for their 5 ticks.
- A whirlpool for a pull reads as "drawn in" but turns at the whirlpool's own speed, not the drag's.

**Gotchas.**
- **A test that leaves its survival player on the server** changes later tests (a boss scales its health to the players
  near it): `guardsDieWithTheColossusAndDropNothing` failed while the death tests left theirs. Every fx test removes
  its players (`done`).
- **`FailedTestCleanupTests.staleMobsDropEvenInsideATest` hard-coded its "far from every test" point** 600 blocks off;
  batches run side by side in an order that changes with the suite, so with this stage's new tests another test held
  ground there and it failed every run. It now looks farther along until no running test's ground covers the point
  (`farFromEveryTest`, a small change to a shared test).
- **A stage change starts in the boss's AI step**, a tick or two after the hit that crosses the threshold: check for
  the stage ring over a few ticks, not on one.

### Effects fix round (stage c review)

- **Falling stars**: the streaks are thin beams (0.3 wide, core 0.1) whose head, the beam's flare as it shoots out,
  falls onto the circle's middle with the hit and is put out 3 ticks after (`starStreakLandsWithItsHit`,
  `starsStreakDownAndStopWhenCut`). A tube per star (a first try) cost 6 580 vertices: sixteen falling on four players
  were over the budget; a beam costs about 1 500. The hit stays the circle's column.
- **Devour**: the vortex lifted off the ground and tilted up out of its buried maw, smaller (`Fx2.funnelAlong` from the
  maw 8 out and 2.4 up, radius 4.4); the intro's rift uses `funnelAlong` too.
- **Push ring** brighter: a ring of pale violet light (`PUSH_GLOW` 0xD2B4FF) racing out (a nebula ring read faint over
  the void).
- **Breath at eye level**: nebula sheets fade out right in front of the camera (1.5 to 5 blocks: the renderer's near
  fade), the cloud lower and thinner (at 0.72 of the reach, density 0.9): no wall of colour filling the screen.
- **The rim's rock**: at most 3 debris a batch (`RIM_ROCK_GROUPS`, 21 for the whole rim), falling 60 below (out of sight
  in the void) over 44 ticks; `rimBreaksAwayAndIsRestored` checks the rock within the clients' cap. Its shots
  (`phase3_t22`, `_t28`) frame the island high, above the stage card that hid the rim.
- Cap: a landed star's shards live 22 ticks, only aimed stars flash the ground.
- Showcase: `fallen_stars_t0`, `fallen_stars_eye` (the Fallen Stars itself).

### Effects polish pass (after the four lanes' merge)

- **The devour's vortex** opens 2.8 wide, 6.5 out and 2 up (`DEVOUR_VORTEX_*`; 4.4 filled the view of a player standing in
  the circle at eye level), on top of the nebula's own near fade (`devour_eye`). Second round (look B2): a whirlpool of the
  nebula (`devourWhirl`): two spiral bands inside it (the middle one turning the other way, the tightest fastest), all
  three `Fx2.SPIRAL` (third round: the texture winds hard into the throat and scrolls into it, the wide rims break into
  ragged spiral arms; it was a plain open cone), a glowing throat of violet light at the maw
  (`DEVOUR_THROAT`), star dust streaming in toward the maw (`DEVOUR_STREAM`). Its hit is the circle (unchanged).
- **The rim's rock** is tossed up over the rim as it breaks away (`RIM_TOSS` 3: each piece's arc tops out 1.7 to 3.5
  over the rim) and falls 90 over 66 ticks (`RIM_FALL`, `RIM_ROCK_TICKS`), so it is seen over the stage card and its
  fall past the island's foot comes as the card goes (`phase3_t22`, `_t28`). The columns still break within the scene
  (the design: before the leviathan acts again).

## Sun Herald

Done: stage a (mechanics, minion, texts, tests), its two review fix rounds, and stage b (the animation set, the scene
effects, the full showcase tour). Code: `stars/SunHerald.java`, `stars/SunFireBlock.java`, `stars/SunFireDamage.java`
(the burn's damage type), `stars/EmberAcolyte.java`, `test/SunHeraldTests.java`, `datagen/SunFireDamageTagGen.java`; art
`tools/art/bosses/sun_herald_anims.py` (its 2.0 clips), `tools/art/bosses/ember_acolyte.py` (the minion, on the herald's
shaders), `tools/art/wave2/gen_sun_fire.py` (the sun fire block's textures, models and blockstate); timings
`tools/art/timings/sun_herald.json`. 67 GameTests of its own (`SunHeraldTests`); the full suite, 476 tests after the base's merge (981d6a6), passes twice
in a row; both validators clean.

### Moveset, numbers and timings

Damage restores the herald's effective 1.x totals (coordinator, fix round). It sets nothing alight any more: in 1.x
most hits also lit their victim for 4 to 8 s (vanilla fire, 1 a second), whose own ticks then ate into the next designed
hit (a hit within the 10 ticks after a fire tick lands only for the difference) and which a potion of Fire Resistance
erased. Each formerly igniting hit now carries half of its old burn (sunburst 20 + 3, corona 12 + 2.5, supernova
34 + 4, the flare's pulse 5 + 2); the eclipse is a flat 15 a strike; the new moves keep their stage-a numbers. Single
hits 7 to 38. The phase-3 balance pass tunes all of it. Every designed hit lands: hits of one run on one victim come
at least `HIT_GAP` (12) ticks apart; the moves that hit each victim once (sunburst, each sweep, the volley, the
supernova, the landing) take their victims as the hit lands and try a swallowed hit again on the next few ticks for
those only (`strikeOnce`: nobody who steps in after the hit is hit); the ring tries again while its band still crosses
its victim.

| Attack | Stages | Windup / active / recovery | Damage | Range, cooldown, weight | What happens |
|---|---|---|---|---|---|
| `solar_flare` | 1-3 | 14 / 26 / 16 | 7 per pulse | 3-24, 70, 13 | a beam of sunlight along the ground toward its target (a line, half width 0.9, as far as no block stands in its way, at most 24); it follows its target at most 1.5 degrees a tick (a sweep: a moving zone each tick); burns whoever stands in it, each victim at most once every 12 ticks (3 pulses) |
| `sunburst` | 1-3 | 18 / 4 / 14 | 23, once, thrown 0.9 | 0-7, 70, 13 | a circle (r 7) round it; the blast throws its victims back (made safe) |
| `corona_ring` | 1-3 | 16 / 41 / 14 | 14.5, once | 0-24, 120, 10 | its reach (r 24) fills; at the impact a ring races out 0.6 a tick (a moving ring zone, band 0.9, each tick); it hits on the ground only (no higher than 1 block over it: jump it) |
| `dawn_blade` | 1-3 | 14 / 29 / 16 | 11, 11, 15 | 0-5, 80, 12 | three sweeps of its staff 13 ticks apart, each a wedge (70 degrees each side, 5.5 long) aimed where its target is as the sweep before lands, its zone filling meanwhile |
| `skyward_spears` | 1-3, anti-air | 12 / 7 / 14 | 10 + grounded | 0-40, 120, 10 | three sunspears fly up at a gliding, flying or perched target (6 ticks); in reach and sight they hit it and `BossAi.groundTarget` pulls it down; `when` = the flying rule's wait |
| `eclipse` | 2-3 | 16 / 46 / 16 | 15 per strike | 0-32, 200, 9 | Darkness (4 s, from the impact: the first strike) for every player within 40; four rounds 15 ticks apart: a circle (r 1.5) under each player it aims at (on the ground under its feet) fills 15 ticks, then a pillar of sunlight strikes it (the 1.x raw `Scheduler.later`, now `later`) |
| `sunspear_volley` | 2-3 | 18 / 15 / 16 | 14, once per volley | 0-18, 110, 10 | five lines (half width 0.6, 18 long, as far as nothing stands in their way) fanned 12 degrees apart round its target; a spear lands down each, one every 3 ticks from the impact (left to right) |
| `solar_wind` | 2-3, gap breaker | 16 / 4 / 18 | none | 0-5, 160, 12 | a circle (r 9) round it; everyone in it is thrown straight away, about 8 blocks over ground (1.6 flat, 0.5 up from the ground), shortened where it would land off the island |
| `supernova` | 3, ultimate | 60 / 4 / 20 | 38 (ultimate) | 0-40, 320, 8 | its reach (r 40) fills while it charges; at the impact everyone within 40 of its core and inside the circle seen from above, at any height, whose eyes its core sees (no block between) burns |
| `heliacal_rise` | 3, gap closer | 20 / 119 / 20 | 9 per glob; landing 16, thrown 0.6 | 0-30, 300, 8 | crouches (6), rises 8 blocks (or as far as the room over it allows) by the impact, hovers; five waves of globs 22 ticks apart (5 s of rain; one aimed at each player, two strays), each glob's circle (r 1.6) filling 14 ticks; each leaves a small patch of sun fire (r 1, 8 s); as the last lands, a circle (r 3.5) 2 blocks short of its target fills 14 ticks while it comes down there, or straight down where it hovers if a block stands in the way of its glide; `when(isEnemy && within HOME_LEASH - 4 of home)` |

Effective totals per move, on one player (1.x with vanilla's immunity frames; "+ n s fire" is vanilla fire at 1 a
second, which Fire Resistance erased):

| Move | 1.x (nominal / what landed) | Now (designed = what lands) |
|---|---|---|
| `solar_flare`, staying in the beam | 35 (7 x 5, 4 ticks apart) + 4 s fire / 5 every 12 ticks (15 over its 26 ticks) + fire | 21 (3 x 7, 12 ticks apart) |
| `sunburst` | 20 + 6 s fire | 23 |
| `corona_ring` | 12 + 5 s fire | 14.5 (0 jumping it) |
| `dawn_blade` | - | 37 (11 + 11 + 15) |
| `skyward_spears` | - | 10 |
| `eclipse`, standing still | 60 (4 x 15) + fire | 60 (4 x 15); 0 moving |
| `sunspear_volley` | - | 14 |
| `solar_wind` | - | 0 (a throw) |
| `supernova`, in the open | 34 + 8 s fire | 38 (ultimate), on the ground or up a pillar; 0 behind cover |
| `heliacal_rise`, standing still | - | 61 (5 x 9 rain, 16 landing), plus its sun fire while standing in it |
| sun fire, standing in it | - | 2 a second (its own damage type: no knockback, past shields, Fire Resistance does not help) |
| Ember Acolyte's touch | - (new minion) | 7 (5, and half of the 2 s burn it no longer leaves) |

A sun-fire pulse (2) just before a designed hit makes that hit land for 2 less (the difference); a pulse within the 10
ticks after a hit is swallowed. Both are the damage over time's own price; the designed hits still land.

Combo `high_noon`: `dawn_blade` -> `sunburst` -> `sunspear_volley`, stage 2 and 3, weight 9, cooldown 400, range 0-5. No
link skips its windup (no `_chain` clips).

Arena: sun fire (`SunFireBlock`), timed arena edits tagged `sun_fire`. As stage 2 begins, 4 patches (r 1.5: a 3x3 of
cells) kindle 5 to 11 blocks round home, 4 apart, 3 from every enemy and clear of the herald, on tick 16 of the stage
change (`PATCH_DELAY`: once the shockwave's throw is down), sparing any cell a creature stands in; stage 3 kindles 6.
From then on, every 600 ticks (`PATCH_EVERY`, the game time saved as `NextKindle`, fired from `passiveTick`) a new set
kindles while it fights (it has a target, or a player stands in its arena: an idle herald's kindling waits), its steady
zones showing 20 ticks first; each patch burns 500 ticks. The rain's patches burn 160. The `sun_fire` hint comes once a
stage. Stage patches keep off cells burning already, and any patch skips such cells (they keep their own time). Whoever
stands in a sun-fire cell of the herald's (the cell its feet are in), or in a fallback patch's zone wherever it lies,
takes 2 every 20 ticks, from the herald's `passiveTick` (no burn in a scene; with its owner gone, sun fire is only light
until the record takes it back). The burn is its own damage type, `celestialascent:sun_fire` (`SunFireDamage`, the
herald's: tagged `minecraft:no_knockback` and `minecraft:bypasses_shield`, not `minecraft:is_fire`): it pushes nobody,
no shield blocks it and Fire Resistance does not erase it.

### The sun fire block

The mod's own fire for rule 4.3 (a boss never places fire or lava): `SunFireBlock`, registered with `Content.blockOnly`
(no item), `noLootTable`. Its design follows trap 9's spirit, "it never escapes the record":
- **It never spreads or burns**: no fire tick, not a `BaseFireBlock` (which `ArenaEdits.set` refuses outright) and not in
  `#minecraft:fire` (so no vanilla code treats it as fire: no burning entities, no burnt items, nothing flammable round it
  catches); it sets nothing alight (the herald's burn is its only harm).
- **It never outlives the record**: a scheduled tick every 100 ticks from `onPlace` (and random ticks as a backstop) asks
  `ArenaEditData.isBossPlaced(pos, state)` and turns it to air where it is no recorded edit (a `/setblock`, a clone or a
  structure copy, a lost record). Tested (`sunFireOutsideTheRecordGoesOut`).
- **Light 11**: ice and snow layers melt in block light above 11 (less a block lost entering them), so the cells beside it
  get 10 and never melt into water outside the record. Tested with ice beside it and 400 random ticks.
- **No collision, no outline, replaceable**: nothing stands on it or targets it; a player may smother it with a block
  (which then wins over the edit, as every player's block does: it stays at the expiry); a blast puts it out (it drops
  nothing; the expiry then finds air and changes nothing); flowing water washes it out (also nothing). Water or lava a
  player pours into a cell is taken away at the expiry (framework behaviour: the record restores the original wherever
  the boss's block or anything replaceable stands, and fluids are replaceable), and the flow dries up after it. Tested
  (`sunFireBreachedThenExpires`). Pistons never touch it: `ArenaEditData.onPiston` cancels any piston that would push or
  destroy a recorded cell (its `PushReaction.DESTROY` never comes into play). It needs sturdy ground and goes out
  without it (`updateShape`).
- **Mobs keep out of it** (`PathType.DAMAGE_FIRE`, `DANGER_FIRE` beside it).
- **Its art**: two 32-frame strips (white-gold hearts, pale gold tongues over amber roots, tiling left to right, looping
  in time), on vanilla's fire templates in soul fire's multipart (a floor and four sides), cutout; `gen_sun_fire.py`
  writes the textures, the models and the blockstate (datagen writes nothing for it). Not hooked into `build_wave2.py`
  (a shared builder): run it on its own.

### Decisions where the spec was open

- **No variant**: the spec's entry names none; its ten moves are at the spec's upper limit of 8-10.
- **The anti-air move is a move of its own**, `skyward_spears` ("sunspears aimed upward"), in every stage: the spec's
  `sunspear_volley` is stage 2's, and a ground boss needs its anti-air from stage 1 (rule 4.9). It is the Frost Titan's
  volley pattern: no zone, homing on the target, hits only it (a player on the ground under the flier is never hit:
  `flierMeetsTheSkywardSpears`).
- **No gap closer before stage 3**: the spec makes the rise the gap closer and puts it in stage 3; before that the ranged
  rule raises the ward (tested in stage 2).
- **Gap breaker `solar_wind`**: it starts only with its target within 5 blocks; it throws, it does not hurt ("pushes
  every player away 8 blocks"). 8 blocks from the ground take 1.6 flat (the first tick keeps only the ground's 0.546 of
  it, the air 0.91 after), checked on `SafePush`'s flight model (`solarWindRuns`: 6.5 to 9.5 blocks).
- **"Rains fire for 5 s"**: five waves 22 ticks apart (`RAIN_WAVES` 5, fix round: the globs land from 14 to 102 ticks
  after the impact; the rise and the rain from tick 6 to the landing at tick 136: about 6.5 s in the air); the landing
  comes 14 ticks after the last glob lands, so it never meets a glob's immunity frames. It lands beside its target (2
  blocks short, toward where it hovered), else straight under it, else on home's ground; only within the home leash (a
  target out of it gets no rise at all: its `when`). If a block stands in the way of its glide there (a pillar, a wall,
  a roof, or no room for its body at the spot: `glideClear`, its bounding box every half block along the straight
  line), it comes straight down where it hovers instead, its circle there: it never ends on top of or against what was
  in the way, away from its circle.
- **The rise's gravity**: off from its start to its landing, back on every end path (`onEnd`: a stagger, its death, cut
  short in the air, it falls; bosses take no fall damage). Vanilla saves `NoGravity`, so a herald unloaded mid-rise would
  have hovered for ever: `readAdditionalSaveData` clears it (tested).
- **The supernova's cover**: the 1.x rule kept (a block between its core and the player's eyes). Its circle (r 40) is
  the warning on the ground; its hit is everyone within 40 of its core (`enemiesIn(core, NOVA_REACH)`), inside the
  circle seen from above, at any height, whose eyes the core sees (fix round: through the zone's hit test it missed
  anyone more than 2.5 above or 3 below its floor, so a player on one of the sanctum's pillars, on a tower of blocks or
  flying took nothing in the open). Height never saves; cover does (`supernovaReachesAPillarTop`).
- **Hiding**: it steps out of the light next to the hidden target (the default teleport) and swings `dawn_blade` if it
  can. **It never breaks cover** (trap 7): its supernova asks players to find cover, so breaking it with the hiding answer
  would take that counterplay away. Its only arena edits are sun fire into air.
- **Sun fire per stage, again and again**: "sun-fire patches" as a rotating set (kindled at each stage change, then every
  30 s while it fights, burning 25 s), not a permanent field: a fight on a 13-block island would otherwise shrink for good.
- **Without arena edits** a patch none of whose cells could burn is a steady zone of its size that burns the same, from
  the same `passiveTick` pulse (so never in a scene); not saved, as a hazard (the next kindling comes on time after a
  reload). A rain patch the same.
- **Rule 4.12**: its effects and its sun fire never hit its own minions (the default, `enemiesIn`); the Ember Acolyte is
  fire immune anyway.
- **The Ember Acolyte** walks (glides: no steps, no fall damage), 26 health, a searing touch of 7 (fix round: 5 and half
  of the 2 s burn it used to leave). It sets nothing alight: nothing on the herald's side lights an entity.
- **The 1.x stage-change chat lines** (`message.celestialascent.herald_eclipse` / `_supernova`) are no longer sent: the
  stage card names the stage, and `hint.supernova` warns as the supernova begins. Their keys are gone from `LangGen` and
  `LangGenDe` (fix round, coordinator's decision).
- **Never off the island** (trap 12): its throws (sunburst, solar wind, landing) go through `SafePush.of`; its hits' own
  knockback through `EdgeGuard` (a copy of the leviathan's, for the herald and its acolytes: `SafePush.knockback` at the
  edge, vanilla's inland). Tested on a floating island.
- **Zones on the ground**: it is a ground boss; fliers are its anti-air's business (trap 3), and its ground zones never
  reach up (trap 8 holds by construction). The one hit that reaches up is the supernova's (above): it is no zone's hit
  but the 1.x "everyone in the open" rule.
- **Rule 4.8, no ground**: zones round it or along its lines lie on the ground looked for from its own height (`base`),
  and at its own height where there is none (a line reaching past the island's edge stays at the level it fights on); an
  eclipse strike or an aimed glob over the void is left out (`groundUnder`: nothing there to strike).
- **Zones under a player lie under its feet** (fix round): the eclipse's circles, the aimed globs, the strays (from home's
  level) and the landing look for the ground from the feet down (`groundUnder(x, z, feetY, depth)`; `ZoneGround.groundY`
  starts 2 blocks over the height it is given): the first block one can stand on, if it has room over it (no colliding
  block right above), else none (a column inside a wall or a pillar: no glob, no strike, no fire there). Since the second
  fix round the ground and the room over it are judged at the point (x, z), not by whole blocks (below, "Second fix
  round"). Before the first fix round, a player in a 2-high hut got its circle on the roof, unseen from inside, and was still hit (a zone hits 3 blocks below itself);
  rain fire burned on the roof. Without the room rule a stray glob in a hut's wall column lay at the wall's foot-level
  top, and its fire's step search reached the roof (a flake of `riseRainsUnderARoof`, 1 run in 5; `groundUnderTheFeetHasRoom`). Sun-fire cells likewise are looked for from the patch's own level outward (`fireCell`: level, a step up, a step
  down; air over a full sturdy top), never from above, so fire burns on a hut's floor where its glob landed and never on
  a pillar or a wall (`eclipseCircleLiesUnderARoof`, `riseRainsUnderARoof`; since the second fix round the steps no
  longer go two up or two down, which lit the top of a pillar or a wall exactly 2 high: `patchSparesAPillarTop`).
- **Who a hit reaches** (fix round): a move that hits each victim once takes its victims as the hit lands and tries a
  swallowed hit again on the next few ticks for those only (`strikeOnce`); before, a player behind cover at the
  supernova's burst who stepped out 1 to 3 ticks later took the whole ultimate. The review named the supernova, the
  sunburst and the landing; the same was true of each dawn_blade sweep and each spear's line, so they use it too.
- **The eclipse's Darkness** comes at the impact (the first strike) for 80 ticks (it came in `onStart` for 160, twice the
  eclipse, and its fog reached into the next attack, maybe the supernova's "find cover" charge: trap 7). Vanilla fades
  Darkness out over its last 22 ticks, so it ends about 18 ticks after the eclipse, faded.

### Framework additions and shared files touched

No framework class changed in behaviour (`boss/*`, `core/Fx`); one shared base file got a one-line addition (fix
round). Shared files, all additive:

| File | Change | Why |
|---|---|---|
| `stars/Stars.java` | `SUN_FIRE` (`Content.blockOnly`), `EMBER_ACOLYTE` entity type and its attributes appended | the block and the minion's registration |
| `client/ContentClient.java` | the acolyte's `MinionRenderer` line | its renderer |
| `datagen/EntityLootGen.java` | one empty loot table line | every monster type needs one |
| `datagen/LangGen.java`, `LangGenDe.java` | `sunHerald()`: the acolyte's and the block's names, nine hints, the sun fire's death message (`death.attack.celestialascent.sun_fire`); fix round, by the coordinator's decision: the two dead 1.x keys `message.celestialascent.herald_eclipse` / `herald_supernova` removed from the common part | texts (then `runData`) |
| `datagen/DataGen.java` | fix round: `.add(Registries.DAMAGE_TYPE, SunFireDamage::bootstrap)` on the existing `RegistrySetBuilder` (beside the enchantments), and one `SunFireDamageTagGen` provider line | the sun fire's damage type and its tags, the way the mod's enchantments and their tags are generated |
| `boss/SafePush.java` | fix round: `burns()` also counts `SunFireBlock` (one line, and its javadoc) | the wind, the sunburst and the landing must not throw players into sun fire |
| `tools/art/bosses/validate.py` | `ember_acolyte` in `MINIONS` | its minion contract |
| `client/Showcase.java` | `heraldShots()` and its helpers (`heraldForce`, `heraldAttackShot` and, fix round, its overload with a shot variant and an extra setup, `heraldFireShots`, `heraldIsland`, `heraldArenaShots`, `showHerald`, `showAcolyte`, `acolyteStage`, `heraldMinionShots`), one call after `leviathanShots()` | the showcase |
| `test/SunHeraldTests.java` | new | the herald's tests (owned) |

New and owned: `tools/art/wave2/gen_sun_fire.py` (the `sun_fire` block's art), `stars/SunFireDamage.java` (the damage
type's key, its bootstrap and the source), `datagen/SunFireDamageTagGen.java` (its two tags); generated:
`data/celestialascent/damage_type/sun_fire.json`, `data/minecraft/tags/damage_type/no_knockback.json` and
`bypasses_shield.json` (no `replace`, so they add to vanilla's tags). The `-PwriteTimings` runs rewrote
every timings file, but only `sun_herald.json` changed in content (the others only in line endings, put back).

### Borrowed clips (stage a)

All replaced in stage b by the clips of their own. In stage a `fullAnimationSet()` stayed false and the herald's 1.x
clips stayed; borrowed for the new attacks:

| Attack (ticks) | Plays (clip ticks) |
|---|---|
| `dawn_blade` (59) | `attack.sunburst` (32) |
| `skyward_spears` (33) | `attack.solar_flare` (40) |
| `sunspear_volley` (49) | `attack.solar_flare` (40) |
| `solar_wind` (38) | `attack.corona_ring` (60) |
| `heliacal_rise` (159) | `attack.eclipse` (60) |

The old attacks keep their own 1.x clips, now of other lengths than the retimed attacks: `solar_flare` 40 of 56,
`sunburst` 32 of 36, `corona_ring` 60 of 71, `eclipse` 60 of 78, `supernova` 80 of 84. For stage b: the legs hang
under `body` (guide 10), so the leg IK is a `BodyLegs` of its own and `flinchBones()` stays on the torso; `animTransition()`
is 0 (the spinning halo), so, as for the seraph, every loop and attack starts and ends on one base pose. The rise's clip
must crouch (to 6), rise with the body (the server moves it 8 blocks up by tick 20), hover through the rain (the staff
raised, flinging fire on each of the five waves: beat `waves`) and come down on `descend`/`land` (122 and 136); the sweeps on `sweeps`; the spears'
throws on `throws`.

### Showcase (stage a)

`-PshowcaseOnly="boss2_(sun_herald|minion_ember_acolyte).*"` (`Showcase.heraldShots`; with `|anim_check.*` the
`[AnimCheck] PASS`, 6770 frames): every attack's zones 2 ticks before its impact (`boss2_sun_herald_<attack>`), its
`_impact` from a fighter's eye, and wide frames after it (`_t<k>`): the beam's moving line (`_t4`, `_t20`), the ring racing
out (`_t8`, `_t22`), the second and third sweeps' wedges (`_t1`, `_t11`, `_pose_t13`, `_t26`), the eclipse's first pillar
and its next circle (`_t8`, `_t15`), the spears landing left to right (`_t4`: two lines gone; `_t12`), the solar wind
throwing a pig (`_t2`, `_t6`), the supernova charging (`_m30`) and bursting (`_t1`), the rise (`_m6` rising, `_impact`
hovering, `_t8` the first globs' circles, `_t30` sun fire left by the rain, `_t82` the landing's circle, `_t96` landed
among its fire; since the fix round's fifth wave `_t104` and `_t118`); the anti-air at a floating stand 8 blocks up (`skyward_spears`, `_t3` the spears in flight); sun fire up
close by day and by night (`_sun_fire`, `_sun_fire_night`: its light on the floor); the arena on a floating island like
its sanctum (six gold pillars, its cover): `_arena_before`, `_arena_phase2` (4 patches), `_arena_phase3` (6 more),
`_arena_during` (its rain, the herald 8 blocks up), `_arena_after` (as before, its loot on the dais), `_stage2` and
`_stage2_end` (the stage change at eye height: the herald above the card, the patches kindling beside it, an acolyte
arriving), `_arena_fallback` and `_close` (mob griefing off: four steady zones); the Ember Acolyte
(`boss2_minion_ember_acolyte`, `_group` before the herald, `_spawn_t6`/`_t12`, `_swing` (the tell), `_swing_impact` (the
thrust), `_death_t7`/`_t12`, `_night`). 110 shots, backed up in `run/screenshots/sun_herald_stage_a/`.

The fix round retook the affected shots (`-PshowcaseOnly="boss2_sun_herald_(eclipse|heliacal_rise|supernova|arena|stage2|fallback).*|anim_check.*"`,
`[AnimCheck] PASS`, 6781 frames; 45 shots with the setups, backed up in `run/screenshots/sun_herald_fix_round/`): the
rise's landing circle beside the stand among the five waves' fire (`_t104`) and the landing (`_t118`); two new shots,
`boss2_sun_herald_eclipse_hut` (the eclipse's circle under a stand in a 2-high glass hut lies on its floor, round the
stand, not on the roof) and `boss2_sun_herald_heliacal_rise_wall_t104`/`_t118` (a 3-high wall, seen end-on, between the
herald and the stand: its landing circle and then the herald itself straight under where it rose, on its own side of the
wall); the eclipse, the supernova and the arena (stage 2 and 3 kindling, the rain, after as before, the fallback's
steady zones) as in stage a. The room rule for the ground under a point (`groundUnder`) came after this run: it only
drops globs and strikes whose column is inside a wall or a pillar, which no shot shows.

What the shots changed:
- **Sun fire read as plain orange fire**: its palette moved toward gold and white (amber roots, white-gold hearts), so it
  reads as the herald's sunlight, not a wood fire.
- **The throw was invisible on an armour stand** (and a mob without AI has no physics at all): the solar wind's shots aim
  at a pig.
- **Closer cameras** for the island and the anti-air (the first pass showed the island as a small disc); the acolyte's
  thrust is caught two ticks later (`_swing_impact`).

### Fix round (stage a)

The quality review's fixes and the coordinator's decisions, each with its test (TDD: every new or changed test failed on
the stage-a code first, except the reload test, which only adds cover):

| Fix | What changed | Test |
|---|---|---|
| Effective 1.x totals | flare 7 a pulse, sunburst 23, corona 14.5, eclipse 15 a strike, supernova 38; the rain 5 s (`RAIN_WAVES` 5); the acolyte 7 and no burn | the attack tests, `emberAcolyteSears` |
| The supernova reaches up | its hit is `enemiesIn(core, 40)` inside the circle seen from above, then `exposed`; the circle stays the warning | `supernovaReachesAPillarTop` |
| The burn is no blow | `celestialascent:sun_fire` (no knockback, past shields, not fire), the herald's, scaled by `bosses.damageMultiplier`, never on an ally | `sunFireBurnsWhoStandsInIt` (no velocity, a raised shield, Fire Resistance) |
| Retries only for who was hit | `strikeOnce` (supernova, sunburst, landing, and the sweeps and spears) | `supernovaSparesALateArrival`, `sunburstSparesALateArrival` |
| Darkness | 80 ticks from the impact | `eclipseRuns` |
| Overlapping patches | burning cells skipped; stage patches keep off them | `patchSkipsCellsAlreadyBurning` |
| Zones on hut roofs | ground from the feet, with room over it; fire cells from the patch's level | `eclipseCircleLiesUnderARoof`, `riseRainsUnderARoof`, `groundUnderTheFeetHasRoom` |
| Idle kindling | only with a target or a player in its arena; the hint once a stage | `idleHeraldKindlesNothing` |
| Fallback patches beyond the arena | they burn wherever they lie | `fallbackPatchBurnsBeyondTheArena` |
| The landing's glide | straight down when a block is in its way | `riseLandsStraightDownWhenAWallIsInTheWay`, `riseRainsUnderARoof` |
| `SafePush` and sun fire | sun fire is no safe ground | `sunFireBreachedThenExpires` |
| A reload | `NextKindle` saved and fired from `passiveTick`; none saved once dead | `nextKindleSurvivesAReload` |
| What players do to sun fire | a block, water, a blast, each followed by the expiry | `sunFireBreachedThenExpires` |

### Second fix round (stage a re-review)

One important item and the notes' nits, before stage b (TDD: each test failed on the code before it):

| Fix | What changed | Test |
|---|---|---|
| A door, a ladder or an open trapdoor at the feet | `groundUnder` judged ground and headroom by whole blocks: a door (open or closed) or a ladder collides along one side of its block, the full block high, so for a player standing in one the scan took that block as ground, saw the upper half (or the next ladder block) as no headroom and gave none: no eclipse strike, no aimed glob for that player; in an open trapdoor's block the circle lay at head height. Now only the collision boxes that hold the point (x, z) count, for the ground block and for the block above, and the height is the standing height at that point (`standingHeightAt`, `ZoneGround.standingHeight`'s rule per point: a stair's lower half gives its own height). A side slab or a door's edge beside the point never blocks; a wall or a pillar at the point still does. Kept: a floor under a ceiling 2 up, slabs (bottom half up, top a block up), a carpet, snow (one layer lies on the floor, more show their drawn top), a fence or a wall at the feet (the ground under it), a hut's floor, none in a 2-high wall column | `groundUnderThePointInThinBlocks` (also a player climbing the ladder: the floor; a point inside a door's side: none), `eclipseStrikesInDoorsAndOnLadders`, `riseRainsIntoDoorsAndOntoLadders`; `groundUnderTheFeetHasRoom` unchanged and green |
| An aimed glob into a wall | where a glob's lead and jitter (at most 0.6 a side) fall into a wall, a pillar or a door's side beside its player, the glob comes under the player's feet instead of being dropped (with the point rule a door's 3-pixel side is such a wall; before, a player against a wall lost the glob the same way) | `riseRainsIntoDoorsAndOntoLadders` (flaky without it: about 1 glob in 10 per stand) |
| Sun fire on a 2-high pillar | `fireCell`'s steps went two up and two down (`CELL_STEPS`), so a patch lit the top of a pillar or a wall exactly 2 high (and the bottom of a pit 2 deep); now level, a step up, a step down, as the notes said ("never on a pillar or a wall"); `PATCH_LEVEL` (its bound) was then dead and is gone | `patchSparesAPillarTop` (and a 1-high step in the patch still burns) |
| Notes | the shared-convention paragraph (the herald scans from the feet, at the point; it no longer passes `feetY - 2`), the rain overlap bound (88 ticks: 4 waves of 22, not 66) | - |

### Animations (stage b)

`fullAnimationSet()` is true; `AnimationTests` checks the set strictly, validate.py checks it against the timings (the
leads, the lengths, the stage poses: 0 errors, 0 warnings). Every clip is in `sun_herald_anims.py`, on `animkit`
(`animkit.attacks` for the attack clips: `ATTACKS.clip`/`ATTACKS.beat`, no copy of the contract); `sun_herald.py` keeps
the model and shaders byte-identical and takes `clips()` from it, plus the 1.x "phase" (the grounding pulse's fallback;
the herald has its own anti-air). The 1.x clips stay in `sun_herald.py` as reference, unexported, and the anims module
reuses its helpers (the staff solver `staff_world`/`staff_ground`, `flare_rot`, the robe table, `foot_lift_for`).

| Clip | Ticks | What it is |
|---|---|---|
| `idle`, `idle_p2`, `idle_p3` | 80, 60, 40 (loops) | the stand: serene, a slow breath, the staff still, the halo turning slowly; alert, the staff's head swaying, the free hand opening, a slow look round (the neck), the halo pulsing; fierce, trembling with heat, the free hand held out and clawing, the robe lifting, the halo racing |
| `walk`, `walk_p2`, `walk_p3` | 32, 28, 24 (loops) | one cycle (two steps) a loop from the passing position (the base pose: the right foot under its hip, the left at the lowest point of its swing, the body at its highest), the body lowest in double support, the pelvis and torso counter-turning, the free arm swinging, the staff a walking staff; longer strides and a harder arm swing per stage, a shiver in stage 3 |
| `intro` | 120 | kneels before its staff in an eclipse (its moon over its sun, head bowed, 0-11); dawn on `dawn` 12 (the moon slides up off the sun, the halo flares), it lifts its head and rises (16-28), lifts its staff and strikes it on the ground on `plant` 30, standing on the base pose by 40 (the veterans' cut); raises its staff to the sky, the free hand open, the halo blazing (`proclaim` 70), holds it, lowers it by 112 |
| `phase2` | 70 | jolted (0-3), gathers itself, arms drawn in across its chest, the halo drawn small (3-14), bursts open on `burst` 16: the staff thrust up, the free arm flung up and out, chest and face to the sky, the halo flaring; holds it, trembling (16-44), settles by 60 |
| `phase3` | 70 | struck forward (0-4), rears up, arms and staff spread wide, face to the sky (4-11), slams its staff down in both hands on `burst` 16, crouched over it, the halo flashing; holds it trembling, settles by 60 |
| `stagger` | 50 | knocked back, the staff wobbling out, the halo knocked askew (0-4), sags onto its staff, knees giving, its free hand at its chest, head hanging, the halo tilted and flickering (4-12), sways there (12-38), straightens (38-50) |
| `death` (held) | 140 | reels from the blow (`blow` 2), staggers, hand at its chest, the halo flickering (6-30), sinks onto its knees leaning on its staff (`kneel` 44), head bowed; its moon rises out of the halo and slides over its sun (`eclipse` 66), it lifts its face to the sky one last time (78) and bows again; burns out part by part (`burnout` 92, 98, 102, 106, 110: the halo, the arms with the staff, the head, the robe and mantle, the body), each gone within 6 ticks; gone by about 118 |
| `attack.solar_flare` | 56 | the staff drawn back over its shoulder, coiled, leaning back (0-12), thrust forward on 14 so its sun points down the beam along the ground, the free hand braced under the shaft, crouched; held trembling to `beam_end` 39, drawn back by 56 |
| `attack.sunburst` | 36 | gathers itself, crouched, arms across its chest, the halo small (0-14), trembles, bursts open on 18, arms and staff flung wide, the halo flaring |
| `attack.corona_ring` | 71 | both hands raise the staff overhead, twirling it twice (2-12), drive it into the ground on 16, crouched over it as the ring runs out (to `ring_end` 56), rising slowly |
| `attack.dawn_blade` | 59 | the staff swung up over its right shoulder (0-10); a forehand sweep across to its left (`sweeps` 14), wound up to its left, a backhand sweep to its right (27), raised overhead in both hands, a two-handed slash straight down before it (40), crouched into it; the staff's sun leads each sweep |
| `attack.skyward_spears` | 33 | crouches, its free hand drawn back low (0-9), flings the sunspears up on 12, the arm thrown up and forward, held as they fly (`arrive` 18); the staff stays planted |
| `attack.eclipse` | 78 | both arms rise wide as its moon rises out of the halo, comes forward and falls over its sun (0-15); on 16 it sweeps its arms down and drives its staff down (the darkness and the first pillar), drives it down again on each strike (`strikes` 31, 46, 61); the moon leaves the sun (62-75) |
| `attack.sunspear_volley` | 49 | the staff swung up and back to its left (0-12), then one sweep from its left to its right along the fan of lines, a flick of the staff at each throw (`throws` 14 .. 26; the spears land on `hits` 18 .. 30, left to right) |
| `attack.solar_wind` | 38 | the staff across its chest in both hands, crouched, leaning back, the robe drawn in (0-14), thrust forward like a bar on 16, lunging into it, the robe and mantle blown back, the halo flaring |
| `attack.supernova` | 84 | rises off the ground 5 pixels (its feet hanging, toes down) and spreads its arms and staff wide as it charges, trembling harder and harder, the halo swelling and spinning ever faster (12-58); slams down on 60, crouched, arms swept forward, the halo flashing to 1.85 |
| `attack.heliacal_rise` | 159 | crouches (0-6, `rise` 6), springs up, the staff raised high, its feet leaving the ground and hanging (Java lifts it 6-20); hovering, flings fire down at each wave (`waves` 20 .. 108: the staff swung down at the ground, the free arm flung out) and raises the staff again between them; holds it ready as it comes down, its feet reaching for the ground (`descend` 122), lands crouched on `land` 136, the staff struck down |

Decisions:
- **One base pose for every stage** (as the seraph): its "main" controller has no blend (`animTransition()` 0, the spinning
  halo), so a stage-1 attack that plays in stage 3 hands over to `idle_p3` at its first frame at once; a stage posture
  of its own would pop there. All three stages share the rest pose (`POSE`), every loop's terms are 0 at its first
  frame, and the stages differ in how they move and in the parts the renderer grows in. The spec's "each phase also
  changes the posture" is therefore met by motion, not a held posture (the seraph's decision too).
- **The walks start on the base pose too**: the passing position of a walk is the only frame of a gait with both feet
  under the hips. The swing foot's lift has two bumps (after the toe leaves, before the heel lands) and is 0 as it
  passes the standing foot, which is where a real gait's toe clearance is lowest; the body is highest there (both legs
  straight) and lowest in double support, so the walk's first frame is exactly the rest pose.
- **`BodyLegs`**: animkit's `Legs` solves legs that hang from the root and takes the body over; the herald's hang from
  "body". `BodyLegs` reads the body's own position and rotation from the clip, solves with `Legs.solve` and keys each
  thigh relative to the body (the shins and feet do not depend on the parent). `finish` applies it to every clip, so a
  clip only says where the feet go when they move (`kneel_feet`, `dangle_feet`, the walk's `walk_foot`). Feet in
  `check.py`: planted clips slide at most 0.1 pixels; the walks slide by their stride, the kneels and hangs on purpose.
- **`staff_dir`**: the staff aimed by its world direction (blended and normalised, so a sweep arcs from one direction to
  the next) for the sweeps (dawn_blade, sunspear_volley, solar_wind); the other clips keep the 1.x solver's world tilt
  (`staff_world`). The staff slides up through the hand wherever its foot would dip below the ground (`staff_ground`).
- **The robe guard**: while the body is lower than at rest, `finish` shortens the robe panels and flares them, so the hem
  never goes under the ground; the kneeling clips (intro, death) pool the robe on the ground instead.
- **The intro: an eclipse, then dawn.** Its moon parked over its sun as it kneels (the 1.x eclipse bone), dawn on
  `introDawn()` (the clip's `dawn` 12, shown its lag later: scene tick 13): a puff of flame from its halo and a chime;
  its staff strikes the ground on `introPlant()` (31): a small ring of flame round the staff's foot, an anvil and a
  fire charge; in the long intro a blaze from its halo as it proclaims (`introProclaim()`, 71). Effects at clip ticks
  past a veteran's 40 are not scheduled (`onIntro(ticks)`). All small and round it; nothing crosses the title card.
- **The stage change: it bursts open.** On `phaseBurst()` (the clip's `burst` 16 at the stage change's speed: scene tick
  17 cinematic, 9 plain) a burst of flame and a few lava sparks from its halo (`burst`), with a blaze shot and a beacon
  chime; the 1.x start-of-scene flame burst (120 particles, which covered the boss under the card) is gone. Both clips
  share the beat (phase2 bursts open, phase3 slams its staff down on it). The new stage's sun fire still kindles on tick
  16 of the scene (`PATCH_DELAY`, once the shockwave's throw is down), independent of the clip.
- **The death: it burns out.** `deathFx` with `DeathBeats` (the Frost pattern), in both scene modes: flame from its chest
  on the blow, a ring of ash round it as its knees strike the ground, smoke from its halo and a beacon going out as its
  moon covers its sun, and as each part burns out embers (small flames, ash, smoke) drifting up from that part's middle,
  its body the last and largest. The parts' middles at their beats are Java's points `ember_0`..`ember_4`
  (`DEATH_EMBERS`), asserted by the anim script (`ember_check`, within 1 pixel). It never moves and pushes nothing.
- **Rule 4.12 holds**: no scene effect touches anything.
- **Head x/y keys** only in the scene and stagger clips (the intro's bowed head, the stagger's hanging head, the death's
  last look up); the attack and loop clips key the neck.

Clipping (`python tools/art/animkit/check.py sun_herald --stage N`): arm against trunk reaches 1 to 4 pixels where the
arms cross the chest or the big pauldrons swing into the cuirass (sunburst's gather, the stage changes, the supernova's
spread), the same depth the reviewed 1.x clips had (its `phase` 4.1); the shots show no visible clipping (the
pauldrons are hollow-looking plates over the shoulders). No arm reaches the legs.

Shared files touched in stage b (stage a's table above still holds, `SafePush` included): `client/Showcase.java` only
(`heraldShots()` grows the tour: more named poses in its attack table, then `heraldTour()` with `heraldIntroShots`,
`heraldSceneShots`, `heraldDeathShots`, `heraldBlendShots`, `heraldSequence`, `heraldLoopShots` and three helpers
(`heraldFull`, `heraldCard`, `heraldSceneSetup`), all called from `heraldShots()`). No framework class, no shared art
file (`bosslib.py`, `validate.py`, `animkit` unchanged). Deleting the `EdgeGuard`s (below) touched only the lane's own
classes and tests.

Every other animation file rebuilds byte-identical (every boss and minion of both families, rebuilt from its script
and compared with git; only the titans' preview renders differed, put back). The `-PwriteTimings` runs again rewrote
the other timings files in line endings only (put back).

### Knockback: the framework's `BossKnockback` (stage b)

The base brought `boss/BossKnockback` (a lowest-priority knockback listener that makes every boss's and boss minion's
hit knockback safe, without marking a fully blocking player). The herald's own `EdgeGuard` (and the leviathan's) did
only that, so both are gone (their own commit); `knockbackNeverThrowsOffTheIsland` (both bosses),
`airborneVictimsAtTheEdgeComeDownOnTheIsland` and `blockedHitIsNotPushedOnScreen` stay and now pin the framework
listener. The Ember Acolyte and the Starling are boss minions, so their bites are covered too.

### Showcase (stage b)

`-PshowcaseOnly="(hud_)?boss2_(sun_herald|minion_ember_acolyte).*|anim_check.*"` (`[AnimCheck] PASS`, 6769 frames, and no
`[AnimCheck] FAIL` line anywhere in the run): stage a's steps (their attack table grown by named poses: the flare drawn
back `_pose_m5`, the sunburst gathered `_pose_m4`, the corona's staff overhead `_pose_m6`, the blade's second and third
sweeps `_pose_t13`/`_pose_t26`, the eclipse's raised arms and rising moon `_pose_m5`, the volley wound up `_pose_m8`
and mid-sweep `_pose_t6`, the wind gathered `_pose_m4`, the supernova charging and levitating `_pose_m12`, the rise's
second fling `_pose_t22`), then `heraldTour()`: `hud_boss2_sun_herald_intro` and `_de` (the card, the herald proclaiming
above it), `_intro_t4` .. `_t104` (kneeling in its eclipse, the moon sliding off at dawn, rising, the staff strike at
`_t30`, standing at `_t40`, proclaiming), `_phase2_t10/16/30/56`, `_phase3_t6/11/16/30`, `_stage3`, `_stage3_end`,
`_stagger`, `_stagger_t4/26/42`, `_death_1/2/3` (44 knelt, 66 the eclipse, 98 burning out: the halo gone, the arms
still whole) with `_t92`/`_t106` and `_plain` (its `_death_3_plain` at 99 since the review round: the arms going),
`_blend_start_t*` and `_blend_end_t*` (the supernova from idle_p3 and back), `_blend_stagger_t*`, `_idles`,
`_idle_p1/2/3`, `_walk_p1/2/3` (two frames each), besides stage a's arena, fire, anti-air and Ember Acolyte shots. 129
shots (224 with the setups), backed up in `run/screenshots/sun_herald_stage_b/`.

What the shots changed (retaken in a second pass, `[AnimCheck] PASS` again):
- **The intro's card sits across the middle of the view**: the intro frames from a fighter's height had the herald
  behind it; they use the card camera now (`heraldCard`: higher, farther, looking down at its feet), the herald standing
  above the card, as the stage-change and death frames already did.
- **`_stage3` at eye height**: the stage change's shockwave threw the (creative) camera player 16 blocks back, the
  herald far off behind the card; it is a spectator at the card camera now, as for the phase frames.
- **The blended stagger**: a herald with its AI on turned its back to the camera before the hit; it now has no AI until
  the hit (which turns it on), so the blend frames show its front.
- **The walks**: a herald set on an armour stand 32 blocks off never walked in the 26 ticks; it is sent walking along
  the stage now (`getNavigation().moveTo`, the Frost Titan's way), two frames 6 ticks apart.
- Seen and left: the stage change's white explosion (the framework's, see "Open for phase 3") hides the herald at
  `_phase2_t10`, `_phase3_t6` and `_t11`; the supernova's lava sparks trail black smoke through the blend-end frames
  (stage a's effect, for Fx 2.0); the flare's flames still start in front of its head while the staff's sun points lower
  (for Fx 2.0, see below).

### Review round (stage b)

- **Euler keys that took the long way** (the reviewer's find): GeckoLib lerps each Euler axis on its own, and the staff
  and leg solvers wrote angles in (-180, 180] with no continuity between samples. The eclipse's staff flipped upside
  down for about 3 frames (clip ticks 10 -> 11: two keys 13.6 deg apart in the world, 173 deg apart per axis), the
  corona ring's staff did the same in its twirl, and the feet spun 313-323 deg in a tick in the intro's and the death's
  kneel. The fix is a new, additive animkit module, `animkit/euler.py` (unit tests in `animkit/test_euler.py`):
  - `nearest`: of a rotation's triples (each axis +-360, and the other branch (x+180, 180-y, z+180), taken over the
    bone's rest rotation, which GeckoLib adds per axis) the one nearest the last sample;
  - `track`/`Continuous`: a solver's output made continuous on a fixed grid (an eighth of a tick), so a value depends
    on t only, not on the order the bake asks;
  - `settle`: a track that passes the lock (y = +-90; the eclipse's staff does, the corona's twice) can come back to its
    start rotation on another triple, and an attack must end on the base pose's own numbers (the "attack" controller
    blends 4 ticks from them, the contract check allows 4 deg). Seams (two samples 0.4 ms apart) switch it back where
    the path passes the lock, where the switch shows next to nothing: eclipse 1, corona ring 2, phase3 1. The intro
    anchors its end instead (its start is free), the held death its start;
  - `sample_finer`: more samples where GeckoLib's per-axis lerp of a chain (body .. staff) strays more than 5 deg from
    the real path between two samples (the corona's twirl turns 216 deg a clip tick);
  - `check` (run by both herald builds): no key pair that turns more than 90 deg on an axis where an equivalent triple
    would be under 0.6 of that, and whose lerp turns the bone more than 30 deg farther than the direct turn. The last
    condition is mine: near the lock x and z swing fast together while the bone barely turns, and the other branch is
    close there too (two such pairs remain in the herald, 27 vs 15 deg and 20 vs 9 deg). Pairs under 1 ms are steps.
  The staff left bosslib's `SPIN_WRAP` (its 0.1 ms whole-turn wraps are not needed now). Before: 17 pairs by the
  coordinator's rule (12 of them those 0.1 ms wraps; the 5 real ones the four feet and the eclipse flip), and the
  reviewer's staff_path.py listed 19 intervals (the 12 wraps, and 7 real: phase2 59 deg extra, phase3 120, sunburst 42,
  corona 44, blade 73, supernova 49, the eclipse flip 343). After: the check passes and staff_path.py lists nothing.
- **`staff_dir`** asserts its blended direction stays longer than 0.2 and more than 10 deg from straight down
  (`bosslib.align_y` flips the twist there). The blade's overhead slash blended its two nearly opposite ends through
  length 0.07 (the staff snapped over the top in under a quarter tick): it has a key over the top now (half a tick in).
- **Cloth at attack ends**: `robe()`/`mantle()` hold their waves from the clip's length on (an attack's last 4 clip
  ticks play server ticks past it). Attack ends were up to 2.7 deg off the base pose, now 0.2.
- **Intro effects over a death**: `onIntro` schedules with `laterUnlessDead` (a herald killed mid-intro played the dawn,
  the strike and the beacon's proclamation over its death). Tests: `introKilledMidwayShowsNoMoreOfIt`,
  `veteransIntroStrikesButDoesNotProclaim` (the veterans' intro: the strike before tick 40, no proclamation).
- **`DEATH_BURN`/`DEATH_PARTS`**: `DEATH_PARTS` (only named in a comment) is gone; `DEATH_BURN` goes out as the death's
  "gone" beats (burnout + 6), and the anim script burns its parts away by them (asserted: one burn time for all).
- **The rain's lead** used `getDeltaMovement()`, which on the server never holds a player's walking (the server sets it
  only from pushes; a test player keeps its last knockback there for good). `position - (xo, yo, zo)` does not work
  either: `ServerLevel.tickNonPassenger` resets a player's old position at its own entity tick, and its move packets are
  handled between ticks, so for a player that ticks before the herald it reads 0. It uses `getKnownMovement()` now
  (vanilla 1.21.1: a player's last move as its client sent it; any other entity's delta movement). A mock player sends
  no moves, so its lead is where it stands; `rainLeadsAPlayerByItsOwnMove` sets one with `setKnownMovement`.
- **The rain's fallback** is a hook now (`rainSpot(e, aim)`), pinned by `rainAimedIntoAWallComesUnderTheFeet` (into the
  ladder's wall, into a closed door's side, onto an open trapdoor's side: under the feet; open floor: at the aim).
  The first suite run showed what the random jitter hid: aimed onto the top of an open trapdoor's side, a glob came
  down a block up on that edge. A glob now comes down at the aim point only on ground the target could step up to
  (`maxUpStep`), else under its feet. That failed run also failed the Leviathan's `knockbackNeverThrowsOffTheIsland`
  in the next batch: the failed rise test left its herald alive, raining sun fire onto the next batch's island (the
  base's `FailedTestCleanup`, merged since, prevents that echo).
- **`_death_3_plain`** shows the arms going now; at 98 both modes showed them whole, as the beats say. A frozen frame
  draws a whole tick on (`DeltaTracker` gives partial tick 1 while frozen), which the plain death's 1.75 makes 1.75 clip
  ticks: asked for 101, the shot showed 103 (arms gone, the head going), so it asks for 99 and shows about 101.5, the
  arms half burnt away. Every frozen scene frame of a sped-up scene is that much later than its label.
- **Re-shot** (`[AnimCheck] PASS`, 6768 frames): `_eclipse` (`_t8`, `_t15`, `_impact`, `_pose_m5`, `_hut`), `_corona_ring`
  (`_t8`, `_t22`, `_impact`, `_pose_m6`), `_intro_t4/13/16/22/30/40`, `_death_1/2` and their `_plain`, `_death_3_plain`,
  `_blend_end_t82..t90` (the cloth at the supernova's end). A frozen frame shows a whole tick, where old and new keys are
  the same rotation, so those frames match the old ones; the flips lived between ticks. The family renderer's
  in-between frames (`animkit/sheet.py` at fractional ticks, the exported keys lerped per axis as GeckoLib does) show
  them gone: the eclipse's staff stays upright through clip ticks 10-11, the corona's staff twirls upright instead of
  tipping over at 3.5 and 5.25-5.5, and the feet no longer poke through the floor at intro 19.3/20.5 and death
  41.7/42.7.

- **Lane end**: with the base merged up to f1b85d3, all 499 GameTests passed 3 times in a row (the herald's review
  round added 4 of them); `bosses/validate.py` 0 errors, `animkit.test_attacks` and `animkit.test_euler` pass, and the
  Frost Titan's, the Astral Seraph's and the Nebula Leviathan's animation files rebuild byte-identical.

### Open for phase 3

- **Shields and the herald's blows** (balance): its hits are `strike`, a melee `mobAttack` from the herald, so a raised
  shield facing it blocks them whole (`strike` counts the block as landed: no retry, no health lost). A shield therefore
  blocks the supernova from anywhere in the open (the ultimate's only counterplay was meant to be cover), and the
  eclipse's pillars and the rain's globs, which fall from above, are blocked by a shield raised toward a distant herald.
  Their knockback is vanilla's from the herald's position too: a pillar of light pushes its victim 0.4 away from the
  herald, wherever it stands. Candidates: a damage type of their own (as the sun fire's, with `bypasses_shield`, and
  `no_knockback` for the falling ones), or a framework option on `strike`. The sun fire already has its own type.
- **The ground under a player, shared convention**: `ZoneGround.groundY(level, x, z, fromY, depth)` starts 2 blocks over
  `fromY`, so a boss that passes a player's feet height puts its zone on a low roof over the player (a 2-high hut), where
  it is not seen from inside but still hits (zones hit 3 blocks below themselves). The herald does not use it under a
  player: its own `SunHerald.groundUnder` scans from the feet down, judges ground and headroom at the point (only the
  collision boxes that hold (x, z) count, so a door, a ladder or an open trapdoor at the feet is no wall), and gives none
  inside a wall or a pillar. Other bosses that place zones under players with `groundY(..., e.getY(), ...)` have the roof
  issue. A shared helper on `ZoneGround` (the herald's scan, moved there) would settle it for all.
- **Overlapping rain patches**: a glob's patch over cells still burning from an earlier glob skips them, so those keep the
  earlier (at most 88 ticks earlier: 4 waves of 22) expiry and go out first. A layer that could take the later expiry would need an
  `ArenaEdits` call to re-time a standing edit; not worth one for this.
- **The burst's reach**: the supernova hits within a 40-block sphere round its core and inside its 40-block circle (the
  1.x box was 40 blocks each way): a player more than about 40 blocks above its core is out of it.
- **The stage change's explosion hides the boss** (framework, `CelestialBoss` at the start of every TRANSITION: two
  `EXPLOSION_EMITTER` particles at the boss's middle): its white clouds cover the herald for about the first 12 ticks of
  the scene, under the title card (`boss2_sun_herald_phase2_t10`, `_phase3_t6`, `_phase3_t11`), which guide rule 4.6
  asks no boss effect to do. The herald's own effects there are gone (its stage-a flame burst) or come on the burst
  (tick 17); the framework's explosion is for phase 3 or the Fx 2.0 pass to shrink.
- **`SafePush.burns()` names `stars.SunFireBlock`** (a shared framework class knowing a Stars block, added in the first fix
  round): phase 3 moves it to a block tag (unsafe landing ground: lava, fire, magma, sun fire), so no lane's block is
  named in `boss/`.
- **`bosses/validate.py`'s minion contracts differ between the Stars and the Empire lanes**: each lane grew the minion
  entries its own way in the shared family validator. Phase 3 must unify them into one contract when the lanes merge.
- **The eclipse and a player high on a ladder**: its circle goes on the ground under the player (`groundUnder` scans from
  the feet down, and a ladder is no floor), and a zone hits at most `Telegraph.REACH_UP` (`ZoneGround.MAX_STEP + 0.5`)
  above itself. A player climbing more than that gets the circle on the floor below and the strike misses. A column hit
  for the pillar (as the anti-air moves have) would fix it.
- **The animkit Euler check for every boss** (`animkit/euler.py`, review round of stage b): GeckoLib lerps each Euler
  axis on its own, so a solver's keys that cross a wrap or change branch turn a bone the long way round. The herald's
  build runs `euler.check` on its file; every boss should. The coordinator's scan found long-way trident keys in the Tide
  Titan too. A boss adopts it by keying its solved rotations with `euler.track`, calling `euler.settle(c, ends)` (and
  `euler.sample_finer` for a held prop's chain) last in each clip, and `euler.check(data, rests)` after the export.
- **Leads from a player's delta movement**: the Astral Seraph's lance (`AstralSeraph.java:484`) and the Nebula
  Leviathan's stars (`NebulaLeviathan.java:692`) lead their targets by `getDeltaMovement()`, which on the server never
  holds a player's walking (and holds a test player's last knockback forever). The herald's rain uses
  `getKnownMovement()` now (see "Review round (stage b)"); the other two should too.

### Effects for the Fx 2.0 pass

(Done in stage c: see "Effects (stage c)" below; this was the list it worked from.) Fx 2.0 (real geometry) is a separate pass for every boss, after stage b; the herald's effects stay at stage a's level
(particles and block displays), and stage b's scene effects are particles too. What Fx 2.0 should replace:
- the flare: a real beam from the staff along its line (now flame particles), and burning ground under it;
- the corona ring: a ring-shaped fire wave (now a flame-particle ring);
- the sunburst and the landing: a burst of light and a shockwave (now flame, lava and explosion particles);
- the eclipse: a pillar of sunlight striking down (now a shroomlight spike display), and the darkened sky;
- the sunspears and skyward spears: spear models with light trails (now thin gold-block displays);
- the rain: falling fireballs with trails and splashes (now shroomlight displays falling);
- the supernova: an expanding sphere of light and a shockwave (now a flame-particle ring and burst);
- the solar wind: a sheet of wind and light rolling out (now cloud particles);
- the rise: flames under its feet as it lifts (now flame particles); the stage change's flare;
- sun fire itself: the block's animated texture stays (it is a block, not an effect); its rising sparks (`animateTick`,
  small flames) could become Fx embers and a heat shimmer;
- the intro (stage b): the dawn's flame puff from its halo (a burst of sunrays), the staff strike's flame ring (a ring
  of fire running out over the ground), the proclamation's blaze (a flare of the halo);
- the stage change's burst (stage b): flame and lava sparks from its halo (a sunburst of rays and a shockwave of light);
- the death (stage b): the blow's flame, the kneel's ash ring (a dust ring), the eclipse's smoke (the halo's light
  going out), each part's embers (glowing flakes drifting up as it burns away);
- the flare's beam starts at `front(0.9, 0.78)`, a point in front of its head; the clip points the staff's sun down the
  beam lower and to its right: Fx 2.0's beam should start at the staff's sun (a model point, as the death's embers).

### Effects (stage c)

Fx 2.0 (LANE-GUIDE §3.10) in place of its flame clouds, its gold-block spears, its falling shroomlight and its shroomlight
spike; particles stay as small accents (a few flames and sparks, ash and smoke in its death). White-gold sun fire:
`SUN` 0xFFE9A8, whiter `SUN_HOT` for the cores and flashes, deeper `SUN_DEEP` for embers and the sun fire's glow. Code:
`stars/SunHerald.java`; tests `test/HeraldFxTests.java` (8); showcase `heraldFxShots()`
(`-PshowcaseOnly="boss2_sun_herald_fx.*"`, 35 shots, at night on its island over the void, a few by day).

| Move / moment | What it draws |
|---|---|
| `solar_flare` | a pulsing beam of white-gold sunlight from its staff's sun (`FLARE_SUN`, a model point: the clip thrusts the staff forward, its sun 4 blocks out, 1.8 up) to the line's end, slanting down through anyone on the line, and a burning strip lying along the ground from the line's start to its end; both drawn whole at the impact and re-drawn at the beam's new angle as it turns after its target (every 2 ticks at most, once it has turned 0.75 degrees; each new pair already whole, the old one stopped); gone with the flare |
| `sunburst` | a shell of sunlight bursting out over its circle in 6 ticks (a spreading dome), the ground flashing white-gold, heat and embers rising |
| `corona_ring` | a ring of sunlight racing out over the arena (`coronaSpec`: a spreading ring pool, 0.6 a tick, band 1.8, started a tick before the impact); a few flames on it |
| `dawn_blade` | each sweep, the instant it lands: a fan of 9 rays of sunlight over its whole wedge |
| `skyward_spears` | three spears of sunlight flung up at the flier: beams whose heads (the spears) reach it as they strike, light trailing; a flash of light on it |
| `eclipse` | its sun eclipsed high over it for the whole eclipse (22 up: a near-black moon of void inside a sphere of white light whose glowing rim is the corona) and the arena darkening (void motes, whose capped dark fog closes round whoever stands in them; vanilla's Darkness stays); each strike a thin aim from the sky while its circle fills, then a pulsing pillar of sunlight 24 high, a flash and molten drops where it lands |
| `sunspear_volley` | each spear a beam of sunlight from its hand whose head reaches the line's end as it lands (4 ticks), a flash and sparks there |
| `solar_wind` | a low front of wind and sunlight rolling out over its circle (a spreading dome 2.6 high, a ring under it), a few clouds |
| `supernova` | the charge: a sphere of white-gold light round its core for the whole 60 ticks, popping as it bursts, embers rising round it; the burst: a low dome of golden light racing out over its whole reach in 8 ticks (a spreading dome 40 blocks out and 12 high, its foot glowing), a flash under it, heat and embers after; a ray of its light reaches the eyes of each it burns and stops on the cover of each it spares: the cover rule in one look |
| `heliacal_rise` | as it lifts off, the ground flashes and a column of embers rises under it and stays while it hovers; each glob a streak of fire from where it hovers onto its circle, landing with the hit (its head the glob), splashing molten drops, a flash; the landing a ring of sunlight bursting out over its circle, the ground flashing, rock and embers thrown up |
| sun fire | each patch a sheet of the sun fire's glow over its cells for its whole time (`patchSpec`, also a fallback patch's and a rain patch's); from stage 2, with each kindling, the heat over its arena: a volume of embers over home's ground out past its patches until the next kindling (`heatSpec`; its haze is the volume's own fog). Late joiners get both. The block's own animated texture and sparks stay |
| stage change | in place of the framework's ground ring (`stageBurst`, overridden): a ring of sunlight racing out under it as far as the shockwave pushes; on its burst (the clip's 16) twelve thin rays of sunlight round its halo (clear of its face: a first try's flare over its head hid it under the card) |
| intro | dawn: eight rays from its halo; the staff's strike: a ring of sunlight running out over the ground from its foot, embers; the proclamation: twelve long rays round its halo |
| death | a flash on the blow; the kneel's ring of ash and embers round its knees (a low, hollow embers volume); its halo's light going out in a last flare; each part burning out in a flash and glowing embers drifting up from it (a small embers volume), its body's the largest |
| hidden target | it steps out of a dome of light beside the target |
| ambient | in place of vanilla's flames round it (`ambientParticle()` gone): every 24 ticks its halo throws off two small sparks of sun fire (glowing debris with ember trails) that fall round its feet. Its ash, smoke and cloud accents are gone (the kneel's ash ring is a low ring of embers and ash); a few vanilla flames stay as accents (sun fire's own flames) |

**Hits.** The flare burns what its two beams draw (`Fx2Hits.beamHits`: the beam from the staff's sun, or the burning
strip, whose hit radius is the line's half width less a player's half width), each victim at most every 12 ticks as
before; the line zone stays its warning. A player standing on the line is burned as before; one standing high over it
far out is no longer (the beam runs low there; the old zone reached 2.5 blocks up). The corona's ring is its hit and
its moving zone: step k is the band of the ring drawn k + 1 ticks in (`coronaBand`), 0.6 a tick and 1.8 wide like the
old band, half a tick later (it trails the old one by 0.3 blocks: a spreading ring starts from nothing). The eclipse's
strikes hit the column over their circle (`enemiesInColumn`, as before stage c; the fix round below). The supernova keeps
its cover rule (the rays and the tell only show it). Damage numbers and the hazard/blow classes are unchanged.

**Budget**: see the fix round below (the real running effects at four players, `StarsFxMixTests`). (The hand-built
supernova mix of stage c cost 40 972 at high, not the 56 770 written here before.)

**Shared files**: `client/Showcase.java` (`heraldFxShots()` and two helpers, one call from `heraldShots()`),
`test/Fx2PaintTests.java` (its three mixes).

**Known limits.**
- A turning beam is re-drawn in steps (2 ticks, at least 0.75 degrees): as the old pair fades over a few ticks, a faint
  ghost trails the new one. It uses `CelestialBoss.fxStartedAgo` (the late-start hook) so each new pair starts whole.
- The supernova's dome is light (drawn through blocks: light hides nothing); the cover reads by its rays, not by a
  shadow. A first try as a 40-block bubble read as a grey moon, and as grey fog from inside it.
- The heat is one volume over the arena, renewed with each kindling (not per patch); a patch put out early (smothered,
  blasted) keeps its sheet until its time ends.
- The eclipsed sun stands where the herald was as the eclipse began (22 up), not over the arena's middle; the void
  material shows faint violet veins even tinted dark.

### Effects fix round (stage c review)

- **Eclipse**: each strike a modest pillar (`PILLAR_WIDTH` 1.1, core 0.5) onto its circle's middle and a pool of light
  exactly the circle's size where it lands (`eclipseImpact`); the hit the circle's column (`eclipsePillarLightsWhatItStrikes`;
  `SunHeraldTests` strike doors, ladders and still players). The corona a rim of light (`StarFx.bubble`, 5.4) round its
  4.0 moon (`ECLIPSE_CORONA`, `ECLIPSE_MOON_R`: the mix of stage c had 3.9 and 3.2); the darkening covers the whole arena
  (void motes 30 round, 20 high, from 2 under its ground: `ECLIPSE_DARK_R`, `_H`), so its dark fog closes round every
  player in it, by day too (by day it read as soot over the middle only).
- **Supernova**: the shell lower (`NOVA_SHELL_HEIGHT` 7) and white-hot (`SUN_HOT`), drawn as a rim of light (`Fx2.RIM`:
  clear over the arena, bright edge-on); a bright ring at its foot racing out with it (`novaFront`: a `SPREAD` ring pool,
  band 2.5), its leading edge; the charge's sphere a rim of light. **Cover tell**: over the charge's last 20 ticks
  (`NOVA_TELL`, re-aimed every 4) a thin aim of its light from its core to each player it would burn now (and its
  target), none to one in cover (`supernovaRaysShowTheCover`: the exposed player gets an aim, the covered one none). One
  helper (`coverBetween`) for the rule, the rays and the tell; the dead `exposed()` is gone.
- **Flare**: the beam starts at the staff's sun, which stands off the line's axis (about 0.34): its hit radius is narrowed
  by that offset (`flareOffset`), so the flare reaches nobody 0.25 outside its line on either side, all along it
  (`flareTouchesNobodyOutsideItsLine`, through the whole hit, `flareTouches`); 0.1 inside is burned. Whole beams through
  `Fx2Hits.beamExtend` (`wholeBeam`).
- **Rim shells**: the flash on the flier (`_sky_t7`), the hidden target's dome and the death's flashes. The low ground
  domes (the sunburst's, the solar wind's front) stay plain light: a rim dome a few blocks high is edge-on from eye
  height and turns white all over.
- **Cap**: a rain glob is its streak and its splash only (no flash, no sheet over its little patch: its sun fire glows by
  itself), so five waves on four players stay within the clients' 64 effects.
- Showcase: the flare aimed east (`"east"`: its line clear of the dais that hid it) from the south-west and from beside
  its line; `fallen_supernova_t2`, `fallen_eclipse_eye` (the Fallen Stars itself).

### Effects polish pass (after the four lanes' merge)

- **The turning flare's hit is tested** (second round, review A3): `flareSweptTouches` (pure) and
  `turningFlareBurnsWhatItSweeps`, checked by mutation (without the offset and without the sweep it fails).
- **The flare re-aimed** (the known limit "a turning beam is re-drawn in steps ... a faint ghost trails"): its beam and
  burning strip are drawn whole on the impact and re-aimed onto its line every tick (`Fx2.Handle.aim`; the clients ease
  them round), so no old beam fades behind the new one. It burns what the ease swept since the last tick
  (`flareSwept`: the strip through `Fx2Hits.beamSweepHits`, the beam along the same ease against its hit radius less its
  start's offset from the line), each victim at most every `HIT_GAP` as before; `flareTouches` (the instant test) and
  `flareTouchesNobodyOutsideItsLine` unchanged. `HeraldFxTests.flareStartsAtTheStaffsSunAndTurns`: the same beam and
  strip turn after the target. (`FLARE_REDRAW`, `FLARE_REDRAW_TURN` are gone.)
- **The eclipse's pool at night**: each pillar's end is sunk 0.7 into the ground (`PILLAR_SINK`: the ground hides half
  its flare, which flattened the pool round its foot) and each strike's pool gets a bright rim of white-hot light round
  its circle's edge (`eclipseRim`, a ring on its ring grid, `Fx2.RING`). Its hit is the circle's column (unchanged).
  `eclipsePillarLightsWhatItStrikes` checks both.

### Fix round: the three bosses together

**Budget** (`StarsFxMixTests`: each boss's heaviest stage-3 moves one after the other with four players in the arena,
their real running effects, ambient accents, a Seraph's standing choir and a Herald's burning arena included; every
tick under the clients' cap of 64 effects a boss, every 3 ticks the mix decided at high, medium and low from the target
player's eyes: nothing lowered, within each budget; the most at once and the worst vertices):

| Boss | Move (four players) | Effects at most | High (70k) | Medium (56k) | Low (40k) |
|---|---|---|---|---|---|
| Seraph | light lances (with the choir) | 32 | 27 844 | 23 076 | 19 188 |
| Seraph | radiant nova | 10 | 13 867 | 11 059 | 9 051 |
| Seraph | feather storm / judgement | 22 / 14 | 15 504 / 13 500 | 12 836 / 11 372 | 10 808 / 9 724 |
| Leviathan | star rain (+ 12 rifts of a refused rim) | 34 + 12 | 31 568 | 26 512 | 22 824 |
| Leviathan | devour / gravity tide | 11 / 9 (+ 12) | 14 712 / 14 085 | 10 568 / 9 082 | 7 996 / 5 910 |
| Herald | supernova (arena burning) | 21 | 49 344 | 38 321 | 28 106 |
| Herald | eclipse (four strikes) | 32 | 49 227 | 38 659 | 29 882 |
| Herald | heliacal rise (rain on four) | 27 | 38 103 | 28 847 | 21 534 |

The rim's rock is checked in `rimBreaksAwayAndIsRestored` (at most 21 debris). A big `SPREAD` ring (the nova's, the
supernova's foot, the corona) cost 55 000 to 130 000 vertices on the pool's square grid; it runs on a ring grid now
(`Fx2Shapes.ringGrid`), a few thousand.

**`attackEndedEarly()`** is pinned by `Bosses2Tests.attackEndedEarlyOnlyOnAnEarlyEnd`: false outside an onEnd (onStart,
onTick, between attacks) and on a normal end (a combo link chaining on too); true when another attack is forced over
it, its target is lost, a stagger or a stage change cuts it. The test reads it through `boss/AttackEndProbe` (a new file
in the boss package: the method stays protected, its name and place unchanged).

**Shared files in the fix round** (small, additive): `core/Fx2.java` (`RIM` 1 << 15, `funnelAlong`), `core/Fx2Hits.java`
(`beamExtend` public), `core/Fx2Shapes.java` (`ringGrid`: only `SPREAD` rings), `client/fx/SheetPainter.java` (rim mode,
nebula near fade, light tubes' daylight band, the ring grid), `client/fx/BeamPainter.java` (flare caps, 16 wedges for big
flares, the daylight ribbon), `client/fx/FxPainters.java` and `FxRenderer.java` (the daylight from the sky: one line),
`client/Showcase.java` (`fxWorld`, the Fallen Stars shots, the re-framed flare and rim shots), `client/FxShowcase.java`
(`starsLooks`: `fx_gallery_beam_flare_caps`, `fx_gallery_rim_night`, `_day`), `test/Fx2Tests.java` (SPREAD's golden
values in `hitFrontsAreUnchanged`), `test/Fx2PaintTests.java` (the Stars' hand-built mixes out), `test/Bosses2Tests.java`
(one test), `boss/AttackEndProbe.java` (new).

**Hits with the spec as it was sent** (the Tide review's cross-lane find: `BossFx.start` gives a seed-0 spec a random
seed on the copy it sends, and shapes may vary with it). Checked every hit of the three that reads a drawn effect: the
beams (`beamHits`, `beamRadius`, `beamReach`, `beamHead`), the spreading rings and domes (`poolRadius`, `poolInner`,
`domeScale`, `domePop` with `SPREAD`) read no seed; the flare already hits with its handles' specs; the pillars, the
stars and the eclipse strike columns, the supernova clips rays. Even so the nova and the corona keep the ring as sent
(`StarFx.drawn(handle, local)`: the handle's spec, the local one if it was not sent) and their steps read that
(`SeraphFxTests.novaRingRacesOutAndStrikesOnce`, `HeraldFxTests.coronaStrikesWithTheRingAsSent`: the running ring is
the spec the steps read, its seed not 0, and its band the same as a seed-0 copy's). The SPREAD golden values run with
two fixed seeds (`Fx2Tests.hitFrontsAreUnchanged`).

**For the merge** (notes only, nothing done here):
- `SPREAD` (bit 7) and `RIM` (bit 15) join T2's `Fx2.FLAGS` and its `flagBitsAreDistinct` test.
- `client/fx/DebrisPainter.java`: take both sides (the coloured feather here, the others' changes there).
- LANE-GUIDE §3.10's budget sentence: combine the lanes' numbers into one.
- The thrown halo as a moving sheet and a turning beam without the fading ghost (the flare): through the Empire lane's
  `Handle.aim` and `beamSweepHits` once merged.
- A shared `CelestialBoss.attackFx` (the handles an attack stops when cut) is planned: the Stars bosses' `runFx` lists
  move onto it then.

### Gotchas

- **`ArenaEdits.set` refuses any `BaseFireBlock`** (and lava): a fire-like edit must be its own block, outside
  `#minecraft:fire`.
- **`ArenaEditData.owner` is package-private**: `isBossPlaced(pos, state)` is the public way to ask whether a block is a
  recorded edit (any boss's), and `arena().positions(tag)` which of the boss's own stand.
- **Vanilla saves `NoGravity`**: a move that turns gravity off must turn it on in `onEnd` and clear it on load.
- **`passiveTick` does not run while the boss has no AI** (`setNoAi`): the sun fire's burn and the kindling need it on in
  tests.
- **Test players have 20 health**: the supernova's 38 kills one and a tracker reads 20 lost; the herald's tests give their
  players 100 (`sturdy`).
- **A test player's velocity tells a knockback**: test players keep any velocity for good, so a burn that knocked them
  back shows in the next tick's check (read it before clearing it).
- **Tick order in a test**: `onEachTick` and `runAfterDelay` callbacks of one tick run in no fixed order, after the level
  tick; a check "the impact came this tick" reads the player's health or the tracker, whichever ran first.
- **The GameTest floor is one layer with air under it**: a scan for ground that goes on past a wall finds "ground" under
  the floor; `groundUnder` stops at the first solid block (ground with room, or a wall: none).
- **A data-driven damage type** needs its JSON in the data pack (`runData`); `SunFireDamage.of` looks it up in the level's
  registry, so it fails without it.
- **The light engine is not the server thread's**: calling `runLightUpdates()` from a GameTest fails the test ("ran
  automatically on a different thread"); read the light a few ticks later instead.
- **GameTest names are the method names**, without the class: `arenaChangesOffFallsBack` exists in four classes, and the
  log tells them apart only by their messages. In the first run with this boss, the seraph's failed once ("the well
  struck the player standing in it after the stage change") and passed in every run after: a flake to watch.
- **The shared scratchpad**: the showcase script's log needs a name of its own (another agent had written to the same
  file name before).
- **GeckoLib lerps each Euler axis on its own**, also between two keys of the same rotation: a solver's raw angles flip
  a bone the long way round wherever they wrap or change branch. Key solved rotations through `animkit.euler.track`.
- **A failed GameTest left its boss alive**: its cleanup at the end never ran, and the boss went on next to the next
  batch's ground (a herald raining sun fire onto the Leviathan's island). The base's `FailedTestCleanup` (f1b85d3,
  merged after the review round) cleans up after a failed test now; before it, a second failure was often only the
  first one's echo.

## Phase 3, round C: animations (lane SE)

### Quality pass: the picks, and why (written before changing them)

Every clip's key-frame sheet of the three bosses was rendered before the round (`<boss>_anims.py`, kept in the
round's scratch `p3c/SE/before/`) and looked at; these are the weakest of the moves a player sees most:

- **Astral Seraph, the glide loops (`fly`, `fly_p2`, `fly_p3`, one function).** The side view shows it bolt upright
  while it flies (blend 0 forbade a held lean, so the glide only rocked), and the wingbeat is a plain sine: the
  wings go up as fast as they come down, so nothing in it has weight.
- **Astral Seraph, `attack.dive`.** The brief's "a real dive and pull-up": at the swoop (server tick 11) it is still
  nearly upright and only pitches in the last 2 ticks before the skim, the skim is 66 degrees (not level), and the
  pull-up is a quick return to upright with no braking beat.
- **Nebula Leviathan, the swim loops (`fly`, `fly_p2`, `fly_p3`).** The undulation is mostly sideways and small, the
  side view barely moves, the fins stroke as evenly up as down: it drifts more than it swims.
- **Nebula Leviathan, `attack.coil`.** It curls round its prey level, with no bank into the turn (the body only rolls
  8 degrees), so the coil reads as a flat bend seen from the side.
- **Sun Herald, `attack.solar_flare`** (its first and most frequent move). The windup and the thrust are all staff and
  arms: the pelvis neither shifts back nor lunges, the feet never move, the "crouched into it" impact is upright from
  the side.

### The halos spin in the renderer, "main" blends 5, a posture per stage (round C, item 1)

Supersedes "One base pose for every stage" (the seraph's and the herald's stage-b decisions above).

- **Seraph:** `halo` (0.75 deg a tick) and `halo_inner` (-1.1) are `spinningBones` about their own z;
  `spinSpeed` is 1 + 0.9 a stage, x1.3 in flight, x1.8 in an attack, 4.5 through a stage change, 2 in the intro, 0.3
  staggered, 0.2 dying (the halo dims and falls with it). The rings now hang from an empty `halo_mount` (the model's one
  change: a bone, no cube, the texture and the stage textures byte-identical), which takes the stagger's and the death's
  tilts, since no clip may key a spinning bone's rotation. Stage postures (`POSE`): stage 2 raised a pixel, leaning in
  3 deg, the arms forward and open, the wings half raised; stage 3 raised 1.8, leaning in 7, the arms spread and
  clawing, the wings raised high.
- **Herald:** `halo` (0.6) and `halo_rays` (-0.9) about their own z (they hang from the existing `halo_mount`);
  `spinSpeed` 1 + 1.2 a stage, x1.2 walking, x2 attacking, 5 through a stage change, 2.5 in the intro, 0.25 staggered,
  0.3 burning out. Postures: stage 2 settled a pixel lower on its legs, leaning in, the free hand raised before it;
  stage 3 two pixels lower, leaning in hard, the free hand held out (the legs follow through `BodyLegs`).
- Every loop starts on its stage's pose, the stage changes go from the old stage's pose (gone by tick 4) into the new
  one (44-60), the stage-2/3-only attacks fade it out and back in (`stage_base`); stage-1 attacks played later start
  from rest, the attack controller's 4-tick blend and "main"'s 5 hiding the change. The 1.x "phase" clips lose the
  rings' rotation tracks, `bosslib.SPIN_WRAP` loses their entries.
- **Scene leads:** `clipLag()` 1 -> 6 (`lead.scene` in the timings files). Every scene effect is timed through
  `sceneTickOf`, so it moved with the clip: the seraph's unfurl to intro tick 21 (16 before), its stage-change burst to
  22 (17; plain 12, was 9), its dissolve to death tick 103 (98; plain 59, was 56); the herald's dawn to 18 (13), its
  staff strike to 36 (31, still inside the veterans' 40), its proclamation to 76 (71), its burst to 22 (17; plain 12),
  its first embers to 99 (94). The tests that pin them read `clipLag()`/`sceneTickOf` and pass
  (`AstralSeraphTests` intro/death, `SunHeraldTests.introFollowsTheClip...`, `SceneTimingTests.plainScenesFitTheirClips`).
- Tests: `StarsAnimTests.seraphHaloSpinsOnItsOwn`, `heraldHaloSpinsOnItsOwn` (the bones, their z axis, blend 5, lag
  6, the spin quickening in stage 3); `AnimationTests.spinningBonesAreNeverKeyed` now reads both files.
- Shots: `boss2_<boss>_blend_stagger_attack_t*` and `_blend_scene_attack_t*` (new, `Showcase.cutSequence`): the attack
  frozen mid-way, then the stagger or the stage change cutting into it, frame by frame.

### Euler (round C, item 2)

`tools/art/bosses/euler_local.py` (lane-local; moved into animkit in the P3-C fix round and deleted: `Legs.apply(continuous=)`,
`bosslib.euler_check`, `SPINS` as (clip, bone) pairs): `tracked_legs`, `check` with a model's explicit
intended spin bones, `rests`. Seraph, Leviathan: `SPIN_BONES = ()`, finish settles (no solver tracks, a no-op), the
check runs after `write()` and after the model build; their files byte-identical. Herald: its own check now goes through
`euler_local.check`, `SPIN_BONES = ()` (the staff's twirls are solved and continuous, checked like every bone).

### Quality pass: what changed, and a verdict (round C, item 5)

Sheets before and after (round scratch `p3c/SE/before/`, `p3c/SE/after/`); in-game shots from the round's showcase
runs (`shots_before/`, `shots_after/`). Timings, impacts, beats and Java's paths unchanged in every clip.

- **Seraph glide loops:** a held glide (pitched forward 14/16/19 deg on top of the stage pose, the arms and robe
  trailing), one beat a loop with a warped phase (`beat_phase`): the wings drive down and forward hard and recover
  slowly up and back, feathered, the tips a beat behind; the body lifts on the downstroke and settles on the upstroke.
  Verdict: clearly better; it now flies instead of standing in the air. The lean stays modest (it also hovers while it
  circles its target, and "fly" and "idle" alternate often).
- **Seraph dive:** a bigger rear-up (the anticipation), head first and accelerating to 82 deg by tick 12, the wings
  folded tight, bottoming out into the 70-72 deg skim, then a real pull-up: pitched back past upright (-32) with a
  braking beat of all six wings and a second smaller one. Verdict: a real dive and pull-up now; the in-between of the
  swoop (7-12) is only seen for a few frames in game.
- **Leviathan swim loops:** the vertical undulation about doubled, a surge forward and up with each wave, a roll of
  6-8 deg into each sideways swing of the front (banking with the wave), fins that drive fast and recover slowly.
  Verdict: better weight; still a calm swim (stage 3 is the strong one). Banking in its real turns (circling its
  target) would need a roll from the body's yaw rate in the renderer, a framework hook this round did not add.
- **Leviathan coil:** banks hard into the curl (its right side down toward the ring's middle, 22-26 deg), the curl
  deeper, the bank deepening on each squeeze. Verdict: reads as a turn now; from straight above the bank barely shows.
- **Herald solar_flare:** the weight goes back in the windup, the left foot steps forward and it lunges into the
  thrust, low and turned into it, then steps back. The right arm is solved so the staff's sun stays where Java starts
  the beam (`flare_check`: 1.26 px off `FLARE_SUN`). Verdict: clearly better, the move has a body behind it now.

### The Herald's walk starts sunk: an accepted exception (P3-C fix round 3)

Since the fix round's calmer walk (`7a3c14e7`), `walk`, `walk_p2` and `walk_p3` start at the passing position with the
hips `SINK` = 4.2/3.2/2.2 px under the stage's idle (the body at -4.2 in every stage, the idles at 0/-1/-2;
`sun_herald_anims.py`, `LT, SINK, BOB`). That breaks LANE-GUIDE §5's "loops start on their base pose", and the narrow
re-review of `1ead91ec` accepted it as an exception, written into LANE-GUIDE §10's Herald row and pointer:

- **Why it stays.** "main" blends 5 ticks (`animTransition()` 5), so the hips go down over those ticks instead of
  popping: it reads as the Herald settling into its stride. A walk starting on the idle's height would come back up to
  it at every passing position (a loop's first frame is its passing pose, twice a cycle) and lose the lowered stance.
- **What it costs: the blend dip.** GeckoLib lerps every channel per axis from the pose it leaves to the walk's first
  frame; halfway between the idle's straighter legs and the walk's bent ones the planted soles go into the ground. Lowest
  sole point per blend tick, from the idle's first frame (the worst of its phases):

  | Stage | blend tick 1 | 2 | 3 | 4 | worst, over the idle's phases |
  |---|---|---|---|---|---|
  | 1 | -0.66 | -0.98 | -0.97 | -0.64 | -0.49 to -0.98 |
  | 2 | -0.17 | -0.25 | -0.25 | -0.17 | -0.16 to -0.25 |
  | 3 | -0.06 | -0.09 | -0.09 | -0.06 | -0.05 to -0.09 |

  So at most 0.98 px, for about 2 ticks, in stage 1 only noticeably; the soles are back on the ground (0.00) when the
  walk itself starts. Measured with the round's scratch `p3c/fix3/herald_blend.py` (the blend done the way GeckoLib does
  it, on the anim script's clips).
- **Nothing enforces §5's loop rule in code** (`animkit.contract` checks only the attacks' stage poses), so nothing
  needed exempting: this note and LANE-GUIDE §10 are the record that it is on purpose.
