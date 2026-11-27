# Titans lane notes (Tide, Storm, Magma Titan)

Per boss: what was decided where the spec left it open, the shared files touched (and why), and the gotchas found.
The coordinator merges these in phase 3.

## Tide Titan

Stage a (mechanics, minion, texts, tests): commits `a299f51` (mechanics, minion, texts, tests), `c6ecef0`
(showcase, fixes from the shots, these notes), `090841f` (the review traps), `12f701f` (the quality-review fix
round, after merging `feature/bosses-2` at `42cb999` for `strike` and the frozen-water rule) and `aa4ada9` (the
re-review round: the pull model, the trident at a wall, one closure scan). Stage b (the full animation set) is still to come:
`fullAnimationSet()` is false, the 1.x clips play, new attacks borrow clips (below).

### Moveset

| Attack | Stages | Windows (w/a/r) | Range | Cooldown | Weight | Damage | Notes |
|---|---|---|---|---|---|---|---|
| `trident_throw` | 1-3 | 15/3/12 | 4-30 | 60 | 12 | vanilla trident (8) | three in a fan from stage 2; projectiles, no ground zone |
| `tidal_wave` | 1-3 | 16/13/12 | 0-14 | 90 | 12 | 9 | line zone 13.2 x 6, crest one 1.1-block step a tick (later()) |
| `whirlpool` | 1-3 | 10/40/14 | 0-16 | 160 | 9 | 4 every 10 ticks in the eye | reach 14 and eye 3.5 are channels |
| `riptide_lunge` | 1-3 | 12/7/16 | 4-20 | 180 | 8 | 10 | gap closer, `when(isEnemy)`; 12 blocks in 6 ticks |
| `trident_volley` | 1-3 | 15/7/12 | 0-40 | 120 | 10 | 8 + grounded | anti-air, `when(airborne)` as the flying rule waits |
| `water_jet` | 2-3 | 12/24/12 | 2-20 | 100 | 10 | 3.5 every 10 ticks | line fixed at the start, clipped at walls as drawn; a channel |
| `bubble_prison` | 2-3 | 14/4/16 | 0-18 | 260 | 8 | 2 every 20 ticks for 60 ticks | circle 1.8 under the target; `TideBubble` |
| `rising_tide` | 2-3 | 16/6/18 | 0-24 | 500 | 7 | none | `when(!hasTide())`; 1 block in stage 2, 2 in stage 3 |
| `tsunami` (ult) | 3 | 16/49/14 | 0-22 | 360 | 9 | 12 (ultimate) | band 26.4 x 21 fills with the wave; air -100 |
| `undertow` | 3 | 16/44/16 | 4-16 | 220 | 9 | crash 10 | pull 0.12 a tick (in water 0.012) for 40 ticks (2 s) within 16, then crash radius 4 |

Combo `riptide_rush`: trident_throw → riptide_lunge → whirlpool, phase 1 (stage 2), weight 10, cooldown 360, range
6-20. No link skips its windup, so no `_chain` clips.

Single hits stay in the 1.x range (trident 8, tidal wave 9, tsunami 12): new ones are 8 (volley) and 10 (lunge,
undertow crash). Damage over time stays at or under the 1.x per-tick values (whirlpool 4 / 10 ticks): jet 3.5 / 10
ticks (1.x hit every 4 ticks, but the damage cooldown let only every third hit land: 3.5 / 12 ticks in effect), bubble
2 / 20 ticks, tide field 2 / 20 ticks.

**Effective totals** (damage multiplier 1, before armour; one target standing in the zone the whole time; every hit
lands, no Tide hit repeats within 10 ticks):

