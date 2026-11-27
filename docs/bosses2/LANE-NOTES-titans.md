# Titans lane notes (Tide, Storm, Magma Titan)

Per boss: what was decided where the spec left it open, the shared files touched (and why), and the gotchas found.
The coordinator merges these in phase 3.

## Tide Titan

Stage a (mechanics, minion, texts, tests): commits `a299f51` (mechanics, minion, texts, tests), `c6ecef0`
(showcase, fixes from the shots, these notes), `090841f` (the review traps), `12f701f` (the quality-review fix
round, after merging `feature/bosses-2` at `42cb999` for `strike` and the frozen-water rule) and `aa4ada9` (the
re-review round: the pull model, the trident at a wall, one closure scan). Stage b (the full animation set, the scene
effects, the full showcase tour): `0cb7a4a` (the clips, the strict check, the scene effects, their tests), `fbf4b22`
(the showcase tour, these notes) and `be74009` (the blend shots start without AI, from the shots), after merging
`feature/bosses-2` at `ddcebae`; see "Stage b" below. The suite twice in a row: 320 of 320 both times. `fullAnimationSet()` is true,
every attack plays its own clip; the stage-a borrowings (below) are history.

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
| `undertow` | 3 | 16/44/16 | 4-16 | 220 | 9 | crash 10 | pull 0.09 a tick (in water 0.009) for 40 ticks (2 s) within 16, then crash radius 4 |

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
  per tick: wading or swimming 0.0196, walking on land 0.098, sprinting 0.127 (movement speed 0.02, 0.1, 0.13 times the
  0.98 input; `LivingEntity.travel` passes the raw block friction 0.6 to the input factor 0.216 / f^3, which is 1 on
  ordinary ground, while the velocity keeps 0.6 x 0.91 = 0.546). (The first fix round wrongly added the player's push
  to a velocity it kept, and claimed an escape by wading. Until the coordinator's correction after stage b this lane
  used 0.133 and 0.1725 for walking and sprinting, which made the land pulls look escapable when they were not; see
  "Pulls on land".) **These values come from vanilla's
  movement code, not from play: test players have no physics, so the tests move them by this model
  (`TideTitanTests.pulledTick`). Confirm them by hand in a real client.**
- **Pulls in the tide: a tenth of their land strength on a target in water** (`PULL_IN_WATER` 0.1). At full strength
  the tide's pulls settled near 0.44 (whirlpool) and 0.48 (undertow) blocks a tick against a wader's 0.0196: dragged
  in at once. At a tenth (0.009 a tick each, since the land values are 0.09) both settle at 0.036. Over the 2 s,
  standing still is drawn in about 1.3 blocks, wading against them about 0.5: wading slows the drag but does not
  escape it, which is accepted. The undertow's 4-block crash reaches only players who start within about 6 blocks
  (`wadingSlowsTheUndertowInTheTide`, `...WhirlpoolInTheTide`: from 7 blocks the wader ends farther out than the one
  standing, both outside the crash or the eye). "In water" is `isInWater()` or water at the feet now (test players
  never update `isInWater`).
- **Pulls on land.** The undertow and the whirlpool each draw 0.09 a tick toward the titan (the whirlpool also 0.06
  round): settled 0.108, clearly below a sprint's 0.127, so a sprinting player gets away (about 0.9 blocks over the
  2 s), a walking one (0.098) is drawn in slowly (about 0.3 blocks), standing still is drawn in about 4.2 blocks;
  "run against the pull" is true on land. History: the undertow was 0.16 (settled 0.19), then 0.12 (settled 0.144)
  and the whirlpool 0.11 (settled 0.132), which were thought escapable only because of the wrong sprint value
  (0.1725); with the real 0.127 neither could be outrun until both went to 0.09 (`sprinterEscapesTheUndertowOnLand`,
  `walkerIsDrawnInSlowlyByTheUndertowOnLand`, `sprinterEscapesTheWhirlpoolOnLand`).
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

