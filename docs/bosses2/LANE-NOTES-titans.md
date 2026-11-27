# Titans lane notes (Tide, Storm, Magma Titan)

Per boss: what was decided where the spec left it open, the shared files touched (and why), and the gotchas found.
The coordinator merges these in phase 3.

## Tide Titan

Stage a (mechanics, minion, texts, tests): commits `a299f51` (mechanics, minion, texts, tests), `c6ecef0`
(showcase, fixes from the shots, these notes) and `090841f` (the review traps). Stage b (the full
animation set) is still to come: `fullAnimationSet()` is false, the 1.x clips play, new attacks borrow clips (below).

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
| `undertow` | 3 | 16/40/16 | 4-16 | 220 | 9 | crash 10 | pull 36 ticks within 16, then crash radius 4 |

Combo `riptide_rush`: trident_throw → riptide_lunge → whirlpool, phase 1 (stage 2), weight 10, cooldown 360, range
6-20. No link skips its windup, so no `_chain` clips.

Single hits stay in the 1.x range (trident 8, tidal wave 9, tsunami 12): new ones are 8 (volley) and 10 (lunge,
undertow crash). Damage over time stays at or under the 1.x per-tick values (whirlpool 4 / 10 ticks): jet 3.5 / 10
ticks (1.x hit every 4 ticks, but the damage cooldown let only every third hit land: 3.5 / 12 ticks in effect), bubble
2 / 20 ticks, tide field 2 / 20 ticks.

**Minion: Brine Crawler** (`titans/BrineCrawler.java`, art `tools/art/titans/brine_crawler.py`): 28 health, 5 damage,
speed 0.28, armour 6, knockback resistance 0.4. Its claw snap takes 90 of the 300 air (`BREATH_DRAIN`), which matters in
the stage-3 tide where the eyes are under water. It never drowns and walks the bottom of the tide
(`isAffectedByFluids() = !isInWater()`, water path malus 0). Hitbox 0.95 x 0.7 (its legs reach wider): see gotchas.

### Decisions where the spec was open

- **No variant.** The spec gives the Tide Titan none (only the Frost Titan has one); `trident_throw` keeps its 1.x
  growth (three tridents from stage 2) inside the one attack.
- **The combo starts in stage 2.** All three links exist from stage 1; stage 1 keeps the plain moveset.
- **The tide (arena and rising_tide).** "The water level rises" happens at both stage changes (stage 2: 1 block, stage
  3: 2 blocks), and `rising_tide` raises it again once it has drained (`when(!hasTide())`). Radius 10 round where the
  titan stands, at the height of its feet; it stands 600 ticks (`TIDE_TICKS`). It is a pool of water sources inside a
  reef wall of dark prismarine (rule 5: not tool-convertible, not holdable). Safety, which the spec's "only into air"
  does not cover by itself:
  - flowing water is never created: water only goes into cells with a water-tight floor (or the layer below's own
    water), and every side of the pool is water-tight or reef (`planLayer`);
  - so no cell outside the pool ever has two source neighbours, which would make vanilla create a new source there,
    outside the record (this is the real risk of water edits, not the flow itself);
  - cells with something light in them (grass, a flower, a torch) become water or reef as edits and come back at the
    end; cells water could flow into but no edit may touch (a banner, natural water) shrink the pool until it closes;
  - a layer is placed in one tick or not at all (a refusal takes the layer back with `expire`);
  - a gap in the reef wall (a player breaks it, an explosion) drains the whole tide on the next tick, before water
    first moves (5 ticks after a change beside it). The hint tells players they can drain it that way.
  - Without arena edits: a steady tide field (radius 10) that slows; the attack's field also stings (2 / second). The
    stage change's field never hurts (rule 6).
- **The stage change drains first, rises later.** `summonMinions` refuses spots in liquid, so `onPhaseChange` drains a
  standing tide at once, the framework's minions come out on dry ground, and the new tide rises 2/7 into the scene
  (tick 20 of 70, 8 of 30), the second layer 6 ticks later. The 1.x drowned guards are gone (the minions replace them).
- **bubble_prison.** The bubble is `titans/TideBubble`, an `Interaction` entity (a hitbox that takes blows and draws
  nothing) with an Fx glass display for its look; its type is `noSave`. It holds one creature 0.4 blocks up for 60
  ticks; its air runs down to 0 over that time and it stings 2 every 20 ticks. A player's blow pops it (the trapped
  player's too: a blow from inside lands on the box round it), so does any projectile not of the titan's side. It pops
  when its creature dies or leaves, when the titan dies, is removed or changes stage. Its target: the titan's target if
  still in the 1.8 circle, else the nearest player there, else the nearest creature (never an armour stand).
- **undertow** adds a crash at the end (the spec only names the pull): 10 within 4 blocks, so the pull has a payoff
  and a player who fought it off is safe.
- **riptide_lunge** always spears its full 12 blocks (through the target), shorter only before a wall, a step it
  cannot climb, a drop of more than 2 blocks, missing ground, or the home leash (minus 4). Its zone shows exactly that.
- **trident_volley** flies prismarine spears (`Fx.fly`), not real tridents, so the hit and the grounding land through
  `later()` as rule 9 needs.
- **water_jet** no longer tracks its target (1.x aimed at the eyes every tick): its line is fixed as it starts, like
  the Frost Titan's breath, so the zone tells the truth.
- **tsunami: "only a jump clears it"** = feet less than 0.8 above the ground (`BossAi.heightAboveGround`, 0 in water):
  in its own tide there is no jumping over it.
- **Hiding: the pull style.** A water spout throws the hidden target up (1.05) and toward the titan (0.55) over its
  cover; under a roof (5 blocks of room needed) it teleports instead.
- **Element effects and its own minions (rule 12):** they never hit the crawlers (every loop is `enemiesIn`).
- **No-ground fallback (rule 8):** every zone has its origin at the titan's feet or the target's ground; the default
  stays. A flier gets no bubble (its circle on the ground below does not contain it).

### The three traps from the phase-2 review (checked)

- **Damage cooldown.** Every Tide hit that repeats on one target is 10 ticks or more apart: whirlpool eye 10, jet 10
  (was 4), bubble 20, tide field 20; the waves (tidal wave, tsunami, lunge) hit each target once per run.
  `whirlpoolEveryStingLands` and `waterJetEveryHitLands` count every designed hit on a player standing in it; no Tide
  test resets `invulnerableTime`.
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
| `client/Showcase.java` | `tideShots()` and its helpers, one call | stage-a showcase |
| `titans/validate.py`, `titans/build_all.py` | the crawler's entry | minion contract and build |

No change to `boss/*`, `core/*` or any other framework class. `-PwriteTimings` rewrote every timings file with LF line
endings; only `tide_titan.json` changed in content, the others were checked out again.

### Gotchas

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
  own chunk is unloaded while a player breaks the reef in a loaded chunk, the gap check does not run either.