| Move | Hits | Total |
|---|---|---|
| `trident_throw` | 1 trident (stage 2+: 3 in a ±12° fan, one usually hits) | 8 (fan: up to 24) |
| `tidal_wave` | once per run | 9 |
| `whirlpool` | eye: ticks 0, 10, 20, 30 of ACTIVE | 16 in the eye |
| `riptide_lunge` | once per run | 10 |
| `trident_volley` | once | 8, grounded 5 s |
| `water_jet` | ticks 0, 10, 20 of ACTIVE | 10.5 |
| `bubble_prison` | stings at 20 and 40 (it pops at 60) | 4, breath to 0 |
| `rising_tide` | none (tide field without arena edits: 2 / 20 ticks for 200) | 0 (field: up to 20) |
| `tsunami` | once per run (ultimate) | 12, air -100 |
| `undertow` | the crash, once | 10 |
| Brine Crawler | one snap per swing | 5, air -90 |

**Minion: Brine Crawler** (`titans/BrineCrawler.java`, art `tools/art/titans/brine_crawler.py`): 28 health, 5 damage,
speed 0.28, armour 6, knockback resistance 0.4, step height 1.0. Its claw snap takes 90 of the 300 air
(`BREATH_DRAIN`), which matters in the stage-3 tide where the eyes are under water. It never drowns and walks the bottom
of the tide (`isAffectedByFluids() = !isInWater()`, water path malus 0); that also turns off its jump in water, so it
steps up a whole block instead (the reef wall is a block high: at 0.6 it was penned in). Hitbox 0.95 x 0.7 (its legs
reach wider): see gotchas.

### Decisions where the spec was open

- **No variant.** The spec gives the Tide Titan none (only the Frost Titan has one); `trident_throw` keeps its 1.x
  growth (three tridents from stage 2) inside the one attack.