### Stage b: the animation set

`tools/art/titans/tide_titan_anims.py` (on animkit, the structure of `frost_titan_anims.py`); `tide_titan.py` keeps
the model and shaders byte-identical, keeps the 1.x `phase` (the grounding pulse's fallback, byte-identical in the
file) and imports `clips()`. Its legs hang from the root: `animkit.rig.Legs` (no `BodyLegs`); `animTransition()` 5.

| Clip | Ticks | Stage | What it is |
|---|---|---|---|
| `idle`, `idle_p2`, `idle_p3` | 64, 48, 32 | 1, 2, 3 | upright, the trident planted beside it, slow breath and look round, the tail swaying → tense, the trident tilted forward, claws working → crouched, the trident levelled like a spear, panting, the tail lashing |
| `walk`, `walk_p2`, `walk_p3` | 24, 26, 23 | 1, 2, 3 | IK strides as the Frost Titan's; the trident carried upright beside it (its butt clear of the ground), the claw arm and the tail swinging |
| `intro` | 120 | 1 | crouched in its whirl of water, the trident held upright against it, shuddering on the swirls (6, 11); surges up at 16 (arms flung wide), risen by 40 (the veterans' end); the trident to the sky, roaring (48-76); its butt struck into the ground at 88 (the slam); glares; settles |
| `phase2` | 70 | 2 | jolted, the trident raised high in both hands, its butt struck into the ground at 14 (the surge), the trident lifted to the sky and a roar with the claw flung out, settles into the stage-2 stance |
| `phase3` | 70 | 3 | the same strike at 14 with the claw slammed down beside it, then both arms spread wide, the trident held out, a roar down at the player, settles into the crouch |
| `death` (held) | 140 | 1 | rocked, drops onto both knees (24), the trident slips and runs off as water (scaled away 34-40), kneels swaying, collapses onto its hands (80), dissolves into water: sinks and spreads flat (96-112), gone by 112 |
| `stagger` | 50 | any | rocked back a step, slumps over its trident (the butt planted before it, solved at 12 and 38), the claw on its knee, heaving, pushes back up |
| `attack.<id>` | = duration | | one per attack (below); the lead marker `[4, anchor]` in each |

| Attack | The clip |
|---|---|
| `trident_throw` | the claw points, the trident drawn back over the shoulder like a javelin, hurled at 15: it vanishes as the thrown one leaves the hand, a new one forms from water (21-27) |
| `tidal_wave` | crouched and wound round to its right, the trident trailing low; sweeps both arms out before it at 16, prongs leading, and pushes the wave on to the crest's end (27) |
| `whirlpool` | lifts the trident prongs down, plunges it into the water before it at 10, stirs two circles with both hands on it, a jolt at each sting of the eye (10, 20, 30, 40), pulls it out after 49 |
| `riptide_lunge` | crouched, the trident levelled at the hip; launches at 12 leaning far forward, the trident thrust out, the back leg trailing while the entity slides (to 17); plants and brakes |
| `trident_volley` | drops low, the trident drawn down and back, looking up; thrusts it at the sky at 15 (the spears leave from its point), holds it there to the arrival (20) |
| `water_jet` | the trident turned to point ahead at shoulder height, the claw held up under it; fires at 12 with recoil, holds the line still (it is fixed), a kick at each hit (12, 22, 32) |
| `bubble_prison` | reaches at the victim with the claw, trembling, closes it into a fist with a twist at 14 (the bubble closes) |
| `rising_tide` | raises the trident high in both hands, strikes its butt into the ground at 16 (onto `TRIDENT_BUTT`), the claw flung out; presses again at 22 (the second layer) |
| `tsunami` | sinks into its deepest crouch, arms swept back, heaves both arms over at 16 (the wall rises), drives it on with arms out before it in heavy surges to its end (63) |
| `undertow` | plants the trident before it (its butt on the ground, solved at 16 and 53) and reaches with the claw, hauls in heavy pulls while leaning back (16-55), slams the claw down at 56 (the crash) |

**What the clips and the gameplay share** (`TideTitan.exportTimings`, read by the script): the point `trident_butt`
(`TRIDENT_BUTT`, model pixels (-17, 0, -17): where the butt strikes the ground; solved there strictly, 1 unit, in the
intro, phase2, phase3 and rising_tide, and the splash comes up there); the beats of the attacks (the crest's end, the
whirlpool's stings and end, the lunge's end, the volley's arrival, the jet's hits and end, the second layer, the
tsunami's end, the undertow's crash) and of the scenes (intro swirls/surge/slam, phase2/phase3 surge, death
knees/trident/fall/dissolve).

**Scene effects, timed to the clips** (all through `sceneTickOf`, so in every mode):
- **Intro (rising from a whirl of water)**: `onIntro` stands ten slabs of blue, cyan and light-blue glass (Fx displays)
  round the crouched titan, leaning in and twisted like a vortex; they swirl a step every 3 ticks (36°), rise to full
  height over the first steps and climb a little higher on each of the clip's swirls (bubbles come up then); on
  `whirlSurge()` (the clip's 16: scene tick 22) they are flung out and up, the ones on the side it faces sideways and a
  little back (clear of the players and the card), and drain flat into the ground within 12 ticks. In the full intro
  the trident's slam (88: scene tick 94) throws up a splash and a splash ring at `TRIDENT_BUTT`; the veterans' 40-tick
  intro gets the whirl (it surges at 22) but not the slam. Without cinematic scenes there is no intro. The pieces are
  the titan's (`introWhirl`), discarded in `remove()`; the swirl and the surge run unless it was removed
  (`laterUnlessRemoved`: one killed mid-intro still surges out).
- **Stage changes (the tide visibly surges)**: the tide no longer rises at a fixed 2/7 of the scene but on the clip's
  strike, `tideSurgeTick()` = `sceneTickOf(TRANSITION, 14)`: scene tick 20 cinematic (as before), 11 plain (was 8);
  with it water and bubbles come up at the butt and a splash ring runs out (two rings, 3 ticks apart, for stage 3).
  rising_tide's impact throws the same splash. Particles only, low: no damage, no push, the title card clear.
- **Death (collapsing into water)**: `deathFx` on `DeathBeats` (worked out once as the death begins): a spray before its
  chest on the blow (clip 2), a splash at each knee (24), falling water where the trident runs off (36), a splash where
  its hands land (80), and as it dissolves (96) a ring of twelve small light-blue glass spikes rising round it and
  sinking (Fx), two splash rings, falling water and bubbles. Cinematic: scene ticks 8, 30, 42, 86, 102 of 140; plain
  (the 140-tick clip at 1.75): 5, 18, 24, 50, 59 of 80. The points come from the clip (`world_point` on the kneeling and
  collapsed poses), small and off the body until it dissolves.

**Showcase (stage b)**: `-PshowcaseOnly="(hud_)?boss2_(tide_titan|minion_brine_crawler).*"` (the full tour, guide §7;
backed up in `run/screenshots/tide_stage_b/`). Windup poses are `_windup_t<k>` (k ticks before the impact). Looked at
every shot. Found with them: **with its AI on, an idle titan was sometimes caught in a pose that is none of its clips'**
(upright, legs straight, the trident raised; in the setup shot before anything started, and once one tick into a
forced undertow, which then blended in from that pose). With the AI off until the force, the same attacks start
without a pop (undertow, tsunami), and the clips' first and last frames equal the stage idles (validate). The cause is
not found (no target, no attack, no water; it came in about half the AI-on runs); the Tide's blend sequences
(`tideSequence`) now start without AI and switch it on with the start. **Open for the coordinator**: whether an idle
boss with AI and no target can show a non-clip pose (the Frost Titan's blend run did not, in one try).

**Tests added** (TideTitanTests): `introWhirlSurgesAndClears`, `introWhirlGoesWithTheTitan`,
`deathDissolvesInStepInBothModes` (cinematic tick, plain tick, the spikes on exactly that tick, the config put back
once the death began), "no tide before the trident strikes" in `stageChangesRaiseTheTide`; the stage-change tests time
the rise with `tideSurgeTick()`. The review carry-over: `titansTridentStopsAtAWallBehindItsBubble` also asserts the
trident reached the wall's near face (x ≥ 7), so a bounce back off the bubble fails.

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
| `client/Showcase.java` (stage b) | `tideIntroShots`, `tideSceneShots`, `tideDeathShots`, `tideBlendShots`, `tideSequence`, `tideLoopShots` and the helpers `tideTitan`, `tideClose`, `tideEye`, `tideSceneSetup`, a field `tideScenesBefore`; called from `tideShots` (no new call in `build()`); `tideAttackShot` names windup poses `_windup_t<k>` | the full tour (guide §7); the Frost steps untouched (`frostSequence` is only referenced in a Javadoc) |
| `titans/validate.py` (stage b) | the Tide Titan's entry in the 2.0 form (its six loops' lengths and `phase` in `common`, no `anims`) | a converted titan's spec gives only its loops (the rest comes from the timings) |

No change to `boss/*`, `core/*` or any other framework class; the fix round uses the base's `CelestialBoss.strike`
and `ArenaEditData` frozen-water rule (merged from `feature/bosses-2`). `-PwriteTimings` rewrote every timings file
with LF line endings; only `tide_titan.json` changed in content (the undertow's ACTIVE 44), the others were checked out
again. The same in stage b (only `tide_titan.json` changed: the full set, the lead 4, the own clips, the point and the
beats). Stage b touched no animkit file; every other animation file (both families: the three other titans, both
minions, the six bosses) rebuilds byte-identical, and so do the Tide Titan's geo, texture and glowmask.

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
  player's per-tick push (wading 0.0196, walking 0.098, sprinting 0.127). Test players have no physics: move them by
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

**Stage b (animations) gotchas:**

- **A second `c.rot` (or `c.pos`) on the same bone and channel adds a second track; it does not continue the first.**
  Tracks are summed and each holds its end values outside its keys, so keying an arm up to tick 15 in one call and from
  16 in another doubles the pose everywhere. Key a channel in one call; solve the IK first (the solve skips the arm's
  own channels), then write the keys. Additive `c.f` terms (tremors, pulses) are meant to sum.
- **A held prop turns with the hand: raise the arm overhead and the trident points down.** The trident's "up" is the
  forearm's elbow side, so an arm raised by 160° turns its prongs 160° too. Don't type Euler angles for it: `aim(c,
  tick, direction, guess, arm=...)` solves the trident's turn against the hand for a direction in model space
  (`_aim_pose` does it for the stage postures).
- **The grip sits 24 px above the butt**, so a butt planted on the ground keeps the hand at hip height: a strike is
  the arm reaching down-forward with the trident turned upright against the hand. `strike()` solves the two together
  (arm reach for the butt point at the trident's turn, then the turn for an upright shaft, repeated).
- **`rk.reach` keeps near its guess**: the regularisation (in degrees) weighs as much as a few units of miss, so a guess
  50° off the answer reports a miss of 1-2 units though the target is in reach. Guess near the answer.
- **A claw on the shaft at the titan's right side crosses its chest.** The second hand on the trident (jet, rising
  tide, phase3) reached across the chest, or over the head (the jet: 6.5 units into the head mid-windup); the clipping
  check found it. The claw steadies the aim from under the shaft or is flung out instead.
- **Kneeling needs the feet back and turned over**: feet 14 units back with the sole turned up (150°) keep them above
  the ground; 60-120° (toes down) sank them 4-10 units.
- **The veterans' intro is cut at 40**: an intro effect scheduled past it would fire in the fight (the slam at scene tick
  94); `onIntro(ticks)` gets the intro's length, schedule only what fits.