- **The combo starts in stage 2.** All three links exist from stage 1; stage 1 keeps the plain moveset.
- **The tide (arena and rising_tide).** "The water level rises" happens at both stage changes (stage 2: 1 block, stage
  3: 2 blocks), and `rising_tide` raises it again once it has drained (`when(!hasTide())`). Radius 10 round where the
  titan stands, at the height of its feet; it stands 600 ticks (`TIDE_TICKS`). It is a pool of water sources inside a
  reef wall of dark prismarine (rule 5: not tool-convertible, not holdable). Safety, which the spec's "only into air"
  does not cover by itself (`planLayer`, `sideTight`, `floorTight`, `tideClosed`):
  - water and reef go only into air or the plants and snow of `celestialascent:tide_washable` (short grass, fern, dead
    bush, `#minecraft:small_flowers`, the snow layer; nothing waterloggable, no block entity, no two-block half: the
    arena edit refuses a half, which would take the whole layer to the field). Not `BlockTags.REPLACEABLE` or
    `FLOWERS`: they hold water, lava, fire, light blocks, waterloggables, leaves and tall plants. Anything else in the
    way (a torch, a fence, a banner, natural water) shrinks the pool until it closes;
  - beside the water only its own water, the reef or a block **no water source can enter** (`sideTight`): vanilla
    makes a source in a cell with two source neighbours over solid ground, and every unwaterlogged waterloggable
    takes one (see the waterlogging trap in the gotchas). So a waterloggable block counts as open and not editable:
    the pool shrinks away from it;
  - under the water its own water (the second layer) or a floor **flowing water cannot enter** (`floorTight`): a
    waterloggable floor is fine (it takes no flowing water) as long as no water stands beside it, which with the source
    above would make it a source;
  - so no cell outside the pool ever has two source neighbours and no flowing water forms;
  - a layer is placed in one tick or not at all (a refusal takes the layer back with `expire`). Refused as a whole, so
    the field stands in: lava within 3 blocks (sideways, from a block below to 4 above) of its water or wall (lava could
    flow over the wall into the water: stone or cobblestone outside the record), and water that would freeze
    (`Biome.coldEnoughToSnow` at a planned cell: ice from it would outlive the tide; the base's `frozenWater` rule makes
    ice at a recorded water position restore as the titan's block, for Frost Walker in warm biomes). The plan mirrors
    the edit's cheap refusals so one refused edit does not drop the whole tide: sand above water, a stalactite under
    it, a wall block beside an unloaded chunk;
  - a wall block never goes into a creature (it would suffocate a player at head height in the stage change, rule 6,
    or kill a crawler): the pool shrinks there instead;
  - **the titan watches the whole tide, not just the reef** (`tideClosed`, each tick): every horizontal neighbour of a
    water block must still be its water, the reef or `sideTight`, every floor its water or `floorTight`; otherwise the
    whole tide drains at once. A broken reef block, a floor block dug out, a player's own wall mined, a sticky piston
    pulling a side block, a creeper: all drain it before water moves. A pool closed by existing walls (a courtyard) has
    no reef and is watched the same way; `hasTide()` is "some of its water stands". After a reload the water comes from
    the record (tagged positions that hold water), plus players' blocks waterlogged in it (found beside it);
  - the check runs at the start of each level tick (`TideWatch`, `LevelTickEvent.Pre`), not in the titan's own tick,
    because fluid ticks run before entity ticks: a fluid tick already due (the second layer was placed 5 ticks ago, any
    block change beside the water) would otherwise move water into a gap made after the titan's last tick, before its
    next one. The courtyard test caught exactly that (water in the broken wall's cell one tick later). A second check
    in the titan's tick could catch nothing earlier that still reaches the fluids before the next level tick begins, so
    it went (about 660 cells, 5 neighbours each, once a tick now); the titan's tick only finds its tide again after a
    reload;
  - the drain also takes the water out of players' blocks waterlogged in the tide (a slab put into it): their record
    is gone (a player's block wins), so the expiry leaves them waterlogged, and they would pour it out for ever. This
    is the one change outside the arena edits (it takes back the titan's own water);
  - Without arena edits: a steady tide field (radius 10) that slows; the attack's field also stings (2 / second). The
    stage change's field never hurts (rule 6).
- **The stage change drains first, rises later.** `summonMinions` refuses spots in liquid, so `onPhaseChange` drains a
  standing tide at once, the framework's minions come out on dry ground, and the new tide rises 2/7 into the scene
  (tick 20 of 70, 8 of 30), the second layer 6 ticks later. The 1.x drowned guards are gone (the minions replace them).
- **bubble_prison.** The bubble is `titans/TideBubble`, an `Interaction` entity (a hitbox that takes blows and draws
  nothing) with an Fx glass display for its look; its type is `noSave`. It holds one creature 0.4 blocks up for 60
  ticks; its air runs down to 0 over that time and it stings 2 every 20 ticks (the sting stays, by the coordinator's
  decision). A player's blow pops it (the trapped player's too: a blow from inside lands on the box round it), so does
  a projectile shot from outside it. A projectile shot from inside never pops it: a projectile's hit test
  (`AABB.clip`) finds only boxes it enters, and it starts inside this one. The titan's and its minions' projectiles fly
  through it as through air (their impact on a bubble is cancelled in `ProjectileImpactEvent`; it used to stop the
  titan's own tridents dead). The cancelled impact also drops the block the trident would have hit that tick, and the
  trident then moves its whole step (about 2.4 blocks): it went through a one-block wall right behind a bubbled
  victim. The handler clips blocks along that step and moves the trident just inside the block it meets, where it
  sticks on its next tick (`titansTridentStopsAtAWallBehindItsBubble`). The trapped creature keeps its hands
  (`interact` returns PASS: eat, drink, raise a shield), is taken out of its boat or other vehicle, and gets away when
  it is suddenly more than 4 blocks off (a
  pearl, `/tp`: the bubble pops instead of pulling it back). It pops when its creature dies or leaves, when the titan
  dies, is removed or changes stage. Its target: the titan's target if still in the 1.8 circle, else the nearest
  player there, else the nearest creature (never an armour stand).
- **undertow** adds a crash at the end (the spec only names the pull): 10 within 4 blocks, so the pull has a payoff
  and a player who fought it off is safe. The pull lasts 2 s (40 ticks, ACTIVE 44 so the crash's `later(40)` stays in
  ACTIVE).
- **How a pull moves a player (the model the pull values rest on).** The server keeps its own copy of a player's
  velocity, and only the pull and friction change it: `handleMovePlayer` never sets it, the server never hears the
  player's input. Each pulled tick the motion packet (`hurtMarked`) replaces the client's velocity with that server
  value, so the player's own push counts for that one tick only. A pull p settles at p x f/(1 - f): 4p in water
  (f 0.8), 1.2p on land (f 0.546, on the ground). A player escapes only if that settled speed is below its own push
  per tick: wading or swimming 0.0196, walking on land 0.133, sprinting 0.1725. (The first fix round wrongly added
  the player's push to a velocity it kept, and claimed an escape by wading.) **These values come from vanilla's
  movement code, not from play: test players have no physics, so the tests move them by this model
  (`TideTitanTests.pulledTick`). Confirm them by hand in a real client.**
- **Pulls in the tide: a tenth of their land strength on a target in water** (`PULL_IN_WATER` 0.1). At full strength
  the tide's pulls settled near 0.44 (whirlpool) and 0.48 (undertow) blocks a tick against a wader's 0.0196: dragged
  in at once. At a tenth they settle at 0.044 and 0.048. Over the 2 s, standing still is drawn in about 1.6 blocks
  (whirlpool) and 1.7 (undertow), wading against them about 0.8 and 0.9: wading slows the drag but does not escape
  it, which is accepted. The undertow's 4-block crash reaches only players who start within about 6 blocks
  (`wadingSlowsTheUndertowInTheTide`, `...WhirlpoolInTheTide`: from 7 blocks the wader ends farther out than the one
  standing, both outside the crash or the eye). "In water" is `isInWater()` or water at the feet now (test players
  never update `isInWater`).
- **Pulls on land.** The undertow pulls 0.12 a tick (was 0.16, settled 0.19, more than a sprint): settled 0.144, so a
  sprinting player gets away (about 1.3 blocks over the 2 s), a walking one about holds its place (0.3 drawn in),
  standing still is drawn in about 5.6 blocks; "run against the pull" is true on land. The whirlpool (0.11 in, 0.06
  round, settled 0.132 in) needed no change: sprinting gets away (about 1.8 blocks), walking holds (its spin carries a
  walker slightly outward), standing still is drawn about 5 blocks; no hint promises an escape from it
  (`sprinterEscapesTheUndertowOnLand`, `...WhirlpoolOnLand`). With the land value lowered, the undertow in the tide
  is 0.012 (a tenth of it): the figures above are for that.
- **riptide_lunge** always spears its full 12 blocks (through the target), shorter only before a wall, a step it
  cannot climb, a drop of more than 2 blocks, missing ground, or the home leash (minus 4). Its zone shows exactly that.
- **trident_volley** flies prismarine spears (`Fx.fly`), not real tridents, so the hit and the grounding land through
  `later()` as rule 9 needs.
- **water_jet** no longer tracks its target (1.x aimed at the eyes every tick): its line is fixed as it starts, like
  the Frost Titan's breath, so the zone tells the truth.
- **tsunami: "only a jump clears it"** (`clearsTheWave`): on land, off the ground with the feet 0.8 above it
  (`BossAi.heightAboveGround`). In water nobody jumps (`heightAboveGround` is 0 there), so swimming up counts: feet 0.8
  over the floor, or off the floor (0.1 or more) and surfaced (eyes above the water) or rising. Standing or wading on
  the floor never clears it, even in a one-block tide with the eyes above the surface. It hits only inside the zone it
  showed (its band ran 0.35 past the zone's end on the last steps).
  **Open for the balance pass (not changed):** in the stage-3 tide, two blocks deep, holding swim-up always clears the
  tsunami (a swimmer rises off the floor and soon surfaces), while on land it takes a jump timed to the wall. The
  ultimate is easier to dodge in its own tide than out of it.
- **A wave's hit counts once it lands** (trap 6; `strike` from the base): a hit the victim's damage cooldown swallows
  is tried again. The tidal wave tries every enemy in its zone on the stretch its crest rolled over in the last
  `RETRY_TICKS` (10) ticks (the crest passes a standing player in 1 to 3 ticks); the lunge, shorter than a cooldown,
  tries the whole way swept so far on each step. **The tsunami differs (decided here):** it retries only an enemy its
  front reached and whose hit was swallowed, for 10 ticks while it stays in the zone, whatever it does then. Trying
  the stretch behind the front would hit a player who jumped the wall when it landed a few ticks later, inside that
  stretch, and the jump would clear nothing.
- **Hiding: the pull style.** A water spout throws the hidden target up (1.05) and toward the titan (0.55) over its
  cover; under a roof (5 blocks of room needed) it teleports instead.
- **Element effects and its own minions (rule 12):** they never hit the crawlers (every loop is `enemiesIn`).
- **No-ground fallback (rule 8):** every zone has its origin at the titan's feet or the target's ground; the default
  stays. A flier gets no bubble (its circle on the ground below does not contain it).

### The three traps from the phase-2 review (checked)

- **Damage cooldown.** Every Tide hit that repeats on one target is 10 ticks or more apart: whirlpool eye 10, jet 10
  (was 4), bubble 20, tide field 20; the waves (tidal wave, tsunami, lunge) hit each target once per run, and mark it
  only once the hit landed (`strike`), retrying a swallowed one (see "A wave's hit counts once it lands").
  `whirlpoolEveryStingLands` and `waterJetEveryHitLands` count every designed hit on a player standing in it,
  `immuneVictimTakesTheTidalWaveLater` and `...TsunamiLater` give the player a stronger hit just before the wave; no
  Tide test resets `invulnerableTime`.
- **Interplay (trap 7).** The tide took the counterplay of the whirlpool, the undertow and the tsunami (the pulls
  dragged everyone in at once in water, no jump in it). Now the pulls in water are weak enough that wading against
  them slows the drag (no escape; the undertow's crash reaches only those who start close) and a swimmer clears the
  tsunami (decisions above; the swim-up being easier than a jump is open for the balance pass).
- **Zones from owner-less callbacks.** The only zones made in `laterUnlessDead` are the stage change's tide field,
  and the attack's tide field is made on its impact: both are `Hazard`s, steady, so no early end discards them.
  `arenaChangesOffFallsBack` cuts rising_tide just after its impact and checks the field stays and stings.
- **Fliers and hoverers.** Every Tide move but the volley and the tridents (real projectiles, any height) is a ground
  move by design (the tsunami even spares the airborne). Fliers at any height (creative-style flight counts at once),
  gliders and anything 6+ blocks up for 3 s meet `trident_volley` (range 40 including height, then `groundTarget`):
  `flierMeetsTheVolley` (8 up) and `lowHovererMeetsTheVolley` (3 up).

### Showcase (stage a)

`-PshowcaseOnly="boss2_(tide_titan|minion_brine_crawler).*"` (`Showcase.tideShots`): every attack 2 ticks before its
impact (zones), on its impact (`_impact`) and after it (`_t<k>`), the arena (`_arena_before/phase2/phase3/during/after`,
on sandstone with a grass patch, a poppy and a torch), the stage change at eye height, and the crawler (close-up,
group, spawn, swing tell and impact, death, night). Backed up in `run/screenshots/tide_stage_a/`. Fixed from the shots:
a trident from the previous shot killed the next shot's armour stand (setups now clear tridents and items:
`tideStage`), the tide's disc had a lone cell at each of its four points (now radius r + 1/2), the tsunami had no
visible wall (blue glass spikes along its front now), the volley's spears started inside the titan's shoulder.

The review fix round added `tideWaterShots`: `_tide_fence` (a fence row, a slab, a fence on a one-block step and a
torch inside the stage-3 tide's reach: the pool shrinks away from each, its reef closes round them), `_tide_fence_close`
(the stepped fence), `_tide_fence_row`, and `_whirlpool_tide_t12`, `_undertow_tide_t18` (the pulls over the risen
tide); the arena shots now show the pool shrinking round the torch. Backed up in `run/screenshots/tide_review_fix/`.

### Borrowed clips (stage a)

| Attack | Plays | Why |
|---|---|---|
| `riptide_lunge` | `attack.water_jet` | trident levelled forward at tick 12 = its impact |
| `trident_volley` | `attack.trident_throw` | the throw lands at tick 15 = its impact |
| `bubble_prison` | `attack.water_jet` | points the trident at the target |
| `rising_tide` | `phase` | trident raised to the sky (the 1.x stage-change clip) |
| `undertow` | `attack.whirlpool` | arms circling, drawing in |
| `tsunami` | `attack.tidal_wave` | as in 1.x |

The 1.x clips' impact ticks were kept as the new windups (trident 15, wave 16, jet 12), so they still line up.

### Shared files touched

| File | Change | Why |
|---|---|---|
| `titans/Titans.java` | appended `BRINE_CRAWLER` (+ attributes) and `TIDE_BUBBLE` | the minion and the bubble entity |
| `client/ContentClient.java` | appended two renderers | `MinionRenderer` for the crawler, `NoopRenderer` for the bubble |
| `datagen/EntityLootGen.java` | one empty loot line | the crawler (monsters need a table) |
| `datagen/LangGen.java`, `LangGenDe.java` | only `tideTitan()` | crawler and bubble names, six hints |
| `test/GuideTests.java` | one line in `shownMinionsMatchTheBosses` | names the Tide Titan's minion |
| `client/Showcase.java` | `tideShots()` and its helpers (`tideWaterShots` in the fix round), one call | stage-a showcase |
| `titans/validate.py`, `titans/build_all.py` | the crawler's entry | minion contract and build |
| `datagen/BlockTagGen.java` | the `celestialascent:tide_washable` tag (key `TideTitan.WASHABLE`), next to `arena_protected`; generated `data/celestialascent/tags/block/tide_washable.json` | what the tide may wash over |

No change to `boss/*`, `core/*` or any other framework class; the fix round uses the base's `CelestialBoss.strike`
and `ArenaEditData` frozen-water rule (merged from `feature/bosses-2`). `-PwriteTimings` rewrote every timings file
with LF line endings; only `tide_titan.json` changed in content (the undertow's ACTIVE 44), the others were checked out
again.

### Gotchas

- **The waterlogging trap (water edits, every lane).** "Flowing water cannot enter a waterloggable block" is true, and
  it is not enough. Vanilla `FlowingFluid#getNewLiquid` makes a water SOURCE in a cell with two or more source
  neighbours over solid ground, and `SimpleWaterloggedBlock#canPlaceLiquid(..., Fluids.WATER)` is true for every
  unwaterlogged waterloggable: fences, walls, slabs, stairs, panes, bars, chains, lanterns, ladders, signs, rails,
  trapdoors, scaffolding, candles, leaves, glow lichen, light blocks, chests, campfires. Beside two of a boss's water
  sources they are waterlogged within 5 ticks; the drain takes the sources, and the waterlogged block pours water for
  ever, outside the record. Test a side with `canPlaceLiquid(null, level, pos, state, Fluids.WATER)` (a source), a
  floor with `Fluids.FLOWING_WATER` plus "no water beside it". A player's slab put into the boss's water is the same
  trap from the other side: unwaterlog it at the drain.
- **The server never hears a player's input** (every lane with a pull or push over time). Its copy of a player's
  velocity changes only by the pushes and friction, and each push with `hurtMarked` overwrites the client's velocity:
  a player's own movement counts one tick per tick, so a per-tick pull settles at pull x f/(1 - f) against the
  player's per-tick push (wading 0.0196, walking 0.133, sprinting 0.1725). Test players have no physics: move them by
  that model in the test (`TideTitanTests.pulledTick`), never by adding their push to a velocity they keep, and
  confirm the values in a real client.
- **Fluid ticks run before entity ticks.** A check in the boss's `tick` sees a change one tick late, and a fluid tick
  already due (5 ticks after any placement or block update beside the water) moves water first. Watch fluid edits at
  `LevelTickEvent.Pre` instead (`TideTitan.TideWatch`).
- **The GameTest frame puts barrier walls round each test** (one block outside the template, every height up to its
  top; with `skyAccess` false a ceiling too). A tide or wall planned past the floor's edge meets barriers (solid), not
  air: the Tide pool's rim beyond the floor is barrier, its reef stands only where its round edge cuts the floor's
  corners. Put what must stand in the reef's way there.
- **Test players never update `isInWater()`** (their entity tick is the light `ServerPlayer.tick`; no `baseTick`, no
  physics): read water from the world at the feet when the code must know. They do count down `invulnerableTime`.
- **Players far past a test's floor are in unloaded chunks**: `getEntitiesOfClass` does not find them, so a hit there
  silently misses (the old tsunami-end test passed for that reason). Force the chunks (`setChunkForced`) for the test
  and release them in the test and in `@AfterBatch`.
- **`sed -i` in Git Bash on Windows rewrote every line ending** of a Java file once (for a mutation check): copy the file
  aside and copy it back rather than trusting `sed -i` to keep LF.
- **A `later(k)` from `onImpact` runs after the attack has counted that tick** (the Scheduler runs at the end of the
  server tick, the boss has advanced its attack tick by then). A delayed part at `later(k)` needs `active(k + 2)` at
  least (a wave of n steps, the last at `later(n - 1)`: `active(n + 1)`), or it lands in RECOVERY. The lunge's last
  step moved the titan in its recovery until ACTIVE was padded; the volley's arrival needed it too.
- **`canBreatheUnderwater` is final in NeoForge**: override `canDrownInFluidType(FluidType)`.
- **`isAffectedByFluids() == false` also turns off jumping** (LivingEntity.aiStep jumps only for entities affected by
  fluids): return `!isInWater()` so a boss or minion walks the bottom of water but still jumps on land.
- **A minion wider than 1 block paths as a 2x2 mob** (`WalkNodeEvaluator`: `floor(width + 1)`) and its path ends short
  of the target, out of melee reach: the crawler swung at nothing until its hitbox went from 1.1 to 0.95.
- **Below the GameTest floor is air**: a fluid set into the floor leaks down and spreads under it (put stone under it).
- **Gap closer tests**: with a short gap closer the titan's own pick can start it before the arrows (its global
  cooldown is over by tick 40), leaving it on cooldown when the rule asks: the ward rises. Keep the titan busy with a
  test attack while the arrows land; then the rule starts the gap closer when it is free (it forgets the ranged damage
  as it does, which the test checks). `FrostTitanTests.rangedCheeseBringsTheGrasp` passes by luck of its long grasp.
- **Interaction entities have private size setters**: a subclass sets them through `readAdditionalSaveData` with
  `width`/`height`.
- **A titan's thrown tridents outlive it** if they are only cleaned up by `laterUnlessDead` (it does not run for a dead or
  removed titan; a trident with pickup disallowed then lies 60 s): the Tide Titan keeps them and discards them in
  `remove()`.
- **The stage change's minions bite the test player.** In a test with a stage change and a survival player, the minions
  that arrive attack the player; each bite starts the player's 10-tick damage cooldown, which then swallows a smaller
  hit of the boss (a hazard's 2-damage pulse). `TideTitanTests.arenaChangesOffFallsBack` failed about 1 run in 3 for
  this until it discards the crawlers as they come. `FrostTitanTests.arenaChangesOffFallsBack` has the same exposure
  (its Frost Shardlings): it failed once here ("the player on a frost line was hurt"); not changed (not this lane's
  file), for the coordinator.
- **Not covered (rare):** the tide drains by its timed edits in the level's tick; if a chunk the tide spans is unloaded
  at that moment, that part ends as the chunk loads, and the loaded part's water beside it can flow for a while (it
  dries up when the rest drains). With a player near the titan every chunk within 10 blocks is loaded. If the titan's
  own chunk is unloaded while a player breaks the reef in a loaded chunk, the closure check does not run either (an
  unloaded titan is removed, so `TideWatch` drops it too). A player's slab waterlogged in the tide while the tide
  expires with the titan unloaded keeps its water (the titan unwaterlogs only at a drain it sees). A block change
  during the level tick's block ticks (a side block of sand falling away) can meet a fluid tick due in the same tick,
  before `TideWatch`: not covered.
