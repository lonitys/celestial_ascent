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
| `undertow` | 3 | 16/44/16 | 4-16 | 220 | 9 | crash 10 | pull 0.09 a tick (in water 0.009; phase 3: `SafePush.sprintablePull` of it) for 40 ticks (2 s) within 16, then crash radius 4 |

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
- **Pulls in the tide: a tenth of their land strength on a target in water** (`PULL_IN_WATER` 0.1; replaced in phase 3:
  the whirlpool goes through `SafePush.walkablePull`, the undertow through `SafePush.sprintablePull`, see PHASE3.md
  under "Tide"). At full strength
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
  Since B1: `TSUNAMI_JUMP` 0.4 (was 0.8) and the crest's whole pass decides, so a held jump clears at every phase, as
  swimming up does; see BALANCE.md Task 26.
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
| `walk`, `walk_p2`, `walk_p3` | 16, 19, 23 | 1, 2, 3 | IK strides as the Frost Titan's (cycle and stride from its ground speed and size, `rig.stride`; the feet rolling on their soles); the trident carried upright beside it (its butt clear of the ground), the claw arm and the tail swinging |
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
**Rechecked after the base's rest-pose fix (4478724, merged at `b097148`), still open:** with the workaround dropped
(`tideSceneSetup(p, phase, true, true)`, no `NoAI:0b` merge) the Tide's blend shots were run twice with
`anim_check`. `[AnimCheck] PASS` both times (4820 and 4830 frames), but the Tide still showed the rest pose (upright, legs
straight, the trident raised) with its AI on: run 1 in `blend_start_setup` and `_t1` (it then blended into the undertow
from that pose by `_t4`), run 2 in `blend_start_t1` and `_t2` (the setup frame right); `blend_end` and
`blend_stagger` were right in both. So the workaround stays (not committed); the run-2 frames are in
`run/screenshots/tide_ai_on_recheck/`.
**Resolved (base follow-up, 480a2da):** it was never the rest pose. The look goals (LookAtPlayerGoal, RandomLookAround)
turn an idle titan with its AI on to the camera player now and then, and as an attack starts its body turns to where
its head looks within a tick (`tickHeadTurn`, 40 degrees a tick; run 2: body 166 to 142 degrees at `_t1`, head-on to
the camera). Seen head-on, idle_p3 (knees bent 68 degrees toward the viewer, the trident held forward) reads as
upright with the trident raised. Logged frame by frame in runs that showed it: "main" ran idle_p3 and the attack
controller blended into the undertow, 17 of 26 bones keyed, the right arm at the idle's rotation; a NoAI titan running
idle_p3 head-on looks the same, the real rest pose (main forced to stop) differs. `anim_check` passed because it only
watched its own steps; it now watches the whole run and fails on a real rest pose (base 489d4b9). `tideSequence` keeps
the AI on and turns the titan back to its stand as the frames freeze (`tideFaceStand`, both sides), so every frame is
seen from one angle: 3 runs of the blend shots with `anim_check`, no FAIL line, the undertow blending in from idle_p3.

**Tests added** (TideTitanTests): `introWhirlSurgesAndClears`, `introWhirlGoesWithTheTitan`,
`deathDissolvesInStepInBothModes` (cinematic tick, plain tick, the spikes on exactly that tick, the config put back
once the death began), "no tide before the trident strikes" in `stageChangesRaiseTheTide`; the stage-change tests time
the rise with `tideSurgeTick()`. The review carry-over: `titansTridentStopsAtAWallBehindItsBubble` also asserts the
trident reached the wall's near face (x ≥ 7), so a bounce back off the bubble fails.

**The trident's long way round (fixed in the Magma Titan's stage-b fix round, the one change to this file then).**
GeckoLib interpolates each Euler angle on its own, so two keys of a solved turn that lie on far triples of nearby
rotations swing the trident the long way: the coordinator's scan found `attack.trident_throw` (clip ticks 16 to 17:
247 degrees where 113 do; the trident is invisible then, but its whole windup spun 247 degrees in 3 ticks) and
`attack.tidal_wave` (11 to 12, the sweep at the impact: 260 where 100 do). `near(v, prev)` in the anim script picks,
among ±360 per angle and the other branch (x+180, 180-y, z+180), the triple nearest the key before; the two clips'
solved turns go through it (`back` from rest: the windup now turns 113 degrees the other way; `lead` from `trail`: the
sweep 100 degrees, and its recovery to rest a 169-degree turn about x, was 191). Only those two clips' trident channels
changed; the scan finds nothing in the Tide, Storm or Magma file. Measured on GeckoLib's per-angle lerp (the turn
the trident really makes between the two keys): the sweep at the impact 292 degrees to 108 (shortest 99), its
recovery 194 to 171, the throw's windup 254 to 114. Re-shot (`boss2_tide_titan_(trident_throw|tidal_wave).*`, backed up
in `run/screenshots/titans_review_b/`): the held poses are the same rotations as before (only the way between them
changed), looked at. Kept local: a shared animkit helper comes from another lane in phase 3 (see "Open for phase 3" for
why it was not applied to the other solved trident turns).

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

### Effects (stage c)

Every move draws real geometry (Fx 2.0, LANE-GUIDE §3.10) instead of particle clouds and glass displays; particles are
left as accents (a few droplets at a wave's foot, bubbles in the whirlpool's eye). Its ambient drips (vanilla's `DRIPPING_WATER`, hanging round its body as loose pixels) are gone: `ambientParticle()` is null, and its accent is real water (fix round). An
attack's effects go in `runFx`: `cutFx` in every `onEnd` stops them when the attack is cut short
(`attackEndedEarly()`, as the Stars lane's: a stagger, a scene, its target lost, another forced) and leaves them to run out after a normal end (a wave breaks in the
recovery, the whirlpool closes). Sheets on the tide lie on its water (`waterTop`: a ground point lifted to the top of the
water standing on it), never under it, where the real water would hide them.

| Move | What it draws |
|---|---|
| `tidal_wave` | a real wave (`tidalWaveSpec`): from the line's second step to its end, as wide as the zone (half width 3), `WAVE_HEIGHT` 3.2 over the water it starts on, travelling the moving zone's path in the zone's life (11 ticks: its foot is the zone's fill front), breaking at the line's end in the recovery |
| `whirlpool` | `Fx2.whirlpool` radius 14 (its reach; in a standing tide only as wide as the water inside the reef wall), its eye `inner(3.5)`, the eye that stings; drawn from the windup (it opens as the zone fills), closing 8 ticks into the recovery; no spout (the titan stands in the eye) |
| `riptide_lunge` | a stream of water along the lunge at hip height, its head going with the titan (`tube`, 4 x `LUNGE_TICKS` ticks: the head takes the 6 ticks of the lunge), 0.22 widening to 0.45 behind it |
| `trident_volley` | a thin water trail behind each prismarine spear (its head flies with the spear, stopped 2 ticks after the arrival) |
| `water_jet` | a stream of water arcing (`JET_ARC` 0.8) from the trident's point (ahead at shoulder height, as the clip holds it) to a block over the line's end, 0.42 widening to 0.8; it leaves as long before the impact as its head takes to land (`jetLead`, 8) so it lands as the hits begin, holds through them, its tail follows in the recovery; a splash pool where it lands and a splash ring there every 6 ticks |
| `bubble_prison` | the bubble is a whole sphere of water (`dome` with `SPHERE`) round the box that holds its creature, stopped the moment it pops (`TideBubble.dome`); the old glass display is gone |
| `rising_tide` | the risen tide's surface: an animated pool on its water, as wide as the water reaches inside the reef wall (the nearest wall block of its layer bounds the disc, so it never laps over the wall), its foam lapping at the wall, for `TIDE_SURFACE_TICKS` (60) as the water comes in (the second layer's takes over the first's); a burst of water straight up where the trident's butt strikes and a ring of churned water racing out (`surgeRing`, `surgeSheet`; the second layer its own); the drain stops the surface, and so does the start of the tsunami, the undertow or the whirlpool |
| `tsunami` | the wall of water (`tsunamiSpec`): as wide as its zone (half width 10.5), `TSUNAMI_HEIGHT` 6.5 over the water it starts on, pre-rolled (`TSUNAMI_PREROLL` 36: started in the windup, its path 19.8 blocks longer behind the titan) so its foot reaches the titan on the impact with its face standing, then travels the zone's 26.4 blocks in its 48 ticks, breaking at the zone's end |
| `undertow` | `UNDERTOW_WAVES` (5) low waves (half width 4, 1.9 high) rolling in from the rim of its reach over the pull's 40 ticks, curling as they close in and breaking together round the titan on the crash; the crash a churned ring of water over its circle |
| stage change | its own `stageBurst` (the framework's dust ring is not used): a ring of churned water racing out from just outside its body; the stage-3 change starts the **sea storm** (`seaStorm`: rain round the fight, radius 32, 16 high, `STORM_DENSITY` 0.5 so the titan reads through it at night, moving with the titan and renewed before it ends, see the fix round) |
| intro | a vortex of water round the crouched titan (a spinning funnel, counter-clockwise); on the surge it is gone and `WHIRL_ARCS` (8) arcs of water fly off it (tubes arcing to the ground, away from the side it faces) with a ring of water; the slam's burst and ring as at the stage changes |
| death | water splashing out round each knee, the trident running off as a stream pouring to the ground, a splash where its hands land, and on the dissolve its body slumping into a mound of water that bursts (a dome), spreading as a sheet of water (`DEATH_POOL` 4.6, 46 ticks) that drains away, its edge racing out ahead |
| hiding | the spout is a jet of water shooting up under the target |

**Hits from the shapes.** The waves' hit fronts are the guide's recipe now (the hand-rolled crest steps and the
tsunami's band are gone): `Fx2Hits.waveSweepBox` + `waveHits` on the very spec drawn, inside the zone's outline
(`insideFlat`: the zone's own `contains` stops a few blocks up). A tall wave reaches a player on a pillar under its crest
(the old band stopped 2.5 blocks up); a player over the drawn crest is not hit; nothing past the zone's end. The damage,
the push, the retries (the tidal wave tries what its foot swept in the last `RETRY_TICKS`; the tsunami retries only an
enemy its front reached whose hit was swallowed), "only a jump clears the tsunami" (`clearsTheWave`, on top of
`waveHits`) and the hazard/blow classes are unchanged. Every wave hit reads the spec as sent (`handle.spec()`, see the
fix round). The jet hits whoever its water reaches now: in its zone and within its drawn radius plus `JET_SPRAY` (1.4)
of the tube between its tail and head (`Fx2Hits.tubeHits`, new and additive: the exact segment-to-box distance along
the tube's path, in 8 pieces with their own radii, its arc followed); that covers the zone at head height near the
trident, so nobody in the zone is spared while the jet stands; a stopped jet hits nobody.

**Tests** (`TideFxTests`, 12): the tidal wave rolls and stops when cut, and breaks after a finished attack; its hit
follows the crest of the wave as sent (1-block pillar hit, 6-block pillar not, a block past the line's end not, the hit's
spec the handle's); the tsunami reaches a player on a 3-block pillar and spares the flier, its pre-rolled wave as wide as
its zone, its foot on the titan on the impact, hit as sent; the jet is an arcing tube that has landed at the first hit
and hits, stops with a cut, and hits nobody once stopped (`stoppedJetHitsNobody`); the whirlpool opens with its windup and stops when cut; the bubble is a sphere that stops as it pops; the tide's
surface lies on its water and goes with the drain, the sea storm stands, both reach a late joiner part run; the death
leaves no effect; the stage change has its own burst and the storm; the tsunami's drawn crest builds into a wall over a
player's head. `TideTitanTests`: the intro vortex surges and clears, goes with the titan; the death's sheet of water
spreads on the dissolve's tick in both scene modes and nothing is left after.

**Budget** (first pass; the four-player real mixes are in the fix round below; `Fx2PaintTests.bossStageThreeMixesHoldAtHigh`, estimates at high): the tsunami 8.4 high
(6.5 over the stage-3 tide's 1.9 of water) 38.4k, the rain 12.7k, a bubble 6.7k: "Tide" 58k of 70k; "Tide whirlpool"
(the whirlpool 23.8k as the risen tide's surface, at most 27.1k, settles, in the rain) 64k; "Tide undertow" (five waves
8.8k each, the crash ring 7.4k, the rain) 64k. All hold at high (lowering starts over 77k). The risen tide's surface
lasts 60 ticks for that reason: kept for the tide's 600 ticks it put the tsunami's mix at 84k.

**The head-on wave** (the known gap: seen exactly head on the curl showed only as a shading band). A new painter,
`client/fx/WaveLipPainter` (water waves, the full form, details nested like the spray's), draws what shows the overhang
from in front: the **lip's curtain**, strands of falling water (the flowing-water sprite, streaming down as the atlas
animates it, white foam pouring over their top) hanging from the lip's tip in front of the hollow under it, spanning
along the crest so they face a head-on camera, opaque along their middles and fading to their sides so that,
overlapping, they blend into one veil, bending forward as they fall, growing from a spill on the steep crest (phase 1)
to the pitched lip's falling veil (2.5) and gone as the lip lands; and **spray thrown forward**, big soft puffs flung out
ahead off the pitching lip toward whoever it rolls at. Its strands and puffs are pure functions of the wave's own drawn
cross-section, so no hit or golden value moved (the crest's `waveCrestTop` goldens in `Fx2Tests` are unchanged); it adds
520 vertices to the tsunami's estimate (19 strands of 6 quads, 16 puffs). The first try (the rain veil's streaks, half
its width per strand) was nearly invisible (that sprite is mostly clear) and its strands' cut sides showed as panels.
Head on, the tsunami reads as a wall building up out of the arena (to about t 30), then as a curling wall: the lip's
band over the hollow, white water pouring down its face in columns (`boss2_tide_titan_fx_tsunami_eye_t32`, `_t38`).

**Fix round (the stage-c review).**
- **Hit with the spec as sent.** The waves were hit with the local spec (seed 0) while `BossFx.start` sent a copy with a
  random seed; the crest varies along it by the seed (about a quarter of its height either way), so the hit's crest and
  the drawn one could differ by up to ~45 % (3 blocks on the tsunami). Both waves now hit with `handle.spec()`
  (`drawn(handle, spec)`); the jet already read its handle. Tests: `tidalWaveHitsFollowItsCrest` (pillars of 1 and 6
  blocks, true for any seed; the hit's spec equals the handle's), `tsunamiReachesAPlayerOnAPillar` (the same, and its foot
  on the titan on the impact).
- **The pre-rolled tsunami.** A wave curls by how far along its path it has come, so head on the tsunami was a mound
  until about t 32 while a player mid-zone was hit at t 24. Its path now begins `TSUNAMI_PREROLL` (36) ticks of travel
  (19.8 blocks) behind the titan and it is started in the windup with `fxStartedAgo` (36 less the windup and a tick), so
  its foot reaches the titan on the impact; its hits read `waveHits(drawn, k0 + t0, k0 + t1)` with `k0` its age at the
  impact. Its foot crosses the zone at the same speed on the same ticks (the zone's fill front), the face stands steep at
  the impact (88 % of its height) and curls from about t 18 (phi 1 at 0.65 of its path); no golden moved. It appears 9.4
  blocks behind the titan as a 2.6-block swell as the windup begins (behind the titan, as its arms heave). The tidal
  wave (11 ticks) curls at t 7 and was left as it was.
- **The real mixes at four players** (`TitansFxMixTests`: the titan's own running effects, the stage-3 change and then
  rising tide, tsunami, bubble, undertow, rising tide, whirlpool, jet, tidal wave; at high, medium and low, each within
  that quality's budget; at most the effects shown of the clients' 64): worst 67.3k high (the undertow: five waves, its crash, the storm; 46.8k medium, 30.7k low), the rising tide 60.6k, the stage-3 change 59.0k, the tsunami 54.4k, the whirlpool 42.0k; at most 9 effects. What brought them down: the
  risen tide's surface settles (`settleTide`) as the tsunami, the undertow or the whirlpool starts; one surge ring a
  surge (the stage-3 rise threw two, 16.6k for the wider one); the stage change keeps no ring of its own past the card
  (the risen tide and its surface outlast the scene: that is what is seen as the card goes). The hand-written entries in
  `bossStageThreeMixesHoldAtHigh` are updated too (the pre-rolled tsunami, the storm of 32).
- **The storm round the fight.** It was centred on `home()` while the titan roams up to the leash (48), so a camera at
  the fight stood near its edge, where its haze slices sort against a wave quad by quad (blocky patches,
  `tsunami_eye_t24`). It now stands round the titan (radius 32, the guide's most), is re-centred (already full,
  `fxStartedAgo`) once the titan is 10 from its middle, and is renewed 40 ticks before its end with the old one fading out
  over the new (it never thins every 1200 ticks); density 0.5 so the titan reads at night. The per-slice sorting itself
  is the renderer's (not this lane's). `seaStormFollowsTheFight`: centred on the titan, kept 5 blocks off, moved (a new
  storm, already full, the old one stopped) at 11.4.
- **Ambient accents**: every 24 ticks outside scenes (not for a titan without AI: the showcase's and the tests' stand-ins)
  water drips off its body (a thin stream to the ground and a splash ring), `dripAccent`. `dripsBetweenItsMoves`: a
  stream and a splash every 24 ticks, from its body down onto the ground, none once it has no AI. The showcase's
  `boss2_tide_titan_fx_accent(_2)` freeze 6 ticks into its next drip (it starts on its life's ticks, so a plain wait
  missed it).
- **Looks**: the whirlpool in a standing tide is drawn only as wide as the water inside the reef wall (its zone shows the
  pull's reach past it; the review's ground ring from 10 to 14 was left out: a ring pool costs its disc, 14 blocks
  about 37k); the jet arcs 0.8 over its line (a stream thrown, not a pipe) with a splash ring where it lands every 6
  ticks. After the merge the jet and the riptide take T2's TURBULENT tube flag (bit 12).
- **The jet's hit and timing.** `tubeHits(spec, t, box, margin)` now reads the drawn radius per piece plus a margin: the
  jet's `JET_SPRAY` 1.4 (with the drawn 0.42 at the trident it reaches 1.8 there, where the axis stands 2.9 over the
  zone's start: a player at the zone's side has the head 1.73 from it, so the zone is hit up to head height while the
  jet stands, as it shows). A stopped jet draws no water and hits nobody (`stoppedJetHitsNobody`). Its lead is worked out
  from its spec (`jetLead`: `Fx2Hits.tubeExtendTicks`), checked to land at the first hit with the tail still at the
  trident on the last. `tubeHits`' goldens are in `Fx2Tests.hitFrontsAreUnchanged`.
- **`attackEndedEarly()`**: copied verbatim from the Stars lane (`CelestialBoss`, same place) and used by `cutFx`.

**Known limits.**
- The tsunami's wall is drawn 6.5 high but a timed jump still clears it (the move's design, kept); the drawn wave says
  "jump the foot", the hit is the foot.
- A wave rolling out of the tide onto dry ground keeps its foot at the ground of its start (a straight path): where the
  arena floor drops away it floats over it; a sheet's part under real water is hidden by it (the start of a wave in the
  tide rises out of the water, by design).
- The risen tide's surface is a disc over the tide's radius; where the tide's water is shaped round obstacles the disc
  does not follow it.
- The whirlpool has no spout (the titan stands in its eye).
- Seen from outside the sea storm (past 32 blocks from the fight), its haze slices and a sheet behind them sort quad by
  quad (both are big translucent quads in one sorted layer), which shows as rectangular patches on a wave's face; inside
  the rain there are no slices.
- The tsunami pops in as a low swell behind the titan as its windup begins (a pre-rolled effect has no fade-in).
- After a reload the tide's water stands without its surface and the storm comes back on its next 20-tick check
  (effects are never saved).

### Effects polish pass (after the four lanes' merge)

LANE-GUIDE §3.10, "Added in the polish pass", for the shared primitives. For the Tide Titan:
- **The jet and the riptide throw spray** (second round, look B3: `SprayPainter.jetDetails`: white-water streaks along
  them, a mist skin peeling off, droplets falling, spray off the head, a crown of spray where they land; the jet's mix
  28.2k, the Tide's worst cases unchanged).
- **The jet and the riptide churn** (`Fx2.TURBULENT`; looks only, the jet's `tubeHits` reads the tube's own radius):
  the jet keeps its 0.8 arc and splash ring; the riptide bows 0.35 over its line (`LUNGE_ARC`) and splashes down where
  the lunge ends (a ring of churned water, 16 ticks). Shots: `water_jet_side_t4`, `water_jet_eye_t10`,
  `riptide_lunge_t3`, `riptide_lunge_t8` (new).
- **The stage burst lasts**: as the burst's ring and the surge's have gone, a swell races out from the titan 17 blocks
  over 64 ticks (`BURST_SWELL`, `BURST_SWELL_AFTER` 44: from late in the scene to 40 ticks past its 70, a `SPREAD` ring:
  its band's cost). Started earlier (16) it put the stage change over the low budget with four players
  (`tideStageThreeHolds`). The small rings stay on the square grid (on the ring grid they cost more at low quality).
- **The pre-rolled tsunami fades in** over its first 6 ticks on each client (`Fx2.FADE_IN`, second round: the fade-in is
  opt-in), instead of popping in behind the titan as a swell; so does a re-centred sea storm.
- **The sea storm by day**: rain's streaks darker and fuller and its curtain denser by day (shared, `VolumePainter`).
- Budget (`TitansFxMixTests`, four players): see LANE-GUIDE §3.10's table.

## Storm Titan

Stage a (mechanics, minion, texts, tests): commits `6dbafcb` (mechanics, Storm Wisp, texts, tests), `4916524` (the
showcase steps), `49b8818` (fixes from the shots: the chain outlives its target, the eye's wall seen closing in),
`2920cd6` (the eye's pull carries players a block into the eye) and the notes commit, after merging `feature/bosses-2`
at `5940715` (SafePush) and at `b097148` (SafePush entity-aware and stricter, the `/tick freeze` rest-pose fix).
`fullAnimationSet()` stays false: the 1.x clips play, the new attacks borrow (below). StormTitanTests: 35 tests; the
full suite 364 of 364.

Review fix round (stage a): `43ac2f7` (code and tests) and the notes commit, after merging `feature/bosses-2` at
`ffa7984` (`BossAttack.persists()`, `Telegraph.moving()`). StormTitanTests: 44 tests; the full suite 382 of 382, three
runs in a row. What changed is folded into the sections below and summed up in "Review fix round" at the end.

Stage b (the full animation set, the scene effects, the full showcase tour): `4a18b40` (the stage-a re-review items),
`191e60f` (the clips, the spinning parts, the strict check, the scene effects, their tests), `375a650` (the tour, fixes
from the shots, these notes) and the rods tests' hold-in-place commit, after merging `feature/bosses-2` at `5dee194`
(75c887f, the stage thresholds). `fullAnimationSet()` is true, every attack plays its own clip; the stage-a borrowings
(below) are history. StormTitanTests: 52 tests; the full suite 389 of 389, three runs in a row. See "Stage b" and
"Stage-a re-review items" below.

### Moveset

| Attack | Stages | Windows (w/a/r) | Range | Cooldown | Weight | Damage | Notes |
|---|---|---|---|---|---|---|---|
| `lightning_call` | 1-3 | 25/3/12 | 0-30 | 90 | 13 | 15 | circle 1.6 under every player within 30, and 3 + 2 per stage round the target |
| `wind_gust` | 1-3 | 14/4/12 | 0-12 | 70 | 11 | 6 + throw | cone 35° x 13 fixed at the start; throw 2.6 along it, 0.7 up (1.x), through `SafePush.of` |
| `thunder_clap` | 1-3 | 16/3/11 | 0-6 | 80 | 12 | 14 + throw | circle 6 round it (1.x: 5.5 plus the victim's width); throw 1.6 out, Nausea 4 s |
| `thunder_spear` | 1-3 | 14/10/12 | 4-24 | 100 | 10 | 12 | circle 3 at the target's ground; the spear flies 8 ticks (`SPEAR_FLIGHT`) and bursts |
| `sky_bolt` | 1-3 | 25/3/12 | 0-40 | 100 | 10 | 12 + grounded | anti-air, `when(airborne)` as the flying rule waits; only the target |
| `storm_dash` | 2-3 | 11/7/14 | 6-24 | 90 | 10 | 13 | gap closer, `when(isEnemy)`; to the target and 2 past it, at most 18, in 6 ticks |
| `chain_lightning` | 2-3 | 16/47/12 | 0-16 | 160 | 9 | 10 a link | up to 4 links, each within 8 blocks of the last, a leap every 15 ticks (`CHAIN_HOP`) |
| `static_field` | 2-3 | 25/3/14 | 0-20 | 240 | 9 | 3 every 20 ticks | 4 circles of 2.5 for 200 ticks (`Hazard`); persists |
| `tempest` (ult) | 3 | 12/70/14 | 0-20 | 360 | 9 | 11 (ultimate) + Slowness II 2 s | the 1.x ring (3 + 0.25 a tick, two gaps of ±0.45 rad drifting 0.035 a tick) inside a ring zone; persists; `when(!staticFieldStands())` |
| `eye_of_storm` | 3 | 15/50/14 | 0-16 | 260 | 9 | 11 | wall 16 → 4 at 0.25 a tick, the calm eye 4; pull 0.07 a tick toward the eye; persists; `when(!staticFieldStands())` |

Combo `storm_surge`: storm_dash → thunder_clap → chain_lightning, phase 1 (stage 2), weight 10, cooldown 360, range
6-20 (the spec's combo). No link skips its windup, so no `_chain` clips.

From stage 2, beside the attacks: the sky strikes near every player within 24 every 50 ticks (circle 1.3, a steady
warning 20 ticks, 9), and the lightning rods (below) strike every 120 ticks (circle 3 round each rod, a steady warning
20 ticks, 9).

Single hits stay in the 1.x range (wind gust 6 to lightning call 15): new ones are 10 (chain), 11 (eye wall), 12
(spear, sky bolt). Damage over time: the Storm Titan had none in 1.x; the static field's 3 every 20 ticks follows the
Tide's order (2 every 20).

**Effective totals** (damage multiplier 1, before armour; one target standing in the zone the whole time; every hit
lands, none repeats within 10 ticks):

| Move | Hits | Total |
|---|---|---|
| `lightning_call` | once a run (overlapping circles: still once) | 15 |
| `wind_gust` | once | 6, thrown |
| `thunder_clap` | once | 14, thrown, Nausea 4 s |
| `thunder_spear` | once, at the burst | 12 |
| `sky_bolt` | once | 12, grounded 5 s |
| `storm_dash` | once a run (retried on the later steps if the cooldown swallowed it) | 13 |
| `chain_lightning` | once per creature | 10 (each player reached) |
| `static_field` | 9 pulses (20 .. 180) in one circle | 27 |
| `tempest` | once a run (retried while on the ring) | 11 (ultimate), Slowness II 2 s |
| `eye_of_storm` | once a run (retried while on the wall) | 11 |
| a rod's strike | every 120 ticks within 3 blocks of a rod | 9 each |
| a sky strike | every 50 ticks, a 1.3 circle near each player | 9 each |
| Storm Wisp | one zap per swing | 4, Mining Fatigue 3 s |

**Minion: Storm Wisp** (`titans/StormWisp.java`, art `tools/art/titans/storm_wisp.py`): 20 health, 4 damage, speed
0.15 and flying speed 0.15, armour 0; hitbox 0.7 x 0.9. A flying spark: a slate heart with the titan's bolt for a core
in a knot of its storm cloud, a horned head with one burning eye, little slate arms in copper bracers, two charged
slivers at its shoulders and a vortex tail (validate wants `vortex` for a legless model). It flies as the allay does
(`FlyingMoveControl` hovering in place, `FlyingPathNavigation`, a `travel` that uses its own speed; its random stroll
is a flier's), takes no fall damage, and lightning does not hurt it. Its zap numbs: Mining Fatigue I for 3 s
(`NUMB_TICKS`), which slows a player breaking the rods (slows, does not stop: trap 7). Its five clips (`idle`, `fly`,
`attack` with the hit on tick 9, `spawn`, `death`), sheets looked at: `preview/storm_wisp_*.png`.

### Decisions where the spec was open

- **chain_lightning, "players or minions".** Read as: the bolt leaps on to the nearest creature it has not reached
  within 8 blocks (3D) of the last link: an enemy (players and mobs, no armour stands) standing on the ground, or one
  of the titan's own Storm Wisps. A wisp carries the chain on (the bolt arcs to it) and is not hurt; killing the wisps
  shortens the chains, spreading out (more than 8 blocks apart) stops them. Each player link shows its circle (1.5)
  as the bolt leaves the last link, 15 ticks before the leap (`CHAIN_HOP`; 10 in the first draft left too little
  time to react and walk 1.5 blocks): step out of it. The chain leaps on from the circle even
  if its player stepped out. A link in the air (its ground circle does not hold it) is skipped. **The leaps outlive
  the attack** once the first link has struck: the framework ends an attack whose target is lost (dead), which drops
  its `later()` parts, so a first link that killed its target ended the chain for everyone beyond it (found in the
  showcase with pigs). The leaps run through `laterUnlessDead` with steady circles (trap 2) and break in a scene
  (`chainGoesOnWhenItsTargetDies`).
- **static_field.** One circle under each player within 24 (on ground), the rest 3 to 10 blocks round the target, none
  overlapping; 4 at most. The fields go at a stage change (the scene deals no damage).
- **eye_of_storm, "pulls players toward the centre while a ring of lightning closes in".** The centre is the calm eye
  (4 blocks round where the titan stood): no wall inside it. The wall closes from 16 to the eye's rim in 48 ticks and
  hits once whoever it passes; the storm draws everyone in it toward the eye, until a block inside its rim
  (`EYE_PULL_INSIDE`: stopping at the rim left a carried player where the wall's last stretch still reached). The
  windup's zone shows the whole storm (a ring from the eye to 16.8); in ACTIVE a moving ring zone (`Telegraph.moving()`,
  full strength, no fade) over the stretch the wall sweeps in the next 3 ticks moves inward, re-made every 3 ticks
  with a life of 4 (`WALL_ZONE_TICKS + 1`), so one step is drawn on every tick (one disc for the whole storm hid the
  wall in the shots; steady 3-tick zones never got past ~15 % opacity, review fix), and the wall's hits lie inside the
  step shown (`eyeWallShowsAsAMovingSweep`). Counterplay: get into the eye (the pull helps; walking in from up to
  about 12.5 blocks beats the wall during ACTIVE, more with the 15-tick windup), or out of the storm during the windup.
  Standing still in the outer ring is hit (from 10 blocks the pull draws a stander only 0.084 a tick against the wall's
  0.25); inside about 8 blocks the pull alone carries a stander into the eye in time. The eye puts everyone next to the titan, in reach of its clap.
  Pull numbers (trap 10): 0.07 a tick settles at 0.084 on land, below a walk's 0.098 and a sprint's 0.127, so walking
  out against it holds; in water a tenth (as the Tide's). The pull checks the ground a block ahead (trap 12). Hint: "get
  into the calm eye, or out of the storm".
- **thunder_spear.** A fixed 8-tick flight (a faster spear for a farther target), so ACTIVE (10) covers the burst; the
  circle is shown from the start to the burst.
- **sky_bolt** strikes the flier itself (a visual bolt at its position) and only it (trap 8), if it is still within 40
  and in sight at the impact; the warning goes to the target alone (action bar), as the Tide's volley. A flier that
  obeyed (coordinator decision): one no longer in the air at the impact (not gliding, not flying, not more than 6
  blocks above the ground: `stillAirborne`) is not hit, but grounded all the same; the bolt still shows. The check is
  not `airborne`'s third test (the flying rule's time aloft): the rule sets that to 0 as it starts the bolt, so a
  high target would always count as landed (`skyBoltSparesAFlierThatLanded`).
- **Hiding:** the default teleport, with a bolt where it left and where it lands ("it rides the lightning"); no
  arena edit (it is no titan that smashes walls).
- **The lightning rods (arena).** Two stacked vanilla lightning rods each (`Blocks.LIGHTNING_ROD`, facing up; no
  block entity, not tool-convertible in 1.21.1, not enderman-holdable), as fight-long edits tagged `storm_rods`, six in
  a ring 7 blocks round where the titan stands as stage 2 begins (60° apart from a random start, nudged up to 2 blocks
  and 0.24 rad to find room, at least 3 apart). Only into air or `celestialascent:tide_washable` (short grass, ferns,
  small flowers, a snow layer: "the original blocks under them are restored"), with no fluid, never into a creature, not
  next to the titan's body. They grow from the stage-change clip's call on, one every 3 ticks (stage b: `callTick()`; stage a: 4 + 3k ticks into the TRANSITION), each with a visual bolt on it (no damage: rule
  6), with the hint "Lightning rods rise! Break them before they strike." Only stage 2 grows rods. They strike every
  120 ticks from the end of the scene: a steady warning circle (3) for 20 ticks, then a bolt just above the tip and 9
  to everyone in the circle. "Broken rods are not restored": a rod stands while both its blocks do; a rod with a block
  broken falls (its other block is restored at once) and strikes no more, also when it was broken in the 9 ticks since
  the rods were last read from the record (both blocks are checked at the strike). The cycle runs from `passiveTick`
  on saved game time (`RodNextStrike`, trap 5); a cycle strikes nothing whose warning falls in the tempest, the eye, a
  scene, or right after a reload (no warning shown), nor when a storm move began after its warning or its warning is
  older than 22 ticks (`ROD_WARN + 2`). Every stage change drops a pending warning and starts the cycle a whole 120
  ticks after its scene: a warning shown just before the stage-3 change used to strike as the scene ended, its circles
  50 ticks gone (`rodWarningBeforeAStageChangeStrikesNothing`).
- **Without arena edits** (or where a rod is refused): a storm point at its spot strikes as the rod would (same circle,
  warning, damage) for 5 strikes (30 s), then fades; storm points cannot be broken, so they do not last the fight.
  Saved (`StormPoints`, `StormPointStrikes`). A spot without ground gets nothing.
- **Lightning that changes nothing.** The 1.x bolts were already `setVisualOnly(true)`: no fire, no damage of their
  own, no charged creeper, no pig turned piglin, no villager turned witch, no mooshroom turned. But a visual bolt still
  powers a lightning rod and cleans weathering copper where it strikes (see the gotchas). A powered rod gives redstone
  power to every neighbour: the titan's own rods, struck every 6 s, would fire a player's door, piston, dispenser or
  TNT beside them, outside the arena record. So `lightningAt` never strikes weathering copper or any lightning rod, its
  own included: such a bolt is put 0.01 above the block (`BOLT_LIFT`), strikes the air over it and looks the same (up
  to 4 blocks up, else no bolt). The rods' own strikes and growth bolts are put there directly. Thunderstorms send real
  bolts, and lightning rods draw them from 128 blocks round: `StormTitan.RodGuard` makes a bolt that joins the level
  on one of the titan's rods visual and lifts it 0.01 above the rod. It decides by the arena record (a `storm_rods`
  edit standing at the strike position, `ArenaEditData.standingTag`), so it also holds while the titan's chunk is
  unloaded and a rod's is not; no static set of live titans any more (`rodStrikesPowerNothingAndSkipABrokenRod`: a
  redstone lamp beside a tip stays dark through a titan strike and a real bolt).
- **The weather (coordinator decision).** The stage change's thunderstorm (1.x: 6000 ticks, `STORM_TICKS`) only where
  `doWeatherCycle` is on: with it off the storm's time never runs down, so it lasted for ever (monsters by day, real
  lightning starting fires and charging creepers). The first storm saves the weather before it (clear, rain and thunder
  times; raining, thundering) in the titan's NBT (`WeatherBefore`); it comes back when the fight ends: the titan's
  death (in `die`, once the death is real) or a removal that is no unload (a discard); a chunk unload keeps the storm
  and the save, and the fight resumes. A later stage change does not save the storm as the weather before. Two Storm
  Titans fighting at once in one level would each save what they found: the second one's "before" is the first one's
  storm (not handled). The GameTest server and the showcase run with the cycle off: no storm there now
  (`noStormWithoutAWeatherCycle`, `weatherComesBackAfterTheFight`). Since stage b only while its storm still runs: the
  game time it began is saved (`StormStart`), and a storm over (`STORM_TICKS` passed) or changed (no more thunder) is
  left alone, the saved weather dropped (`staleWeatherIsNotRestored`, `changedWeatherIsKept`).
- **Throws** (gust, clap, spear burst, dash) set their velocity through `SafePush.of` (trap 12); since the base's
  d0a9ad9 that follows the victim and is stricter, so some come out shorter near edges.
- **The sky's strikes and the rods wait** while the tempest or the eye runs (trap 7: they would take the gaps' and the
  eye's safety), checked when they warn and again when they strike (a storm move that began during a warning: no
  strike, `skyStrikeHoldsDuringTheEye`). eye_of_storm and the tempest wait for the static fields to go (a field in the
  calm eye or a gap; `stormMovesWaitForTheStaticFields`).
- **Persisting moves (trap 13, rule 20):** tempest, static_field and eye_of_storm are `.persists()`: none of them reads
  the target after `onStart` (the centre and spots are kept in fields), so a first death in a group no longer ends
  them for everyone (`tempestOutlivesItsTarget`). The others are targeted and keep the default; chain_lightning too
  (its leaps already outlive the attack through `laterUnlessDead`).
- **Element effects and its own minions (rule 12):** they never hit the wisps (every hit loop is `enemiesIn`); the
  chain only relays through them.
- **No-ground fallback (rule 8):** spots without ground are left out (lightning_call's extra bolts, the static fields,
  the rods); the spear's and the chain's circles fall back to the target's own height.
- **storm_dash** became a fixed line through the target (the 1.x set a velocity: momentum, no zone), as the Tide's
  lunge: to the target and 2 past it, shorter before a wall, a step, a drop or the home leash.

### The traps from the phase-2 review (checked)

- **1 (damage cooldown).** Hits that repeat on one target are 20 ticks apart or more (static field 20, sky strikes 50,
  rods 120); the dash, the tempest and the eye mark a target only once its hit landed (`strike`) and retry while it is
  still in reach; the chain hits each creature once. `staticFieldEveryPulseLandsAndOutlivesItsAttack` counts all 9
  pulses on a standing player; no Storm test resets `invulnerableTime`. Not covered: a sky strike and a rod strike (both
  9) that land within 10 ticks of each other on one player; the second is swallowed (ambient, rare).
- **2 (zones from owner-less callbacks).** The sky strikes' and the rods' warnings are made in `passiveTick` (owned by
  whatever attack runs): steady zones. The static fields are `Hazard`s (steady). The chain's later links are made inside
  `later()` and hit through `later()`: both go together when the attack is cut. Tested: the static field cut after its
  impact keeps pulsing.
- **3 (hoverers)** `flierMeetsTheSkyBolt` (8 up), `lowHovererMeetsTheSkyBolt` (3 up, creative-style flight).
- **4** No damage scaling mechanic.
- **5 (saved state)** The rods' cycle, the storm points and the weather before the storm are saved;
  `rodStrikesSurviveAReload`, `weatherComesBackAfterTheFight` (a reload mid-fight).
- **6 (zone = hit test)** Every hit is gated on the zone it showed (the cone, the circles, the dash's swept line inside
  its zone, the tempest's and the eye's band inside their ring zones); the sky bolt is a single-target hit.
- **7 (interplay)** Above: the eye and the tempest wait for the static fields; the sky and the rods wait for the tempest
  and the eye, at the warning and at the strike; the wisps' numbing slows rod-breaking without stopping it.
- **8 (air hits)** The sky bolt hits only its target: `flierMeetsTheSkyBolt` has a ground player under the flier.
- **9** No water.
- **10 (push and pull)** The eye's pull, with the corrected player pushes (walk 0.098, sprint 0.127): settled 0.084;
  `eyeIsCalmAndOnlyItsWallHits` moves the players by the server-velocity model (`pulledTick`): from 10 blocks the walker
  in is spared and the stander hit, from 7 the stander is carried into the eye unhurt. To be confirmed by hand.
- **11 (unload)** Nothing it spawns outlives it: bolts and Fx displays are short-lived (the displays are dropped on
  load), the rods are arena edits, the storm points and the weather before the storm live in its NBT; `RodGuard` reads
  the arena record, so the rods stay safe while the titan is unloaded.
- **12 (void)** The throws through `SafePush.of`, the pull checks ground a block ahead
  (`windGustNeverThrowsIntoTheVoid`, `eyePullNeverDragsIntoTheVoid`), the dash measures its own ground.
- **13 (persists)** tempest, static_field, eye_of_storm (above); `tempestOutlivesItsTarget`.

### Showcase (stage a)

`-PshowcaseOnly="boss2_(storm_titan|minion_storm_wisp).*"` (`Showcase.stormShots`): every attack 2 ticks before its
impact (zones), on its impact (`_impact`, at a player's eye height) and after it (`_t<k>`): the bolts, the gust, the
spear in flight and its burst, the dash, the chain leaping between three pigs, the static fields' pulse, the tempest's
ring, the eye's closing wall; the arena (`_arena_before/phase2/phase3/during/after`, on polished deepslate with a grass
patch, short grass, a poppy and a torch: the rods grow in a ring at stage 2, `_during` shows their warning circles
through the `strikeRodsIn` hook, `_after` matches `_before`), the stage change at eye height (`_stage2`, the rods
growing with their bolts), and the Storm Wisp (close-up, three beside the titan, spawn, zap tell and impact, death,
night). Backed up in `run/screenshots/storm_stage_a/`. Looked at every shot. Found and fixed with them: the chain
stopped when its first link killed its target (above); one disc for the whole eye of the storm hid its wall (now a
moving ring zone); the arena's `_during` came before the rods' warning; the wisp's spawn shot showed the scene before
it (the stage's fills keep the server busy: a setup step first) and its death shot came before the burst. Seen and
left: the tempest's gaps show only in its spark ring and its bolts (no zone can draw a ring with gaps; the zone shows
the whole sweep, as the Tide's tsunami band does); the 1.x clips' snaps lag the impact by the legacy blend (stage b).

Fix round: `-PshowcaseOnly="boss2_storm_titan_(eye_of_storm|chain_lightning|sky_bolt|arena|stage).*|anim_check.*"`,
backed up in `run/screenshots/storm_stage_a_fix/` (33 shots, every one looked at). The eye's wall now reads at full
strength: `_eye_of_storm_t10` (the ring near 13.5 blocks out; in stage a no ring showed) and `_t30` (near 8.5). The
chain's wide frames are `_t1`, `_t16`, `_t31`, a tick after each leap, each with the next pig's circle. The sky bolt,
the arena (`_after` matches `_before`) and the stage change look as before (the bolts lifted 0.01 look the same; the
showcase runs without a weather cycle, so no storm). `[AnimCheck] PASS: 6768 frames watched`.

### Borrowed clips (stage a)

| Attack | Plays | Why |
|---|---|---|
| `thunder_spear` | `attack.wind_gust` | both arms thrust forward on tick 14 = its impact |
| `sky_bolt` | `attack.lightning_call` | arms raised to the sky, the snap on 25 = its impact |
| `chain_lightning` | `attack.thunder_clap` | the clap on 16 = its impact (the combo plays this clip twice in a row) |
| `static_field` | `attack.lightning_call` | the snap on 25 = its impact |
| `eye_of_storm` | `phase` | arms flung wide, the vortex swelling on 15 = its impact (the 1.x stage-change clip) |
| `tempest` | `attack.lightning_call` | as in 1.x |

The 1.x impact ticks were kept as the windups: lightning_call 25 (its bolts came 25 ticks after the start), wind_gust
14, thunder_clap 16, storm_dash 11 (the clip's lunge; 1.x launched on 6), tempest 12 (its ring started on 12).

### Stage b: the animation set

`tools/art/titans/storm_titan_anims.py` (on animkit, the structure of `tide_titan_anims.py`); `storm_titan.py` keeps the
model and shaders byte-identical (geo, texture and glowmask rebuild unchanged), keeps the 1.x `phase` (the grounding
pulse's fallback, byte-identical in the file) and the 1.x clips as unexported reference, and imports `clips()`. No legs:
no IK for feet; the body hovers (its `position`), the vortex hangs from it.

**The postures: blend 5, the spinning parts in the renderer (the coordinator asked for a decision).** The 1.x set keyed
the vortex rings' spin in whole turns per clip, which is why the titan had `animTransition()` 0: a blend would have spun
them back the long way. With 0, as for the Astral Seraph, every clip must start and end on one pose, so the stages could
differ only in motion and grown-in parts (`LANE-NOTES-stars.md`, "One base pose for every stage"); and even then the
"attack" controller's 4-tick blend-in would still unwind the rings' angle (up to several turns) in 4 ticks, and every
cut between "main" clips would jump them. So the rings and the two shoulder shards now **spin in the renderer**: a new
hook `CelestialBoss.spinningBones()` (bone, degrees a tick) and `spinSpeed(moving)`, applied by
`client.HeadLookModel` after the animations, per entity on its own time (frozen with the game), the speed eased in.
No clip keys them (`AnimationTests.spinningBonesAreNeverKeyed` reads the animation file of every boss with spinning bones), so no blend can touch them, they turn on
unbroken through every clip, blend, scene and stagger, and **"main" blends 5 ticks** like the titans with legs:
`clipLag()` 6, a posture per stage (below), stage-1 attacks played in stage 3 blend in from the stage-3 hover and back,
as the Tide's do. The rings turn 7, -12, 17 and -24 degrees a tick (each the other way round, faster toward the tip),
the shards +-2.5; ×1.35 in stage 2, ×1.7 in stage 3, ×1.3 while moving, ×0.45 staggered, 1.8 while dying. The other
blend-0 bosses (Seraph, Herald, Void) could do the same with their halos; not changed here (not this lane's).

| Clip | Ticks | Stage | What it is |
|---|---|---|---|
| `idle`, `idle_p2`, `idle_p3` | 60, 48, 32 | 1, 2, 3 | the hover: calm and upright, a slow bob and breath, a slow look round, arms loose → risen 2, leaning in, fists raised before it, clenching → risen 4, hunched over the storm, arms spread wide and forward, trembling with charge, panting, the vortex wide |
| `walk`, `walk_p2`, `walk_p3` | 32, 28, 24 | 1, 2, 3 | the glide: leaning into its way, the vortex swept back under it, the arms swinging against each other, a bob each half stride; each on its stage's posture |
| `intro` | 120 | 1 | asleep in a knot of its storm (hunched low, arms wrapped round itself, head bowed, the vortex drawn in); struck at 12 (a jolt), bursts up at 16, arms flung wide, risen by 38 (the veterans' cut at 40); gathers the storm with both arms raised (44-80), claps its hands over its head at 84; glares; settles |
| `phase2` | 70 | 2 | jolted, curls in gathering the charge, thrusts both arms to the sky at 14 (the call: the rods rise), roars, settles into the stage-2 posture by 60 |
| `phase3` | 70 | 3 | the same curl, arms up by its sides at 14 (the call: bolts round it), spread wide roaring down at the challenger, settles hunched over the storm |
| `death` (held) | 140 | 1 | rocked, reels, convulses as lightning arcs out of it (24), sinks and slumps as its vortex gutters (to 72), rears up arms to the sky as the last bolt strikes it (80), blows apart at 96: the rings flung out and down, arms and head thrown off, gone by 112 |
| `stagger` | 50 | any | knocked back, slumps low, folded forward, head hanging, arms dangling, the vortex small and lopsided, sputtering; heaves; rises back into its hover |
| `attack.<id>` | = duration | | one per attack (below); the lead marker `[4, anchor]` in each |

| Attack | The clip |
|---|---|
| `lightning_call` | rises, both arms lifted to the sky and spread, the vortex swelling, trembling as the storm gathers; drags them down and out before it at 25 (the bolts fall) |
| `wind_gust` | arms drawn back and wide, chest swelled, leaning back; thrusts both palms forward at 14, roaring the wind out, leaning into it |
| `thunder_clap` | rises, arms spread wide (T), crackling; claps its hands before its chest at 16 (solved: the hands meet), drops with the blow, shaking |
| `thunder_spear` | the right arm drawn back over the shoulder, the left pointing at the target; hurls at 14, the right fist on `SPEAR_HAND` (where the spear leaves), follows through, watches it to the burst (22) |
| `sky_bolt` | looks up, the left arm pointing at the flier, the right drawn down and back crackling; thrusts the right fist up at 25, both arms raised, arched back |
| `storm_dash` | coils back leaning away, the vortex swung forward; lunges at 11 pitched far forward, the right fist leading, the left swept back, the vortex stretched and streaming behind through the slide (to 16); rears up to brake |
| `chain_lightning` | the right hand drawn back by its shoulder, crackling; thrusts it out at 16 (on `CHAIN_HAND`, where the bolt leaves), holds it out, the hand jolting at each leap (16, 31, 46, 61) as the trunk follows the chain round |
| `static_field` | rises, arms spread low, palms down, crackling, the vortex swelling; slams both palms down at 25 (the fields spark into being), dropping with them |
| `tempest` | curls into itself; bursts open at 12, arms flung up and wide; rides the storm with arms outstretched, the trunk sweeping round, a jolt at each volley of bolts (every 6), to the ring's end (81) |
| `eye_of_storm` | arms raised high and wide gathering the storm; sweeps them out wide at 15 (the wall at the storm's edge), then draws them slowly in, clawing, leaning over the eye, until its hands meet before it as the wall reaches the eye (62) |

**What the clips and the gameplay share** (`StormTitan.exportTimings`, read by the script): the points `spear_hand`
(`SPEAR_HAND`, model pixels (-13.5, 64.5, -28): the right fist at the throw's release, where `throwSpear` lets the spear
fly from, through `modelPoint`) and `chain_hand` (`CHAIN_HAND`, (-12, 46.5, -31.5): where the first link's bolt leaves);
the clips put the fist there within 1 unit in their finished pose (`aimed`: the shrug moves the shoulder after the IK
solve, so the clip is built, measured and built again with the miss taken off; a miss over 1 fails the build). The
beats: the spear's burst (22), the dash's end (16), the chain's leaps (16, 31, 46, 61), the tempest's ring end (81), the
eye's wall end (62); intro strike/wake/clap (12, 16, 84), phase2/phase3 call (14), death arcs/last/burst (24, 80, 96).

**Scene effects, timed to the clips** (all through `sceneTickOf`, so in every mode):
- **Intro (out of a knot of storm)**: `onIntro`: a bolt strikes the hunched titan on the clip's strike (scene tick 18),
  its cloud flies apart on the wake (22: ten puffs of white and light grey concrete powder, Fx displays, flung out to
  its sides and behind it, never toward the players and the card), and in the full intro four bolts strike round it at
  its sides and behind it on the clap (90). The veterans' 40-tick intro gets the strike and the wake, not the clap.
  Through `laterUnlessRemoved`. Without cinematic scenes there is no intro.
- **Stage changes (it calls the lightning down)**: the rods (stage 2) and the ring of harmless bolts (stage 3) no longer
  start at a fixed 4 ticks but on the clip's call, `callTick()` = `sceneTickOf(TRANSITION, 14)`: scene tick 20
  cinematic, 11 plain, then one every 3 ticks (`ROD_GROW_EVERY`). No damage, no push (rule 6).
- **Death (struck once more, it blows apart)**: `deathFx` on `DeathBeats` (worked out once as the death begins): sparks
  off its chest on the blow (clip 2), three bolts into the ground beside and behind it as lightning arcs out of it (24),
  a last bolt striking it (80), and as it blows apart (96) ten puffs of its cloud flung out, a burst of sparks.
  Cinematic: scene ticks 8, 30, 86, 102 of 140; plain (the 140-tick clip at 1.75): 6, 18, 50, 59 of 80. Small and off the
  body until it scatters; the bolts are its own lightning (the one white flash it is allowed).

**Effects for stage c to replace (Fx 2.0)** — stage b kept the attacks' visuals as they were (the brief):
- every vanilla visual bolt (`lightningAt`): lightning_call, the spear's burst, sky_bolt, the tempest's and the eye's
  bolts every 6 ticks, the sky strikes, the rods' strikes and growth bolts, the stage-3 bolt ring, the hiding
  teleport's bolts, and stage b's intro strike and clap and the death's arcs and last bolt → branching bolts
  (white-blue);
- chain_lightning's display rods (`Fx.bolt`) → arcs link to link;
- wind_gust's cloud and gust particle cones → wind streaks;
- thunder_clap's spark and cloud particle rings → a shock ring of dust and flash;
- the tempest's spark ring and the eye's spark and cloud ring → bolts along the ring, the eye's rotating cloud-wall
  funnel closing with its moving zone;
- the static fields' spark pulses, the dash's spark trail, the ambient sparks → crackle and arcs;
- the stage 2-3 thunderstorm (only with the weather cycle on: none in the showcase or the GameTests) → the storm-cloud
  ceiling and the rain volume, always;
- the intro's and the death's concrete-powder puffs → storm-cloud volume and cloud debris.

**Showcase (stage b)**: `-PshowcaseOnly="(hud_)?boss2_(storm_titan|minion_storm_wisp).*|anim_check.*"` (the full tour,
guide §7; backed up in `run/screenshots/storm_stage_b/`, the retakes in `run/screenshots/storm_stage_b_retake/`), after
merging `feature/bosses-2` at 75c887f. `[AnimCheck] PASS: 6773 frames watched`. Shots: `hud_boss2_storm_titan_intro`
and `_de` (card "Voice of the Thunderhead" / "Stimme der Gewitterfront"), `_intro_t4..t100`; every attack's zone shot,
`_impact`, a windup pose `_windup_t<k>` and for the long ones a pose after the impact `_pose_t<k>`, the wide frames
`_t<k>`; `_phase2_t6/14/22/40`, `_phase3_t6/14/24/40`, `_stage2`, `_stage3` (and `_end`); `_stagger[_t4/26/42]`;
`_death_1/2/3` (clip 25 the arcs, 81 the last bolt, 100 blown apart) and `_plain`; `_blend_start_t0..6` and
`_blend_end_t96..102` (the tempest from idle_p3 and back), `_blend_stagger_t0..7`; `_idles`, `_idle_p1/2/3`,
`_walk_p1/2/3` (+ `_2`); `_antiair`; the arena; the minion. Looked at every shot (setups too). Found and fixed with
them:
- the scene camera (`stormClose`) at chest height put the titan behind the title card (intro, stage changes, deaths):
  it now looks down from 5 blocks up at the titan's feet, so the titan stands above the card (retaken);
- `_storm_dash_pose_t9` showed empty floor (the dash had carried the titan out of the eye camera): that pose has a
  camera at the dash's end (retaken);
- `_idles` had stage 3 on the left (looking south, +x is on the left): reordered, closer (retaken); `_minion` closer.
Seen and left: the blend frames show no pop: the tempest starts from idle_p3's hunch and its end hands back to it, the
stagger blend from idle; the stagger frames are tinted red by the hit (the stagger comes from a hit). The tempest's and
the eye's arm poses read wide and open in game; the sheets' "clipping" of the shoulder rods into the chest at full
spread is the pauldron passing over the chest box (as the Frost Titan's and the Seraph's shoulders).

Clipping (`python tools/art/animkit/check.py storm_titan --stage N`): the upper arms sink 2-7 units into the chest box
at the shoulders in the raised and crossed poses (the pauldron and the shoulder's thunderhead pass over the chest and the
mane; the 1.x "phase" clip shows 7.4 there too), and stage 3's thunder plates (15 units long, jutting off the
shoulders) touch the halo and the head in some poses; nothing else past the 1.0 threshold. The model has no feet
(`feet` empty) and floats.

**Tests added** (StormTitanTests): `spinningPartsSpinOnTheirOwn` (was `spinningPartsAreNeverKeyed`; the file check moved to `AnimationTests`, see "Storm polish" below; the six spinning bones, the scene
lag is 6), `introStrikesWakesAndClapsOnTheClip` (the strike's one bolt, the puffs, the clap's four bolts, each on its
tick, a tick of slack for the scheduler), `deathStrikesInStepPlain` (was `...InBothModes`; cinematic ticks; plain: the arcs' three bolts,
the last bolt and the puffs on exactly their ticks), `rodsRiseOnTheCall` (no rod before the call, one every 3 ticks);
the rods' tests wait for the rods at `START + 45` (the call moved them from scene tick 4 to 20).

### Shared files touched

| File | Change | Why |
|---|---|---|
| `titans/Titans.java` | appended `STORM_WISP` (+ attributes) | the minion |
| `client/ContentClient.java` | appended one renderer | `MinionRenderer` for the wisp |
| `datagen/EntityLootGen.java` | one empty loot line | the wisp |
| `datagen/LangGen.java`, `LangGenDe.java` | only `stormTitan()` | the wisp's name, six hints |
| `test/GuideTests.java` | one line in `shownMinionsMatchTheBosses` | names the Storm Titan's minion |
| `client/Showcase.java` | `stormShots()` and its helpers, one call in `build()` | stage-a showcase |
| `titans/validate.py` | the wisp's entry; `"fly"` added to `LOOPING` | a flying minion's move loop must loop |
| `titans/build_all.py` | the wisp in `MINIONS` | build |
| `tools/art/timings/storm_titan.json` | rewritten (`-PwriteTimings`) | the new windows; the other files were checked out again (line endings only) |
| `boss/ArenaEditData.java` (fix round) | added `standingTag(level, pos)`, read only | `RodGuard` decides by the arena record, also while the titan is unloaded |
| `client/Showcase.java` (fix round) | the chain's wide frames `_t11`/`_t21` became `_t16`/`_t31` | a tick after each leap with `CHAIN_HOP` 15 |
| `boss/ArenaEditData.java` (re-review) | `standingTag` returns null in an unloaded chunk | it must not load or read a chunk that is not there |
| `boss/CelestialBoss.java` (stage b) | added the record `SpinningBone` and the hooks `spinningBones()` (default: none) and `spinSpeed(moving)` (default 1) | the parts that spin on their own, turned by the renderer |
| `client/HeadLookModel.java` (stage b) | added `spin()`, called first in `setCustomAnimations`: turns a boss's spinning bones about y after the clips, per entity on its own time, the speed eased in, change markers cleared | the rings and shards keyed by no clip (blend 5); a boss without spinning bones is untouched (the Frost Titan's frames are as before) |
| `client/Showcase.java` (stage b) | `stormShots()` grows the tour: `stormIntroShots`, `stormSceneShots`, `stormDeathShots`, `stormBlendShots`, `stormSequence`, `stormFaceStand`, `stormLoopShots`, cameras `stormClose`/`stormEye`, `stormTitan`, a field `stormScenesBefore`; the attack table gains windup and after poses; `stormArenaShots` a stage-3 change shot; called from `stormShots` (no new call in `build()`) | the full tour (guide §7) |
| `titans/validate.py` (stage b) | the Storm Titan's entry in the 2.0 form (its six loops' lengths and `phase` in `common`, no `anims`) | a converted titan's spec gives only its loops |
| `tools/art/timings/storm_titan.json` (stage b) | rewritten (`-PwriteTimings`): the full set, blends 5/4, leads 4/6, the own clips, the two points and the beats | the other timings files were checked out again (line endings only) |

Stage a changed no framework class; the fix round added the one read-only helper above. Stage b added the spinning-bones hook
(`CelestialBoss`, `HeadLookModel`), additive, a no-op for every other boss. Stage b touched no animkit file and no other boss's code. Every other animation file rebuilds byte-identical: the
three other titans and the three minions (`titans/build_all.py`), the six bosses of the bosses family (each script
run, `git status` clean); the Storm Titan's geo, texture and glowmask too.

### Gotchas

- **A visual lightning bolt is not harmless to blocks.** `LightningBolt.tick` gates `spawnFire` and `thunderHit` on
  `visualOnly`, but not `powerLightningRod` (a player's rod fires its redstone) nor `clearCopperOnLightningStrike` (a
  player's weathered copper roof is cleaned, outside the arena record). Check the struck block (the block just under
  the bolt, and for a rod the block it stands on) before spawning a bolt, or put the bolt 0.01 above such a block: it
  then strikes the air over it, and looks the same.
- **Lightning rods draw the thunderstorm's real lightning** from 128 blocks round (the rod POI): a real bolt strikes
  whatever stands within 3 blocks of the rod (5 damage and fire, a charged creeper, a pig turned piglin). A boss that
  places rods and starts a storm must make those visual and lift them off the rod (`RodGuard`). A rod also draws them
  in any thunderstorm, not only the boss's own.
- **Weather set with `doWeatherCycle` off never ends**: `setWeatherParameters` sets times that only the cycle counts
  down. Check the rule, and put the weather back when the fight ends (not on an unload).
- **A visual bolt fires on its second tick** (`life == 2`): a test that watches redstone beside a struck rod sees the
  power 4 to 6 ticks after the bolt joins.
- **The target selector runs before `customServerAiStep`**: in the AI tick a targeted move's target dies in, the boss
  can already have a new target (the nearest survival player), and the attack then goes on against it instead of
  ending. A test that needs the attack to end with its target pins the boss to it (`AiRuleTests.pin`: a dead pinned
  target stays the target, so the attack sees it lost); `chainGoesOnWhenItsTargetDies` failed about 1 run in 3
  without.
- **A boss with NoAI never ticks its attack** (`customServerAiStep` is skipped): a test that forces an attack turns the
  AI on first.
- **A titan standing on the GameTest floor (y 2) with AI** was moved by another rule before the hiding rule could
  answer; the hiding test sinks it into the floor (y 1), as the Tide's does.
- **A minion's attack clip starts and ends on its rest pose** (validate's rule for clips of unconverted bosses applies
  to minions): a hover offset in the wisp's attack failed it.
- **Flying mobs crawl unless they override `travel`**: vanilla's flying speed of a mob is 0.02. The allay's `travel`
  uses its own speed, which then enters twice (the move input through `setSpeed`, and `moveRelative`'s speed): the
  flight settles near speed² / 0.09, so 0.15 gives about 0.25 blocks a tick.
- **BossMinion's swing works for a flier** (the flying navigation takes it to the target's feet height); its stroll goal
  is swapped for `WaterAvoidingRandomFlyingGoal` after `super.registerGoals()`.
- **An attack whose target dies ends at once** (`customServerAiStep`: no target, `endAttack(null)`), and its `later()`
  parts and owned zones go with it. Fine for most moves, but a move whose later parts reach other players must not hang
  on its target's life: the chain's leaps run through `laterUnlessDead`. Channelled moves of every boss had the same
  problem: the base's `BossAttack.persists()` (05101a7) answers it, and the Storm Titan's tempest, static field and eye
  use it (fix round).
- **No whole-turn spins in a minion's loops**: its main controller blends 4 ticks between them and would spin a turning
  part backwards (the wisp's ring and slivers sway instead).

**Stage b (animations) gotchas:**

- **A part keyed to spin in whole turns is unwound by every blend, the "attack" controller's too.** `animTransition()` 0
  spares "main", but an attack clip still blends in over 4 ticks from the last frame's pose: a ring keyed at -1000
  degrees in the idle turned back to 0 in those 4 ticks. Spin such parts outside the clips (`spinningBones`); then no
  clip keys them, and "main" may blend.
- **A GeckoLib bone set after the animations must have its change markers cleared** (`resetStateChanges`), or the next
  frame skips its reset and the turn adds up (and shows on another entity of the same model).
- **The shrug moves the shoulder after the IK solve**, so a hand solved onto a gameplay point misses it in the finished
  clip by the shrug (1-2 units overhead): build the clip, measure the hand, build it again with the miss taken off the
  target (`aimed`).
- **Arms spread overhead flip `rz`** (the Frost Titan's rule, met again): a right arm raised past about 120 degrees
  spreads outward with a negative z; a positive one crossed the arms over the head (lightning_call, the stage changes,
  the death's last bolt in their first draft).
- **A boss spawned with NoAI never begins its intro** (`beginIntro` runs in `customServerAiStep`): the intro test spawns
  it with its AI.
- **A titan sunk in the GameTest floor that cannot reach its target blinks to it after 8 s** (the anti-cheese rule), up
  to 2 blocks off the floor's edge, into a chunk that may not tick, where its passive tick stops. That was
  `arenaChangesOffFallsBack`'s old flake (its storm points stopped after 3 cycles); the test holds the titan in place.
- **A hovering titan behind the title card**: a scene camera at chest height looks straight through the card at it;
  from 5 blocks up, aimed at its feet, it stands above the card.

### Review fix round (stage a)

| Finding | Fix | Test |
|---|---|---|
| The eye's 3-tick steady wall zones never passed ~15 % opacity | moving zones, life 4, re-made every 3 ticks | `eyeWallShowsAsAMovingSweep` |
| The rods' strikes powered the rod tip (weak power 15 to every neighbour) every 6 s, also from natural bolts | bolts 0.01 above the tip (`BOLT_LIFT`), in `lightningAt` for every rod and copper, in `RodGuard` for natural bolts | `rodStrikesPowerNothingAndSkipABrokenRod` |
| A rod warning shown just before the stage-3 change struck, unwarned, as the scene ended | the stage change drops it and restarts the cycle; a warning older than 22 ticks strikes nothing | `rodWarningBeforeAStageChangeStrikesNothing` |
| The thunderstorm covered the world for 5 min, for ever with `doWeatherCycle` off | none without the cycle; the weather before comes back at the end of the fight | `noStormWithoutAWeatherCycle`, `weatherComesBackAfterTheFight` |
| `RodGuard` checked the side before the empty set; it knew only live titans | it reads the arena record (`standingTag`), the static set is gone | (the rods tests) |
| A rod broken in the 9 ticks before a strike still struck | both blocks checked at the strike | `rodStrikesPowerNothingAndSkipABrokenRod` |
| The chain's 10 ticks were too short to step out of 1.5 blocks | `CHAIN_HOP` 15 (active 32 → 47) | the chain tests |
| A flier that landed as told was still hit by the sky bolt | not hit, grounded (`stillAirborne`) | `skyBoltSparesAFlierThatLanded` |
| Ambient strikes checked the storm moves only when warning; a field could sit in a tempest gap | re-checked at the strike; the tempest waits for the fields | `skyStrikeHoldsDuringTheEye`, `stormMovesWaitForTheStaticFields` |
| Channelled moves ended with their target (trap 13) | tempest, static_field, eye_of_storm persist | `tempestOutlivesItsTarget` |
| `chainGoesOnWhenItsTargetDies` failed 2 of 7 runs | the boss is pinned to its pig (the target selector's race, above) | itself |

Decided differently from the brief: the sky bolt's "still airborne" check is not `airborne()` (its third test, the
flying rule's time aloft, is reset as the rule starts the bolt) but flying, gliding or more than 6 blocks up;
`lightningAt` lifts its bolt 0.01 over weathering copper too (it used to strike a whole block higher), which looks
better and keeps one rule for every block a bolt must not touch.

Seen once each in 17 suite runs of the fix round, not reproduced: `arenaChangesOffFallsBack` (the storm points had
not finished their 5 strikes 10 ticks after the last was due) and `stormDashRuns` (the dash did not hit). Ten runs
with the rods' cycle logged showed every strike on time and no gap in the passive tick but the scenes' 71 ticks, so
the new warning-age check never dropped a strike; the cause is open. If either comes back, log the rods' cycle (warn
and strike times, gaps between passive ticks) in that run.

### Stage-a re-review items (done in stage b)

| Finding | Fix | Test |
|---|---|---|
| The weather restore could bring back stale timers (a storm long over, or changed by `/weather`, reverted to the times saved before it) | the game time of the last `startStorm` is saved (`StormStart`); the weather before comes back only while `now - stormStart < STORM_TICKS` and it still thunders, else the saved weather is dropped | `staleWeatherIsNotRestored`, `changedWeatherIsKept` |
| `ArenaEditData.standingTag` read a block in an unloaded chunk | `if (!level.isLoaded(pos)) return null;` | (the rods tests) |
| A rod warning after a reload could be very short (the circles shown by the old titan are not saved: the new one warned for what was left) | a warning that would come more than `ROD_WARN_LATE` (2) ticks late skips the cycle (`rodNextStrike += ROD_EVERY`): the next cycle warns in full | `lateRodWarningAfterAReloadSkipsTheCycle` |
| Wide attacks reached the players of other tests in the ATTACKS batch | lightning_call, chain_lightning, static_field, tempest and eye_of_storm run in batches of their own | |
| `stormDashRuns` gave no clue when it failed | its message tells the dash's length, how far it went, the titan's and the player's position | |
| `arenaChangesOffFallsBack` timed its checks itself | it follows the titan's own cycle (`rodNextStrike()` read after the stage change; `succeedWhen` with the cycle, the points left and the titan's position in the message). Its old flake, found with that message: sunk in the floor, the titan could not reach the player by a storm point, and after 8 s the anti-cheese rule blinked it next to the player, up to 2 blocks off the floor's edge, where its chunk may not tick: its passive tick, and the storm points' cycle with it, stopped (3 cycles seen, then none for 385 ticks). The test now holds the titan where it stands | itself |
| `stageTwoGrowsRodsThatStrike` failed once in stage b (the player by a rod not hit at all) | same exposure as the line above: the player sent next to a rod 5 to 10 blocks from the sunk titan, which then may blink (anti-cheese) or ride the lightning (the hiding rule, a rod in its line of sight) off the floor; every rods test now holds the titan in place (`holdInPlace`), and the assertion tells the times and positions | the rods tests (3 runs in a row since) |
| The base's stage-threshold fix (`phaseFor` with an epsilon, 75c887f) | merged before the showcase | |

### Storm polish from the stage-b review

One commit after the final review ("ready"), at the coordinator's request:

| Item | Change | Test |
|---|---|---|
| Spin axis | `CelestialBoss.SpinningBone` gains an optional axis (`Direction.Axis`, default y; the two-argument constructor stays), `HeadLookModel.spin` adds the turn to that axis. GeckoLib turns a bone Z·Y·X, so a y spin stays in the bone's own plane only without an x tilt in its rest rotation, an x spin always, a z spin only untilted; the record's Javadoc recommends **keeping spinning bones untilted and tilting their parent bone** | `spinningPartsSpinOnTheirOwn` (the Storm's six spin about y) |
| The never-keyed check, shared | `AnimationTests.spinningBonesAreNeverKeyed`: every boss of the mod with `spinningBones()` (found in the entity registry), its animation file read, no clip may key a spinning bone's rotation (the legacy `phase` too, no exemption); shown on a synthetic file first. Future adopters (Seraph halo, Herald, Void) are checked as they add the hook. StormTitanTests keeps only its own list, axis and lag | itself |
| Twin scene-timing tests | `deathStrikesInStepCinematic` (the cinematic death observed: arcs, last bolt and puffs on `DEATH_* + clipLag()`), `rodsRiseOnTheCallPlain` (the plain stage change: the call earlier, rods 3 apart, all within the 30 ticks); the old plain death test is `deathStrikesInStepPlain`. Each in a batch of its own with an `@AfterBatch` restore; the config goes back once the scene has begun | themselves |
| Plain-mode stage-3 bolts | `growEvery(count)`: `ROD_GROW_EVERY`, or less where the last of `count` would come later than 2 ticks before the scene's end. The plain scene's eight bolts now come 2 apart (ticks 11 to 25 of 30); the cinematic ones and the rods (11 to 26 plain) keep 3 | `stageThreeBoltsFitThePlainScene` (counts each bolt once by its UUID: at 2 ticks apart they overlap) |
| Legacy `phase` | `anim_phase_legacy` drops the spinning bones' rotation tracks (the rings' whole turns); rebuilt, only `storm_titan.animation.json` changed, only its `phase` clip (the rings' rotation keys gone) | `spinningBonesAreNeverKeyed` |
| `strikeRodsIn(ticks)` | clamped to at least `ROD_WARN` (a sooner strike's warning would come late and the cycle would skip it), said in its Javadoc | (the rods tests) |

Shared files: `boss/CelestialBoss.java` (the record's axis, additive: the old constructor and accessors stay),
`client/HeadLookModel.java` (the axis switch), `test/AnimationTests.java` (one generic test and its helper).

### Effects (stage c)

Fx 2.0 for the Storm Titan (worktree `bosses2-fx`, branch `feature/bosses-2-fx`, after the base's 46277b0). Its lightning
is drawn, never an entity: `lightningAt` is a real branching bolt (`Fx2.bolt`, white-blue `BOLT_COLOR` 0x9FC4FF, 26 blocks
down from the storm, up to 4 off straight up, 8 ticks, `FLASH`) with its thunder and impact sounds played by the server.
The vanilla visual bolt is gone, so nothing in the world reacts any more (no rod powered, no copper cleaned: the old
`BOLT_LIFT` dodge for its own bolts is moot; `RodGuard` still lifts natural bolts off its rods). Particles stay as
accents (sparks, a few gust puffs).

| Move / moment | What it draws |
|---|---|
| `lightning_call` | 8 ticks before the impact an arc crackles across each circle (the ground charges); on the impact a bolt on every circle |
| `wind_gust` | 7 thin pale streaks (a faint grey-blue light `0x7C8A9C`, additive, widening) fanning over the cone it showed, 10 ticks; 3 vanilla gust puffs |
| `thunder_clap` | a shock ring of its light racing out over the circle (a light pool with a hollow middle, 12 ticks), 6 arcs from its hands (`CLAP_HANDS`) to the ground round it, chips of the ground flung up (rock debris) |
| `thunder_spear` | the spear is a lance of light (`Fx2.beam`, pulsing, white-blue) shooting from `SPEAR_HAND` to the ground over the last 6 ticks of its flight (it lands on the burst), stopped as it bursts; the burst: a bolt, a shock ring of 3 and 4 arcs |
| `sky_bolt` | a bolt from the sky onto the flier's body, and an arc on from it down to the ground under it (it is earthed) |
| `storm_dash` | each step an arc from where it was to where it is (a crackling trail along its way) and one down to the ground beside it |
| `chain_lightning` | each leap an arc from the last link to the next (18 ticks, glow 0.75, core 0.13: thick enough by day); a bolt from the sky where it lands; where a player's circle is struck its ground flashes (a light pool) and crackles |
| `static_field` | each field a disc of its light (a light pool, its whole life) with 3 arcs crackling across it all the time; each pulse 4 zaps leap up off its rim to over its middle. Stopped with the field (a stage change takes them) |
| `tempest` | in its windup arcs crackle round the ring's start; while it spreads its ring of arcs at its radius, split at the gaps' exact edges (`tempestArcs`: each lit stretch from `gap + TEMPEST_GAP` to the next gap's edge, arcs of at most 5 blocks; drawn where the drifting gaps stand in the middle of the arcs' 3-tick life), re-made every 2 ticks; a downpour (storm rain of 22, density 2); its bolts every 6 ticks; stopped with the attack |
| `eye_of_storm` | in its windup its cloud wall (the CLOUD material, turning counter-clockwise, 10 high) spreads out to the storm's edge and stands; on the impact the closing wall (`eyeWallSpec`: `Fx2.CLOSING`, its foot exactly `wallRadius(k)`, its wobble within half a block) replaces it and closes to the eye's rim by its end; arcs crawl up the wall every 3 ticks, its bolts every 6; stopped with the attack |
| sky strikes, rods | a bolt on each; during a rod's 20-tick warning an arc crackles up the rod (a storm point: across its circle); the rods' growth bolts and the stage-3 ring of bolts are bolts |
| its storm (stage 2 on) | storm rain over its home (a CLOUD volume: rain under a dark slate gloom for a camera inside; `STORM_RAIN_RADIUS` 28, 24 high, slanted, density 1, 1.4 in stage 3), always (the weather's thunderstorm still needs the cycle), made again when it ran out or after a reload (`passiveTick`, `storm`) |
| stage change | its own burst (an override of `stageBurst`, instead of the framework's ring of particles): a shock ring of light out to the shockwave's reach, 8 arcs thrown from its hips to the ground round it, 5 bolts from the sky striking on the ring |
| intro | the knot of storm it sleeps in is a low whirl of cloud round it (a CLOUD funnel opening from its first tick); the strike is a bolt onto it; on the wake the knot stops and its storm bursts out (`stormBurst`: a ring of its light racing out over the ground, 8 arcs flung to its sides and behind it); the clap's four bolts |
| death | the arcs beat: 3 arcs from its chest into the ground beside and behind it; the last bolt onto it; the burst: `stormBurst` every way |
| hiding | a bolt where it leaves and where it lands |

**Hits.** The eye's wall is the one moving shape that hits: `eyeTick` reads the drawn wall's foot,
`Fx2Hits.funnelRadius(eyeWall, k, 0)`, for its moving zone and its band (`drawnWall`), which equals `wallRadius(k)` on
every tick (`eyeWallIsTheDrawnFunnel`), so the numbers and the zones are unchanged. Every other hit stays its zone's (the
bolts fall on circles; the tempest's ring band and gaps are its own math, drawn by the arcs). Damage numbers and the
hazard/blow classes unchanged.

**Tests added** (StormTitanTests): `eyeWallIsTheDrawnFunnel` (the closing funnel's foot is `wallRadius` to 1e-6 on every
tick, it stands from its first tick, a plain funnel still opens, the flag survives the client's `sanitized`),
`effectsStartAndStopWithTheirAttacks` (the eye's gathering wall in its windup, the closing wall after the impact, a
stagger stops it; the tempest's downpour and ring of arcs, its death stops them; nothing left once it is gone),
`stormOverTheArenaReachesLateJoiners` (no storm in stage 1, rain from stage 2, a late joiner gets it at its age, made again
when gone; the static fields' discs and arcs go with the fields at a stage change), `stageThreeMixHoldsAtHigh` (its real
stage-3 mix, budget below). Changed: `lightningChangesNothing` (four drawn bolts, white-blue, with the flash, no bolt
entity, the world untouched), the intro and death beat tests (they count the drawn bolts, arcs and funnels by handle:
the strike's bolt, the knot from the start and its burst (its ring) on the wake, the clap's four bolts; the death's three
arcs, one last bolt, the burst's ring and arcs), `stageThreeBoltsFitThePlainScene` (drawn bolts).

**Budget.** The real stage-3 mix (`stageThreeMixHoldsAtHigh`: the boss's `runningFx()` at 8 moments of the tempest and
the eye, each at its distance from a fighter 10 blocks off, decided at high as the client would) costs at most 47k of
the 70k at high, nothing lowered. The shared `bossStageThreeMixesHoldAtHigh` Storm entry is now its own effects (the
closing wall, rain of 28 at 1.4, 4 bolts, 6 arcs). No cloud ceiling: a pool sheet 30 wide estimates 167k vertices (over
twice the budget), so the "storm-cloud ceiling" of the spec is the rain's gloom and haze only.

**Showcase.** `-PshowcaseOnly="boss2_storm_titan_fx.*"` (`stormFxShots`: 46 shots, every attack at its windup, impact and
peak, wide and from a fighter's eyes, day and night; the sky strike, the rods charging and struck, the storm inside and
outside, the stage-2 burst), with the full tour and the AnimCheck (`[AnimCheck] PASS: 6850 frames watched`); every shot
looked at. Fixed from the shots: the gust's streaks read as water (now a faint light), the storm shots needed the titan's
AI for the stage change, the death's and the wake's whirl of cloud wrapped the body like a glass bucket (now a ring of
light on the ground; this last change is covered by the tests but was not shot again).

**Known limits.** No cloud ceiling (a sheet over the arena is over the budget): under the storm the sky's gloom is the
storm rain's fog, for a camera inside it. Its bolts come from 26
blocks over the strike, so a camera close under one sees only its lower part.

**Effects polish pass.** The sky no longer stays bright blue under the storm: while the camera stands in its storm or
its downpour (a `CLOUD` volume) the sky fogs over toward the slate gloom (`FxBackend.sky`, at most
`FxRenderer.SKY_MOST` 0.85, moving with the fog; the ground's fog is the fog's own, so the arena stays readable). The
eye wall and the intro's knot are the lighter, softer `CLOUD` with a soft cap: from high above (`eye_of_storm_t20`) the
wall now reads as a dark ring of cloud with a soft spreading edge, not a faint ring of haze; from the side its top
spreads out (`eye_of_storm_t14_outside`). Bolts inside and outside the rain by day keep the one daylight (inside, the
gloom takes the day look away as designed: `storm_inside`, `tempest_t20_eye`).

**Shared files touched (stage c, Storm):**

| File | Change |
|---|---|
| `core/Fx2.java` | the flag `CLOSING` (appended, bit 7) and `Spec.closing(endShare)`; `problem`/`sanitized` check its share |
| `core/Fx2Hits.java` | `closes`, `funnelEnd`; `funnelScale` of a closing funnel (every other funnel unchanged, the golden values too) |
| `core/Fx2Shapes.java` | a closing funnel stands from its first tick (no rise) |
| `boss/CelestialBoss.java` | `stageBurst` protected (the one-word change every lane makes) and `attackEndedEarly()` (the Stars lane's, verbatim) |
| `client/Showcase.java` | `stormFxShots()`, `stormFx(...)`, one call in `stormShots()` |
| `test/Fx2PaintTests.java` | the Storm entry of `bossStageThreeMixesHoldAtHigh` is its own effects now |
| `docs/bosses2/LANE-GUIDE.md` | §3.10 "Added in stage c" |

## Magma Titan

Stage a (mechanics, minion, texts, tests): commits `94ebf21` (mechanics, Magma Brood, texts, tests) and the showcase and
notes commit, after the Storm polish (`a2d1b46`). `fullAnimationSet()` stays false: the 1.x clips play, the new attacks
borrow (below). MagmaTitanTests: 42 tests; the full suite 434 of 434.

Fix round from the stage-a review: `e104322` (below, "Fix round"). Stage b (the full animation set, the strict check
on, the scene effects on the clips, the full tour): `76ea906` and the showcase and notes commit. MagmaTitanTests: 48
tests; after merging `feature/bosses-2` at 938a227 the full suite 462 of 462, three runs in a row. Fix round from the
stage-b review: `86814e9` (gameplay), `284a3ce` (clips) and the notes commit (below, "Fix round (from the stage-b
review)"); MagmaTitanTests 52; after merging `feature/bosses-2` at f1b85d3 the full suite 482 of 482, three runs in a
row (the lane's end).

### Moveset

| Attack | Stages | Windows (w/a/r) | Range | Cooldown | Weight | Damage | Notes |
|---|---|---|---|---|---|---|---|
| `meteor` | 1-3 | 20/26/12 | 0-32 | 110 | 12 | 13 + thrown out | 3 volleys 12 ticks apart (`METEOR_EVERY`), a meteor (circle 2.5) a step off every player within 32 each; each falls 20 ticks onto its filling circle; persists |
| `eruption` | 1-3 | 20/11/12 | 0-6.5 | 80 | 13 | 16 + thrown back | circle 6 round it; rings of basalt and magma spikes after (visual) |
| `flame_breath` | 1-3 | 12/26/12 | 0-10 | 120 | 10 | 4 every 12 ticks (3 hits) | cone 28° x 10 aimed as it starts (1.x tracked its target every tick), a channel while it breathes |
| `magma_fist` | 1-3 | 14/19/14 | 3-20 | 120 | 10 | punch 15, crack 13 | gap closer, `when(isEnemy)`; charges to 3 short of its target (at most 14, in 6 ticks), punches (circle 2.5 before it), a crack line (10 x half width 1) runs on a block a tick; magma for 200 ticks |
| `fire_geyser` | 1-3 | 16/3/12 | 0-40 | 100 | 10 | 13 + grounded | anti-air, `when(airborne)` as the flying rule waits; only its target |
| `lava_pool` | 2-3 | 16/3/11 | 0-20 | 140 | 10 | 5 a burn, 5 burns (the burn clock) | a circle 2.5 under every player within 20 (and its target), 4 at most; zones of `Hazard`s without pulses of their own, gone after their fifth burn (81-100 ticks); persists |
| `obsidian_shell` | 2-3 | 15/3/12 | 0-24 | 600 | 8 | none | a shell with 15 % of its max health for 400 ticks at most; while it holds the titan loses half; broken, it staggers; `when(!shellHolds())` |
| `lava_geysers` | 2-3 | 16/3/12 | 0-24 | 140 | 10 | 14 + thrown up | 5 circles 1.6: under every player within 24, the rest 2-8 blocks round the target, none overlapping; persists |
| `cataclysm` (ult) | 3 | 20/32/14 | 0-18 | 380 | 9 | 14 a set (ultimate) | 6 fissures (2 to 16 blocks, half width 1) erupt on the impact; 6 more between them show at +12 and erupt at +30; persists |
| `molten_rain` | 3 | 15/102/14 | 0-16 | 260 | 9 | 7 a glob | 7 volleys 14 ticks apart (5 s): a glob (circle 1.5) at every player within 14 of where it stood, 3 strays within 12; each falls 16 ticks; persists (since B1: 6.5 a glob, at most `RAIN_HITS` 5 a creature a cast, see BALANCE.md Task 25) |

Combo `magma_surge`: magma_fist → eruption → lava_geysers, phase 1 (stage 2), weight 10, cooldown 360, range 4-20 (the
spec's combo). No link skips its windup, so no `_chain` clips.

Beside the attacks: from stage 3 the heat round it burns 1 every 20 ticks within 4.5 blocks (the 1.x burning aura, a
ring zone that moves with it), and it moves a quarter faster (the 1.x enrage, put back on load: a transient modifier).

Single hits stay in the 1.x range, 13 (meteor) to 16 (eruption): new ones are 13 (fire geyser, crack), 14 (geysers),
15 (punch). Damage over time stays near the 1.x per-tick values (lava pool 3 / 10 ticks, the breath 2.5 / 10 ticks in
effect): pool 5 / 20, breath 4 / 12, streams 4 / 20, heat 1 / 20, crack hazards 1 / 20. The molten rain's globs (7)
count as damage over time: each is dodged by moving, only a player standing still takes one a volley.
Since B1: a glob counts as a single hit (R1), 6.5, and the burns on the clock share one cap (`BURN_CAP` 6.5 a pulse);
see BALANCE.md Tasks 24 and 25.

**The burn clock (fix round).** Every damage over time burns on ONE clock: game time `% BURN_EVERY` (20) `== 0`, from
`passiveTick` (so never in a scene), as ONE hit per victim per pulse, the sum of what burns it: a stream 4, the heat 1,
a pool 5, a crack hazard 1 (each kind once however many of its zones the victim stands in). Before, streams burned on
game time % 20, the heat on the titan's `tickCount` % 20, the pools every 12 ticks and the crack hazards every 20 from
their start: their hits fell inside each other's 10-tick damage cooldown and were swallowed or cut short (a player in a
stream, the heat and a pool lost up to half of it). The pools moved from 3 every 12 ticks to 5 every 20 (the rate kept:
0.25 a tick); a pool now counts its burns (5, 25 in all, was 8 x 3 = 24) and goes after the fifth, its zone standing
until then (81-100 ticks). The hazards (pools, crack lines) keep their steady zones (`Hazard.start` with no pulses: the
clock reads their areas). `burnsShareOneClock`: a player in a stream, the heat and a pool takes 10 a pulse, every 20
ticks, none lost.

**The burn clock against the designed hits (stage-b review).** A pulse is a `strike`. One that a designed hit's damage
cooldown swallowed (a meteor up to 10 ticks before the pulse) is kept for that victim and tried once more on the first
tick its cooldown has ended (`retryBurns`, within 10 ticks of the pulse, never in a scene); a pool counts a burn down
only where it landed on someone in it (on the pulse or its retry) or where no one stood in it, so a pool whose every
burn of a pulse was lost burns once more (its zone stands up to 121 ticks then, 81-100 as a rule). The other way
round, a designed hit right after one of its burns (the burn the last hit that landed, its cooldown still running)
clears that cooldown for its target only (`MagmaTitan.strike`, overriding `CelestialBoss.strike`): the hit is dealt in
full instead of for what it has over the burn. Any other cooldown (another mob's hit, its own designed hit) stays.
`meteorJustAfterAPulseHitsInFull` (meteors 3 ticks after a pulse, all three in full; the pulse 5 after the second
retried as its cooldown ends), `pulseJustAfterAMeteorIsRetried` (a pulse 9 ticks after a meteor lands 1 tick later; the
next meteor, 2 ticks after that burn, in full).

**Effective totals** (damage multiplier 1, before armour; one target standing in the zone the whole time; every hit
lands, none repeats within 10 ticks):

| Move | Hits | Total |
|---|---|---|
| `meteor` | one meteor a volley, 3 volleys | 39 |
| `eruption` | once | 16, thrown |
| `flame_breath` | ticks 0, 12, 24 of ACTIVE | 12 |
| `magma_fist` | the punch or the crack, once a run | 15 (punch) or 13 (crack) |
| `fire_geyser` | once, only a flier still in the air | 13, grounded 5 s |
| `lava_pool` | 5 burns on the burn clock | 25 |
| `obsidian_shell` | none | 0 |
| `lava_geysers` | once (circles never overlap) | 14, thrown up |
| `cataclysm` | once a set, 2 sets 30 ticks apart | 28 (ultimate) |
| `molten_rain` | the aimed glob, 7 volleys | 49 standing still; 0 moving (since B1: 32.5, BALANCE.md Task 25) |
| the heat (stage 3) | every 20 ticks within 4.5 (the burn clock) | 1 a second |
| a lava stream (stage 3) | every 20 ticks standing in one (the burn clock) | 4 each |
| all of them at once | one summed hit a pulse (stream + heat + pool + crack hazard) | up to 11 a second (since B1: at most `BURN_CAP` 6.5, its magma included, BALANCE.md Task 24) |
| a crack (stage 2) | vanilla magma: 1 a hit while walking on it, not sneaking | (vanilla) |
| Magma Brood | one bite per swing | 5, Weakness 3 s |

**Minion: Magma Brood** (`titans/MagmaBrood.java`, art `tools/art/titans/magma_brood.py`): 26 health, 5 damage, speed
0.27, armour 8, knockback resistance 0.5, step height 1.0; hitbox 0.9 x 0.6 (its legs reach wider: it paths as a
one-block mob, the Brine Crawler's gotcha). A knee-high lava beetle out of the titan's rock: two wing cases of its
cracked basalt plates with lava in the seam, a smoking vent, a horned obsidian head with burning eyes and obsidian
mandibles (its `right_arm`/`left_arm`), six basalt legs on glowing feet; the titan's shaders. Its type is fire immune
(magma, lava and fire hurt it not), and it paths over magma (`DAMAGE_FIRE`/`DANGER_FIRE` malus 0). Its bite sears:
Weakness I for 3 s (`SEAR_TICKS`). Weakness I is a flat -4 to melee damage: with a strong weapon it slows breaking the
shell; with a weak one (4 or less: a fist, a wooden or golden sword) it stops it for those 3 s (trap 7: it lasts 3 s
and the brood is killed in a few blows, so the shell is never made unbreakable for long; ranged hits are untouched). Its five
clips (`idle`, `walk`, `attack` with the hit on tick 9, `spawn`, `death`), sheets looked at:
`preview/magma_brood_*.png`.

### Decisions where the spec was open

- **Nothing is set alight** (the coordinator's rule): every 1.x `igniteForSeconds` is gone. Vanilla fire ticks started
  10-tick damage cooldowns that swallowed designed hits, and Fire Resistance (or the Magma armour's fire immunity) erased
  them. The hits keep their 1.x values (the burn is folded in as the Sun Herald did); the hits are `mobAttack`, no
  fire-type damage, so Fire Resistance changes nothing.
- **No lava, no fire placed** (rule 4.3). The stage-2 "magma-block cracks" are magma blocks (allowed: magma is no
  lava, no block entity, not tool-convertible, not enderman-holdable). The stage-3 "lava streams, edits only, never
  placed on a player, never flowing beyond the edit area" are **zones that burn** (fight-long, saved) with the ground
  under them turned to magma (edits, never under a creature); the lava itself is for Fx 2.0 to draw over them (stage b).
  Nothing flows, so nothing can leave the record.
- **Where it cracks.** Only open ground: natural ground (`ArenaEdits.NATURAL_GROUND`: netherrack, basalt, blackstone,
  stone, soil...) anywhere, and its shrine's own floor (polished blackstone, its bricks and cracked bricks, gilded
  blackstone; tools/make_shrines.py) within 16 blocks of home; only with air above (a plant, torch or carpet would pop
  off outside the record) and no creature on the column. Magma already there (the shrine's magma rings) counts as done.
  Any other block leaves the column as it is (`crack`, `cracksOnlyIntoOpenGround`).
- **The cracks (stage 2)**: 7 jagged lines (`CRACK_LINES`) from 3 to 14 blocks out, a block of each turning to magma
  every tick from the stage change's beat, fight-long (tag `magma_cracks`). Their hazard is vanilla magma's own (1 a hit
  to anyone walking on it who does not sneak; mobs path round it). A line with a refused cell (no arena edits, a claim)
  becomes a hazard on its straight line for 600 ticks (1 every 20, never in the scene): the stand-in does not last the
  fight, as the Storm's storm points do not. The plan (each line's cells and straight line) is saved while it runs
  (`CrackPlan`, `CracksIn`; stage-b review), so a reload in the scene loses no crack.
- **The streams (stage 3)**: 3 streams (`STREAM_COUNT`) from 3 to 14 blocks out, each 4 bending segments, 1 block each
  side of their line (2 wide: a sprint jump clears one). They burn 4 every 20 ticks (game time) whoever stands in one,
  from `passiveTick` (so never in a scene: rule 6, `stageThreeStreamsBurnAfterTheScene`), as moving zones re-made every
  40 ticks (a steady stream at full strength without a fade at the hand-over). Saved (`Streams`), zones and burning
  resume after a reload. With arena edits off they are the same zones without the magma. Planned as the scene begins,
  they are saved before they flow too (`PlannedStreams`, `StreamsIn`; stage-b review): a save or an unload in the scene
  before the beat still brings them, and the magma under them, on time.
- **magma_fist is the gap closer** (the spec names none for this titan; the Frost and Tide Titans' new stage-1 move is
  theirs). Read as: it charges at its target (a slide along the ground like the Storm dash, stopping 3 short of the
  target's centre, shorter before a wall, a step, a drop of more than 2, missing ground, lava or water under its middle or
  its front edge, or the home leash), punches the ground before it (circle 2.5), and "a 10-block line of magma cracks
  follows it": the crack line runs on from the punch circle's rim, a block a tick, its ground magma for 10 s (timed
  edits, refused: a hazard on the line). A player is hit by the punch or the crack, not both. Stage b can show a leap in
  the clip while the entity slides.
- **obsidian_shell.** A pool of 15 % of its max health (`SHELL_SHARE`); each hit while it holds takes its whole damage
  (after armour) off the shell and half of it off the titan (`SHELL_CUT`, in `LivingDamageEvent.Pre` at the lowest
  priority, so it takes the final number after other mods: trap 4, armour piercing pierces the armour, not the shell);
  the hit that breaks it has only the part the shell still had halved, the rest goes through in full (5 shell left, a
  hit of 48: 2.5 + 43 = 45.5). A plate falls off for each eighth lost; the hit that breaks it makes the
  titan stagger on its next tick (not inside the hit), also within the poise lockout: `staggerNow()`. It crumbles
  without a stagger after 400 ticks, at a stage change and with the titan. Saved (`ShellHp`, `ShellMax`, `ShellUntil`):
  after a reload it holds again and its plates stand again. Its look in stage a: 8 plates of obsidian and crying
  obsidian (Fx displays) standing round its legs and belly, leaning in, that follow the titan, moved each tick (shoulder
  plates were tried and dropped: displays fixed in the world do not turn with its body); their scoreboard tag lets a new set
  discard plates left from before a reload (trap 11).
  Since B1 Task 12 the shell's cut is `MagmaTitan.reduceFinalDamage`, the boss's own step inside the safety net's
  (`CelestialBoss.finalDamage`), no listener of its own; see LANE-GUIDE §3.11.
- **fire_geyser** (anti-air) hits only its target, as the Storm's sky bolt: a ground player under the flier is not hit
  (no zone was shown there, trap 8); a flier that came down as warned is not hit but grounded all the same.
- **Hiding: it melts through the cover** (`breakCover`: arena edits, teleport if refused), lava and smoke along the
  line. A titan smashing walls fits it as it fits the Frost Titan.
- **No variant** (the spec gives the Magma Titan none).
- **The 1.x scheduler and markers**: the raw `Scheduler.later` lines (meteor, eruption, lava pool) are gone, so are
  the `Fx.marker` telegraphs and the zero-power explosion of the meteors (it fired explosion events for claims and
  mods for a sound).
- **Element effects and its own minions (rule 12):** they never hit the broods (every loop is `enemiesIn`); the broods
  are fire immune anyway.
- **No-ground fallback (rule 8):** circles are put only on dry ground (`dryGroundAt`: no zone on the lava sea round its
  Nether shrine, none over the void); the eruption, the breath and the fissures start at its feet (`floor`).

### The traps from the phase-2 review (checked)

- **1 (damage cooldown).** Hits that repeat on one target are 12 ticks apart or more: meteor volleys 12, breath 12, rain
  14, cataclysm sets 30; every damage over time (streams, heat, pools, crack hazards) burns on one 20-tick clock as one
  summed hit (fix round, `burnsShareOneClock`); the punch and the crack share one "struck" set; the crack line
  tries the stretch it has run so far, so a swallowed hit lands on a later step. `meteorEveryVolleyLands`,
  `flameBreathEveryHitLands`, `lavaPoolEveryPulseLandsAndOutlivesItsAttack`, `moltenRainEveryVolleyLands`,
  `cataclysmEruptsTwoSets` count every designed hit on a standing player (its velocity cleared each tick); no Magma test
  resets `invulnerableTime`. The burn clock against the designed hits (stage-b review): a swallowed burn is retried, a
  designed hit right after a burn lands in full (above). Not covered: vanilla magma's 1-damage hit (a player walking on
  the cracks) just before a designed hit makes it land for 1 less (it lands: the difference).
- **2 (owner-less zones).** Zones made in `laterUnlessDead` or `passiveTick` are steady or moving (the streams, the
  heat, the crack hazards): no early end discards them. The meteors' and the rain's circles are made in the attack's
  own `onTick` and hit there or through its `later()`: both go together when the attack is cut.
- **3 (hoverers)** `flierMeetsTheFireGeyser` (8 up, a ground player under it unhurt), `lowHovererMeetsTheFireGeyser`
  (3 up, creative-style flight).
- **4** The shell's cut in `LivingDamageEvent.Pre` (`shellHalvesTheLossAndBreakingItStaggers`).
- **5 (saved state)** The shell and the streams are saved (`shellSurvivesAReloadAndCrumblesWithItsTime`,
  `streamsSurviveAReload`); so are the streams and the cracks planned in a stage change until they have run (stage-b
  review: `streamsSurviveAReloadInTheScene`, `cracksSurviveAReloadInTheScene`); nothing else waits more than 5 s.
- **6 (zone = hit test)** Every hit is gated on the zone it showed (circles, the cone, the punch circle, the crack's swept
  stretch inside its line, the fissures); the geyser is a single-target hit.
- **7 (interplay)** The brood's Weakness (-4 melee for 3 s) slows breaking the shell with a strong weapon and stops it
  with a weak one (4 or less) while it lasts: only for its 3 s, ranged hits untouched; the stage change drops the shell,
  the pools and the crack hazards (none burns into the scene); the geysers throw straight up (they land where they
  stood, never into a stream).
- **8 (air hits)** The fire geyser hits only its target (above).
- **9** No water. The charge stops before lava and water (`fistChargeStopsBeforeLava`).
- **10** No pulls; every throw goes through `SafePush.of` (which counts lava and magma under a landing as unsafe).
  Rechecked after the base's knockback and descent fixes (898aa0c): the only velocity the titan sets is
  `throwSafely` (`SafePush.of`); the 1.x raw push the base listed (`MagmaTitan:51`, the old meteor's knockback) went with
  the conversion; neither the titan nor the brood pulls anyone (no `walkablePull` needed); their melee knockback goes
  through the base's `BossKnockback` listener, and the fire geyser grounds through `BossAi.groundTarget` (the base's
  safe descent: Slow Falling and a steer to the shore over lava).
- **11 (unload)** The shell's plates: a bounded lifetime (the shell's 400 ticks + 40), tagged, discarded before a new set;
  Fx displays drop on load. Nothing else it spawns lives on.
- **12 (void)** Throws through `SafePush.of`; the charge measures its own ground; no edge breaks away.
- **13 (persists)** meteor, lava_pool, lava_geysers, cataclysm, molten_rain (`...OutlivesItsTarget`, one test each).

### Borrowed clips (stage a)

Stage b gave every attack its own clip (no `.animation(...)` is left); the table is stage a's history.

| Attack | Plays | Why |
|---|---|---|
| `magma_fist` | `attack.eruption` | both fists raised over the windup, slammed down at 1.0 s (tick 20 = the punch: 14 windup + 6 charge) |
| `fire_geyser` | `attack.lava_pool` | the stomp on tick 16 = its impact |
| `obsidian_shell` | `attack.meteor` | arms thrust up on tick 15 = its impact (the shell rises) |
| `lava_geysers` | `attack.lava_pool` | the stomp on tick 16 = its impact |
| `molten_rain` | `attack.meteor` | arms raised to the sky on tick 15 = its impact (the rain begins) |
| `cataclysm` | `attack.eruption` | as in 1.x; the windup is now 20, the clip's slam |

The 1.x impact ticks became the windups: eruption 20, flame_breath 12 (the jaw snaps open), lava_pool 16 (the stomp).
The meteor's windup is 20 (its first volley's fall), 5 ticks after the clip's arms go up (stage b's own clip times it).

### Effects for the effects pass (Fx 2.0)

At the coordinator's word Fx 2.0 is not part of stage b: a later effects pass brings it to every boss, and stage b kept
the effects at stage a's level (it only timed the scene effects to the clips). Stage a draws the shapes with zones,
block displays and particles only (placeholders); Fx 2.0 (lava sheets, pools,
fountains, lava-bomb debris, embers, heat haze) should draw them as real lava, on the shapes the code already keeps:

- **meteor**: the falling magma-block display → a lava bomb with an ember trail; the landing's lava and smoke
  particles → a lava splash and scorch in its circle (`METEOR_RADIUS`);
- **eruption**: the basalt and magma spike rings → a ring of lava fountains and flung debris over its circle;
- **flame_breath**: the flame particles inside the cone → a real flame jet from the mouth with heat haze, filling the
  cone it showed (`aimZone`: apex, 28°, 10);
- **magma_fist**: the punch → a lava splash ring in its circle; the crack line → lava welling up a block a tick along
  the line, embers rising from its magma for its 10 s;
- **fire_geyser**: the flame column → a fire fountain from the ground under the flier up to it;
- **lava_pool**: the steady circles → lava pools (sheets) in them, bubbling, for their 100 ticks;
- **obsidian_shell**: the 8 following block displays → shell parts of the model (grown in while `shellHolds()`, a
  plate dropping per eighth lost) or Fx 2.0 plates; its break → obsidian shards and an ember burst;
- **lava_geysers**: the magma spikes → a lava fountain in each circle;
- **cataclysm**: the magma spikes along each fissure → lava sheets bursting up along the six lines, twice;
- **molten_rain**: the falling magma-block displays → lava bombs with trails, a splash in each glob's circle;
- **stage 2 cracks** (real magma blocks, they stay): embers and heat haze rising from them;
- **stage 3 streams**: the zones over the magma ground → lava sheets flowing along each stream (`streams()`: each a
  polyline of ground points from its inner end out, 1 block each side), flowing out from the beat;
- **the heat** (stage 3): the flame-particle ring → heat haze and embers round it (`AURA_RADIUS`);
- the stage change's lava at its fists (on the beat) and the hiding answer's lava along the opened line → lava bursts;
- stage b's scene effects: the intro's crust plates (Fx displays) → molten rock debris flung off, lava welling up
  between them on the heaves, a lava burst ring at the slam; the death's flung rock and magma spikes → molten rock
  debris and a lava sheet it sinks into as it crumbles.

### Showcase (stage a)

`-PshowcaseOnly="boss2_(magma_titan|minion_magma_brood).*|anim_check.*"` (`Showcase.magmaShots`): every attack 2 ticks
before its impact (zones), on its impact (`_impact`, at a player's eye height; the shell from closer) and after it
(`_t<k>`, the shell's `_pose_t10`): the meteor volleys, the eruption, the breath's cone, the charge, punch and crack
line, the fire geyser on an elytra stand, a lava pool, the shell's plates, the geysers, the cataclysm's two sets, the
rain; the arena (`_arena_before/phase2/phase3/during/after`, on its shrine's floor, polished blackstone bricks, with a
netherrack patch and a torch: the cracks run out at stage 2, the streams flow at stage 3, `_after` matches `_before`),
the stage change from above its feet (`_stage2`, the cracks running), and the Magma Brood (close-up, three beside the
titan, spawn, bite tell and impact, death, night). Backed up in `run/screenshots/magma_stage_a/`. Looked at every shot.
Found and fixed with them (three runs; the shell and arena steps were retaken last): the breath's flame particles
spread past the cone's side (they now fall inside the zone it showed); the cracks were dotted (a column a block, diagonal
steps touching at corners only: now a column every half block, unbroken); the shell's plates covered only its legs and
its shoulder plates sat inside the model (taller ring plates now; shoulder plates stuck out as a world-fixed bar once
moved out, and went); the streams' round joints drew a rim inside each stream (dropped: a bend leaves under a tenth of
a block open); the brood's close-ups looked over it at the horizon (the camera's eye now 0.9 above the floor); the stage
change's camera at eye height put the titan behind the title card (now from above its feet, as the Storm Titan's stage
b does); the fist's wide shots were too far to see its cracks (closer camera). Seen and left: the meteor's close-up has
the falling magma block right before the camera (the stand it aims at stands there); the 1.x clips lag their impacts
(stage b); the impact effects are particles and block displays, small (Fx 2.0, stage b). `[AnimCheck] PASS` (6766
frames).

### Stage b: the animation set

`tools/art/titans/magma_titan_anims.py` (on animkit, the structure of `frost_titan_anims.py`, the closest model: a titan
with fists and no prop); `magma_titan.py` keeps the model and shaders byte-identical (geo, texture and glowmask rebuild
unchanged), keeps the 1.x `phase` (the grounding pulse's fallback, byte-identical in the file) and the other 1.x clips
as unexported reference, and imports `clips()`. Its legs hang from the root: `animkit.rig.Legs`; `animTransition()` 5.

**Fists on the ground.** The gorilla's fists hang to 5 units over the ground at rest, so every crouch would bury them:
the stage postures, the walks and the slams were set with a measure of the lowest corner of each fist's box through
every clip. `solve(..., ground=d)` puts a fist on the ground by its lowest corner (a turned fist's corner reaches lower
than the middle of its underside, which buried the first slams 6-10 units), `d` units into it (slams 0.5, the stage
changes and the intro's slam 0, the stagger's knuckles 0.8 over it; since the stage-b review it iterates until the
corner is within 0.02 of that, asserts 0.05, allows for the arm's own position keys, and `finish` measures every
contact again in the finished clip). Left in: the slams' fists 2-3 units in the ground
while they are held there (driven in), the death's crumble (it sinks on purpose). The deep crouches of the first draft
put the shoulders so low that the fists could only reach the ground with the elbows bent 100°+; the slams now crouch
less and strike farther out (2.4-2.6 blocks before it), arms nearly straight.

| Clip | Ticks | Stage | What it is |
|---|---|---|---|
| `idle`, `idle_p2`, `idle_p3` | 60, 48, 32 | 1, 2, 3 | hunched and heavy, a slow deep breath, a slow look round, the jaw smouldering → lower and wider, the fists forward and working (two clenches a loop), the weight shifting → a deep crouch over its fists on the edge of a knuckle stance, panting, trembling with heat, the head jerking, the jaw hanging open |
| `walk`, `walk_p2`, `walk_p3` | 25, 27, 23 | 1, 2, 3 | IK strides as the Frost Titan's (26, 26 and, enraged, 32 units a second: its speeds 0.23, x1.25 in stage 3); the gorilla's fists swinging heavily against the legs, the forearms bent so they clear the ground; stage 2 lower with a shudder at each step, stage 3 crouched, longer strides, the fists low and wide |
| `intro` | 120 | 1 | a heap of cooled rock curled under its crust, fists drawn in, heaving at 6 and 11; bursts up at 16, arms flung wide, risen by 40 (the veterans' end); beats its chest with alternating fists (46-66, solved onto its chest plates); roars at the sky, arms spread (72); raises both fists and strikes them onto `slam_fist` at 88; glares; settles |
| `phase2` | 70 | 2 | jolted, both fists raised over its head through a wide arc, struck onto `slam_fist` at 14 (the cracks run from them), then rears up and beats its chest (24-44), settles into the stage-2 stance |
| `phase3` | 70 | 3 | the same strike at 14 (the streams flow), then spreads its arms wide to the sides and roars down at the challenger, settles into the crouch |
| `death` (held) | 140 | 1 | rocked, roaring; drops onto both knees (24); kneels swaying, its fire guttering; slumps forward onto its fists at 60 (solved where its lava splashes); trembles; crumbles at 96: sinks into the ground, flattening, parts falling apart, gone by 112 |
| `stagger` | 50 | any | rocked back a step, slumps forward onto its knuckles (solved at 12 and 38), head hanging, heaving, shoves itself back up |
| `attack.<id>` | = duration | | one per attack (below); the lead marker `[4, anchor]` in each |

| Attack | The clip |
|---|---|
| `meteor` | rears up and throws both fists to the sky by 8, fists apart; calls the meteors down, the fists pumping up at each call (12, 24), the trunk jolting as each volley lands (20, 32, 44); lowers them |
| `eruption` | dips, raises both fists together over its head (15-19), slams them into the ground before it at 20 (2.5 blocks out), keeps them buried while the rings of rock burst up (a jolt at 23, 26, 29), wrenches them out |
| `flame_breath` | rears back drawing in a breath (the chest swells), fists braced out; thrusts its head forward and down at 12, the jaw thrown wide, and holds the head steady along the cone (it does not follow), a kick at each burst (12, 24, 36) |
| `magma_fist` | crouches back on its right leg, the right fist drawn up above its right shoulder, the left reaching forward; launches at 14 leaning far forward while the entity charges (the back leg trailing); drives the fist down onto `punch_fist` at 20 (the punch); holds it there while the crack line runs (to 30) |
| `fire_geyser` | looks up at the flier, the left fist pointing up at it, the right drawn down and back low; a huge uppercut at the sky at 16, stretched up, roaring |
| `lava_pool` | lifts its right foot high, arms out for balance, the weight on its left; stomps it down at 16 |
| `obsidian_shell` | hunches behind its raised forearms (a guard), straining; throws its arms down and out at 15, chest out, roaring at the sky (the shell rises) |
| `lava_geysers` | crouches and digs both fists into the ground before it (solved at 10), tears at it; heaves both arms up and out at 16 as if ripping the lava out |
| `cataclysm` | rears up, both fists high, trembling with the gathering heat; drives them into the ground at 20 (six fissures erupt); wrenches them up roaring as the second set shows (32); slams again at 50 |
| `molten_rain` | sweeps both arms down and back, crouching; flings them up in a wide V at 15, chest out, roaring; holds them up while the globs fall, the trunk sweeping slowly round, the arms heaving at every volley (every 14), to the rain's end (115) |

**What the clips and the gameplay share** (`MagmaTitan.exportTimings`, read by the script): the points `slam_fist`
(`SLAM_FIST`, model pixels (-15, 0, -38): where its right fist strikes the ground in the intro's slam and the stage
changes, the left mirrored; solved there strictly, 1 unit, and `fistsStrike` bursts its lava there) and `punch_fist`
(`PUNCH_FIST`, (-8, 0, -42): the punch, inside the punch circle; solved strictly), `death_knee` (`DEATH_KNEE`,
(-9.2, 1, 5.3): its right knee as it comes down, where the leg IK puts it; the script asserts it within 0.5) and
`death_fist` (`DEATH_FIST`, (-17, 1, -40): its right fist as it slumps, solved there strictly), both mirrored for the
left (stage-b review: Java typed them, the script its own copy, the knee 1.2 off); the beats of the attacks (the
meteors' calls 0, 12, 24 and landings 20, 32, 44, the breath's hits, the punch 20 and the crack's end 30, the
cataclysm's second set shown 32 and erupting 50, the rain's volleys and its end 115) and of the scenes (intro heaves 6,
11, burst 16, slam 88; phase2/phase3 strike 14 = `PHASE_BEAT`; death knees 24, fists 60, crumble 96).

**Scene effects, timed to the clips** (all through `sceneTickOf`, so in every mode):
- **Intro (bursting its crust)**: `onIntro` stands a crust of cooled rock round the crouched titan: nine slabs of basalt,
  blackstone and magma (Fx displays) standing round it, their tops leaning in, and three plates over its back. On each
  heave (scene ticks 12 and 17) the crust jolts and lava spits out between the plates; on `crustBurst()` (the clip's
  16: scene tick 22) the plates fly out, the ones on the side it faces sideways and a little back (clear of the players
  and the card), tumble, fall and crumble within 14 ticks (the Frost Titan's ice shell, in rock). In the full intro its
  fists strike the ground on the slam (88: scene tick 94): lava and smoke at both fists and a ring of lava round them;
  the veterans' 40-tick intro gets the crust and the burst, not the slam. The crust is the titan's (`crust`),
  discarded in `remove()`; through `laterUnlessRemoved`. Without cinematic scenes there is no intro.
- **Stage changes (its fists strike the ground)**: the cracks (stage 2) and the streams (stage 3) already came on the
  clip's beat (`beatTick()`); now its fists strike the ground there (`fistsStrike`: lava and smoke at both fists, scene
  tick 20 cinematic, 11 plain) instead of a cloud of 80 lava particles round it at the scene's start. No damage, no
  push (rule 6).
- **Death (it crumbles into the ground)**: `deathFx` on `DeathBeats` (worked out once as the death begins): lava and
  smoke off its chest on the blow (clip 2), smoke and lava at each knee (24), lava splashing where its fists land (60),
  and as it crumbles (96) ten chunks of basalt and magma flung out round it, a ring of ten small magma spikes rising
  round it and sinking back, lava and smoke. Cinematic: scene ticks 8, 30, 66, 102 of 140; plain (the 140-tick clip at
  1.75): 5, 18, 38, 59 of 80. The points come from the clip (the kneeling knees and the solved fists), small and off
  the body until it crumbles.

**Showcase (stage b)**: `-PshowcaseOnly="(hud_)?boss2_(magma_titan|minion_magma_brood).*|anim_check.*"` (the full tour,
guide §7; backed up in `run/screenshots/magma_stage_b/`, the retakes in `run/screenshots/magma_stage_b_retake/`),
after merging `feature/bosses-2` at 898aa0c. `[AnimCheck] PASS: 6768 frames watched` (6762 in the retake run). Shots:
`hud_boss2_magma_titan_intro` and `_de` (card "Heart of the Molten Core" / "Herz des glühenden Kerns"),
`_intro_t4..t100` (curled under the crust, the heave, the burst with the plates flying, risen, the chest-beat, the
roar, the slam with lava at its fists, the glare); every attack's zone shot, `_impact`, a windup pose `_windup_t<k>`,
for the long ones a pose after the impact `_pose_t<k>`, and the wide frames `_t<k>`; `_phase2_t6/14/22/40`,
`_phase3_t6/14/24/40`, `_stage2`, `_stage3` (and `_end`); `_stagger[_t4/26/42]`; `_death_1/2/3` (clip 26 on its knees,
62 slumped on its fists, 100 crumbling) and `_plain`; `_blend_start_t0..6` and `_blend_end_t131..137` (the molten rain
from idle_p3 and back), `_blend_stagger_t0..7`; `_idles`, `_idle_p1/2/3`, `_walk_p1/2/3` (+ `_2`); `_antiair`; the
arena; the minion. Looked at every shot (setups too). Found and fixed with them (retaken):
- the scene and death shots' titan waited with its AI on and walked off toward the camera before the scene began
  (`_phase*`, `_death_*` showed it at another spot, small): it now waits without AI and gets it back with the health
  change or the kill (`NoAI:0b`);
- the deaths were seen from too far (the kneeling titan small behind the card): a closer camera aimed under its feet;
- the cataclysm's after-impact poses had the camera inside the fissures' magma spikes: a camera above them;
- the blend-end frames showed the titan side-on (its AI turned it to the camera during the 129-tick skip): the frames
  after a long skip turn it back to its stand (`magmaFaceStand`), and the sequences start without AI;
- the walks were far and small: a closer camera.
Seen and left: the stagger and blend frames are tinted red by the hit (the stagger comes from a hit); the first
stage-change frame (`_t6`) is the framework's white shockwave burst; the intro's slam lava bursts in front of the card
for a moment (small particles); the meteor's close-up has a falling magma block before the camera (the stand it aims
at). Its attack visuals are stage a's (block displays, particles): the effects pass brings Fx 2.0.

**Tests added** (MagmaTitanTests): `introCrustBurstsAndClears` (every piece round it as the intro starts, standing
until the burst on the clip's tick shown its lag later, none left after the flight), `introCrustGoesWithTheTitan`,
`deathCrumblesInStepInBothModes` (cinematic tick; plain: the flung rock and the spikes on exactly the crumble's tick;
the config put back once the death began; a batch of its own with an `@AfterBatch` restore),
`cracksRunFromTheFistsOnTheBeat` (the cracks' first magma on the beat). The fix round's: `burnsShareOneClock`,
`shellBreakingHitPassesTheRestInFull`, and the extended `fistChargeStopsBeforeLava`, `cracksOnlyIntoOpenGround`,
`lavaPoolEveryPulseLandsAndOutlivesItsAttack`, `streamsSurviveAReload`. MagmaTitanTests: 48 tests.

### Shared files touched

| File | Change | Why |
|---|---|---|
| `boss/CelestialBoss.java` | added `protected final void staggerNow()`, the same text in the same place as the empire lane's (`feature/bosses-2-empire`), so the two hunks are identical and merge cleanly | obsidian_shell's break staggers the titan, also within the poise lockout |
| `titans/Titans.java` | appended `MAGMA_BROOD` (fire immune) and its attributes | the minion |
| `client/ContentClient.java` | appended one renderer | `MinionRenderer` for the brood |
| `datagen/EntityLootGen.java` | one empty loot line | the brood |
| `datagen/LangGen.java`, `LangGenDe.java` | only `magmaTitan()` | the brood's name, seven hints |
| `test/GuideTests.java` | one line in `shownMinionsMatchTheBosses` | names the Magma Titan's minion |
| `client/Showcase.java` | `magmaShots()` and its helpers (`magmaStage`, `magmaSummon`, `magmaAttackShot`, `magmaTitan`, `magmaForce`, `magmaArenaShots`, `showMagma`, `showBrood`, `magmaMinionShots`), one call after `stormShots()` | stage-a showcase |
| `titans/validate.py`, `titans/build_all.py` | the brood's entries | minion contract and build |
| `tools/art/timings/magma_titan.json` | rewritten (`-PwriteTimings`) | the new windows; the other files were checked out again (line endings only) |
| `test/StormTitanTests.java` (fix round) | one assertion in `rodStrikesPowerNothingAndSkipABrokenRod` | the `strikeRodsIn` clamp |
| `client/Showcase.java` (stage b) | `magmaShots()` grows the tour: `magmaIntroShots`, `magmaSceneShots`, `magmaDeathShots`, `magmaBlendShots`, `magmaSequence`, `magmaFaceStand`, `magmaLoopShots`, cameras `magmaClose`/`magmaEye`, `magmaSceneSetup`, a field `magmaScenesBefore`; the attack table gains windup and after poses; `magmaArenaShots` a stage-3 change shot; called from `magmaShots` (no new call in `build()`) | the full tour (guide §7) |
| `titans/validate.py` (stage b) | the Magma Titan's entry in the 2.0 form (its six loops' lengths and `phase` in `common`, no `anims`) | a converted titan's spec gives only its loops |
| `tools/art/timings/magma_titan.json` (stage b) | rewritten (`-PwriteTimings`): the full set, blends 5/4, leads 4/6, the own clips, the two points and the beats | the other timings files were checked out again (line endings only) |

Stage a changed one framework class (the `staggerNow` hook); the fix round and stage b changed none, and no animkit
file. Every other animation file rebuilds byte-identical: the three other titans and the four minions
(`titans/build_all.py`, its regenerated previews of the other titans put back), the six bosses of the bosses family (each
script run, `git status` clean); the Magma Titan's geo, texture and glowmask too (only its animation file changed).

### Fix round (from the stage-a review)

One commit before stage b, at the coordinator's request:

| Item | Change | Test |
|---|---|---|
| Four clocks of damage over time (streams game time % 20, heat `tickCount` % 20, pools every 12, crack hazards every 20 from their start) fell inside each other's damage cooldown | one burn clock (`BURN_EVERY` 20, game time) in `passiveTick`, one summed hit per victim per pulse (each kind once); pools 5 every 20 (were 3 every 12), counted to 5 burns, then gone; the hazards keep their zones with no pulses of their own (see "The burn clock" above) | `burnsShareOneClock` (new: stream + heat + pool = 10 a pulse, 20 apart, none lost); `lavaPoolEveryPulseLandsAndOutlivesItsAttack` (5 burns, 20 apart, gone after) |
| `ShellGuard` ran at the default priority | `@SubscribeEvent(priority = EventPriority.LOWEST)`: the shell takes the final number after other mods (since B1 Task 12: no `ShellGuard`; the shell's cut is `MagmaTitan.reduceFinalDamage`, inside the safety net's step `CelestialBoss.finalDamage`, see LANE-GUIDE §3.11) | |
| The hit that breaks the shell had all of it halved | `shellTakes` halves only `min(damage, shellHp)` and passes the rest in full | `shellBreakingHitPassesTheRestInFull` (new: 5 left, a 48 hit costs the bare 48 hit's loss less 2.5) |
| The charge checked only its middle and front edge | `fistSlide` checks both side columns (± half its width) every step: ground (no drop past 2), no lava or water (`sideHolds`) | `fistChargeStopsBeforeLava` extended: a lava shore under its right side alongside the way stops it at 2.5 (not 4), neither side ends over lava |
| Magma could crack under an airborne player | `crack()`'s creature check reaches 3 blocks up (`new AABB(up).inflate(0.1, 0, 0.1).expandTowards(0, 3, 0)`) | `cracksOnlyIntoOpenGround` extended: a player 2 blocks above a column, no magma under it |
| `streamsSurviveAReload` could pass on the first titan's zones (41 ticks against a 23-tick wait) | it counts only zones made after the reload (the old zones' UUIDs set aside) | itself |
| The Storm's `strikeRodsIn` clamp had no assertion | `strikeRodsIn(5)` gives `rodNextStrike() - now >= ROD_WARN` | `StormTitanTests.rodStrikesPowerNothingAndSkipABrokenRod` |
| The notes said the brood's Weakness only slows shell breaking | corrected: Weakness I is a flat -4 to melee, so with a weapon of 4 or less it stops it for its 3 s (moveset and trap 7) | |

`shellHalvesTheLossAndBreakingItStaggers` asserted "a plate fell off" after every hit; with more players in its batch
(the health scaling: a bigger shell, hits divided by the damage scale) one 40 hit did not always take an eighth. It
now asserts that some plate fell before the shell broke (when it took more than one hit). The new shell test runs in a
batch of its own (`magma_shell_break`).

### Fix round (from the stage-b review)

Commits `86814e9` (gameplay, tests, the timings file's two new points) and `284a3ce` (the clips), after merging
`feature/bosses-2` at 51a4094. No shared file changed; only the Magma Titan's animation file and the Tide Titan's (its
trident, below) were rebuilt differently.

| Item | Change | Test / check |
|---|---|---|
| I1: streams (and cracks) lost if the titan unloads before the beat | `flowStreams` and `spreadCracks` only plan; the plan and its beat are saved while it runs (`PlannedStreams` + `StreamsIn`, `CrackPlan` + `CracksIn`, as ticks from now, so an unload that stops the titan while the level's clock runs keeps them in step with its resumed scene); `runStreams`/`runCracks` schedule every step at its time (`atTime`: at once if it has come) and run again on the first tick after a load; cells and rows already done crack again harmlessly (magma there changes nothing, `ArenaEdits.set` records nothing). A crack line's refusal hazard comes again too if the reload is before its check | `streamsSurviveAReloadInTheScene` (reload 6 ticks into the stage-3 scene: the streams flow on the beat, magma under them, they burn once the scene is over); `cracksSurviveAReloadInTheScene` (reloads before the beat and 3 ticks after it: the first crack on the beat, every planned cell on the floor magma but those under a creature); `stageThreeStreamsBurnAfterTheScene` and `streamsSurviveAReload` unchanged and green |
| M1: the burn pulse against the 10-tick cooldown | pulses through `strike`; a swallowed burn retried once as its victim's cooldown ends (within 10 ticks); a pool counts a burn only where it landed or no one stood in it (its zone may stand one pulse longer); a designed hit right after one of its burns clears that burn's cooldown for its target (`strike` override) and lands in full. The Herald's `strikeOnce` (stars lane) retries on each following tick through `later()`; a burn has no attack run, so the retry waits for the cooldown to end in `passiveTick` instead (one try, never in a scene) | `meteorJustAfterAPulseHitsInFull`, `pulseJustAfterAMeteorIsRetried` (above); `burnsShareOneClock`, `lavaPoolEveryPulseLandsAndOutlivesItsAttack` unchanged and green |
| M2: feet off the ground in standing poses | the legs are straight at rest (reach 21.51, rest 21.51), so a pelvis raised at all lifts planted feet: the rear-ups (meteor, eruption, flame_breath, lava_geysers, cataclysm, the intro's roar and slam) keep the pelvis 0.4-0.9 under rest and get the height from the trunk (body and chest pitched 2-3 degrees further back); the fire geyser's uppercut rises onto its toes (`tiptoe`: the foot pitched 12 degrees about the sole's front edge, the ankle raised 2.0), its heels down before the stance slides back; `_transition` steps into the new stance one foot at a time (right 3-7, left 7-11) and rears up with the pelvis at -0.9 | `animkit/check.py magma_titan --every 1`: lift 0.0 for meteor, eruption, flame_breath, fire_geyser, lava_geysers, cataclysm, obsidian_shell, molten_rain (lava_pool and magma_fist lift a foot on purpose); phase2/phase3 never both feet up (each foot only in its own 2.4 step) |
| M3: idle_p3's seam popped 0.55 degrees | its chest tremble runs 40 and 30 whole cycles a loop (shake's 1.7x term too: 68 and 51) | loop seams of all six loops 0.000 (were idle_p3 0.549) |
| M4: death points typed twice | `DEATH_KNEE` (-9.2, 1, 5.3: the measured knee) and `DEATH_FIST` exported as `death_knee`, `death_fist`; the script solves the fists there strictly and asserts both knees within 0.5 (horizontal) and 1 (height) | the build (knees 0.04 and 0.21 off) |
| M5: `solve(ground=)` unchecked, the strict check blind to later keys | `solve` iterates (8 at most) until the lowest corner is within 0.02 of its depth and asserts 0.05; it allows for the arm's own position channel at that tick (`arm_shift`; the stage changes' arm position keys now come before their solve); every contact is recorded and measured again in the finished clip (`check_contacts`, from `finish`, after the shrug), strict ones asserted | the build: every contact's final error 0.00-0.12, every grounded corner within 0.02 (the stage changes' strike was 0.31 off before) |
| M7: crust plates in mid-air after a kill | the fall reshape goes through `laterUnlessRemoved` | (the intro tests) |

Sheets of every changed clip looked at; the changed attacks, the stage changes, the intro and the deaths re-shot
(`-PshowcaseOnly="boss2_magma_titan_(meteor|eruption|flame_breath|fire_geyser|lava_geysers|cataclysm|phase2_t|phase3_t|intro_t|death).*|anim_check.*"`
with the Tide's two attacks, backed up in `run/screenshots/titans_review_b/`; `[AnimCheck] PASS: 6767 frames`) and
looked at: the rear-ups read as before with the feet down, the uppercut stretched up, nothing else moved.

**Limb overlaps left in** (the check's clipping, per stage): the arms sink 1.4-8.7 units into the chest where they cross
or beat it: the shield guard of obsidian_shell (8.4 at t4), the chest-beats of the intro and phase2 (8.7, 7.9), the
stagger's slumped forearm (7.1), the slams' held fists (5-6). Most of it is the smouldering shoulder boulders (and in
stage 2-3 the magma rocks on the arms) on the arm's pivot pressing into the hump and the chest plates, which reads as
the boulder pushed against the body; the shrug moves them out only for raised arms. Seen in the sheets and the shots
and left; a model change (smaller boulders, or the boulders on the chest) is for phase 3 if wanted.

### Gotchas

- **The working copies are CRLF here** (`core.autocrlf`): a Python edit that replaces "\n"-joined text finds nothing in
  most files (some files written earlier are LF). Replace with the file's own line ending. Long heredocs with Python in
  the Bash tool sometimes failed to parse: write the script to a file.
- **`-PwriteTimings` rewrites every timings file** (line endings): restore the others one by one, not with
  `git checkout tools/art/timings/` (that reverts your own new file too, as happened once here).
- **`ZoneGround.groundY` passes through lava** (it is not standable) and returns the floor under it: a ground check
  alone lets a charge or a zone onto a lava pool. Check the fluid at the surface found, for a sliding boss at its middle
  and at its front edge (`fistSlide`, `wet`).
- **Vanilla magma hurts only moving entities** (`stepOn` from `Entity.move`, not sneaking, not fire immune, no Frost
  Walker): GameTest players never take it. A real player's 1-damage hit starts the 10-tick damage cooldown, and a
  designed hit right after lands for 1 less (it lands: `strike` is true).
- **`runAfterDelay(delay, ...)` reads the delay when it is registered**: a tick known only at run time (a scene's beat)
  must be found with `onEachTick` polling.
- **`onEachTick` callbacks run in registration order**: a heal registered first hides the damage from a check
  registered after it (the cataclysm test's ultimate check had to come first).
- **A display's position interpolation setter is private** (`Display.setPosRotInterpolationDuration`): the shell's
  plates, moved with `setPos` each tick, step at 20 Hz (fine for a slow titan; stage b can replace them).
- **The showcase's `tp` sets the feet**, the spectator's eye is 1.62 above: a close-up of a 0.6-block minion needs the
  feet under the floor (the first take of the brood's close-ups looked over it at the horizon).
- **The scratchpad is the coordinator's**: name your files with the lane (an earlier `sc1.log` there was another
  session's).

**Stage b (animations) gotchas:**

- **A fist on the ground is its lowest corner, not the middle of its underside.** A 15-unit fist turned 30° reaches
  ~4 units lower at a corner than at its underside's middle: the first slams solved on the middle buried the fists 6-10
  units. `solve(..., ground=d)` measures the lowest corner of the solved fist's box and moves the target until it sits
  `d` into the ground; a script that measures the lowest corner of each fist through every clip found the loops'
  buried fists too (the walks' backswing, stage 3's crouch).
- **Long arms and deep crouches: the elbows fold.** With fists that hang to the knee, a crouch of 7-9 units plus a
  pitched trunk puts the shoulders so low that a fist on the ground 2 blocks out needs the elbow bent 100°+ (a
  hammer-down, not a slam). Crouch less and strike farther out; `rk.reach` also needs a guess near the answer (a guess
  80° off missed by 1.5-2 units; a second solve from the first answer settles it).
- **Raised arms flip `rz`, and a sideways spread is about `rz` alone.** As the Frost and Storm notes say: past about
  110° raised, a positive z on the right arm swings the fist inward (the first molten-rain "V" crossed the forearms
  over its head, 18 units deep); the spread needs a negative z. And with GeckoLib's order a sideways spread is z ≈ 80
  with x ≈ 0: (-40, 0, 70) points the fist forward and inward, not out (the first phase3 roar and intro burst).
- **A burn clock moves the first burn.** With every burn on game time % 20, a pool's first burn comes 1-20 ticks after
  its impact: `lavaPoolOutlivesItsTarget` (checked 3 ticks after the attack's end) failed once; checks on pools wait a
  full `BURN_EVERY` after the impact.
- **Bash heredocs with Python again:** an apostrophe inside a heredoc'd script ("the clip's") broke the parse twice;
  the scripts went to files in the scratchpad.

**Stage-b review gotchas:**

- **Straight legs at rest.** The titans' legs are fully stretched in the bind pose (reach 21.51 against a rest length of
  21.51 for the Magma Titan), so any pelvis raise, a stance spread or a pelvis turn lifts planted feet off the ground.
  Rear up with the trunk, keep the pelvis a margin under what the stance allows, or rise onto the toes.
- **The bake's key reduction moves planted feet a little.** `Clip.bake` simplifies rotations to 0.35 degrees: across a
  leg's three bones that lets a sole drift up to ~0.07 units where the authored pose has it exactly on the ground. The
  intro's crouch shows 0.05 at its tick 4 (the check prints 0.1; authored 0.0); the fire geyser's first take showed
  0.065 until its heels came down before its stance slid back (overlapping motions curve the channels).
- **Reloading a mid-scene titan in a test:** the GameTest floor's stone is at helper y 1 (a titan at y 1 stands in
  it), and the new titan's scene start is put back as long ago as it has run, so beat checks against `sceneStart()`
  still hold after a reload.

### Effects (stage c)

Fx 2.0 for the Magma Titan, after the Storm Titan's (same worktree and branch). Its lava is drawn; particles stay as
accents (a few lava pops and smoke puffs), every block display of stage a/b is gone but the intro's standing crust (the
heap it wakes in, which jolts on the heaves).

| Move / moment | What it draws |
|---|---|
| `meteor` | each meteor a molten boulder (a lava bomb of size 1.1: past `DebrisPainter.BOULDER` it draws three crusted basalt lumps round its glowing core and a trail of 12 embers) thrown down on a slant from 5 off and about 10 up, landing on the tick its hit does (`lavaBomb`: the fall is closed form, its landing tick read off `Fx2Shapes.debris` and its start delayed to match); on landing a splash of lava over its circle (32 ticks) and 10 molten gobs flung out |
| `eruption` | a ring of lava surging out over its circle (a lava pool with a hollow middle), molten gobs and rock flung out, then rings of lava jets bursting up behind it 2, 4 and 6 blocks out, 3 ticks apart (3, 5, 7 tubes) |
| `flame_breath` | 8 ticks before its impact heat and embers rise over the cone (density 3); from 3 ticks before, every 3 ticks, four short tongues of flame (turbulent tubes of dim orange light, 6 ticks each) lick out of its maw (`BREATH_MOUTH`, exported `breath_mouth`) to random points over the cone it showed, so the fire flickers; stopped if the breath is cut |
| `magma_fist` | the punch: a splash of lava over the punch circle, molten gobs and rock flung; the crack line is a surge of lava (`crackSurge`: a lava wave 1.4 high, 1 each side, a block a tick) breaking out at the circle's rim and running along the line; embers rise off the line for its magma's 200 ticks |
| `fire_geyser` | 8 ticks before, the ground under the flier bubbles (a small lava pool); 3 ticks before the impact a churning jet of lava with a sheath of fire shoots up from the ground under it, its head at the flier on the impact; gobs fall back round its foot, a splash there; the pool and the jet stop if the attack is cut |
| `lava_pool` | each pool its lava (a lava pool, molten under a drifting crust, shedding embers), drawn longer than its zone can stand (it never shrinks while it burns) and stopped with it |
| `obsidian_shell` | parts of the model (below); as it rises the lava under its feet crusts over and embers rise; each plate that falls bursts into obsidian shards (rock debris tinted 0x2A1C3A) and a gob or two of lava; broken, a burst of shards and gobs off it |
| `lava_geysers` | 9 ticks before, each circle bubbles (a small lava pool); 5 ticks before (`GEYSER_LEAD`), a churning jet of lava (`TURBULENT`, 5.5 high, full on the impact) and a thinner one beside it shoot up out of each, spray thrown off their heads, a splash at their feet; they stand 7 ticks past the hit and drop; pools and jets stop if the attack is cut |
| `cataclysm` | while each set's warning fills, a glowing seam along each fissure (a lava wall 0.3 high) until its wall rises; 5 ticks before each set erupts, a wall of lava rises along each of its fissures (3 high, `Fx2.wall`), standing at full height on the eruption and falling back within 9 ticks of it; molten gobs flung up along each; seams and walls stop if it is cut |
| `molten_rain` | each glob a lava bomb (size 0.6, from about 7 up and 3 off) landing on its hit's tick; a splash in its circle (a pool of 1.35, 34 ticks) and 5 gobs |
| stage 2 cracks | as the magma runs out, a low surge of lava runs along each crack line with it (a lava wave 0.8 high, the cracks' pace); then heat and embers rise over the cracked arena (an embers volume round their middle, as far out as they run, density 0.9), made again when it ran out or after a reload |
| stage 3 streams | each segment a molten channel: a thick tube of lava (radius 0.95) half sunk in the ground (0.55), so a strip about the stream's width shows, its crust drifting; flowing out segment by segment from the inner end (each once the one before has filled, a block a tick, as the magma rows run); made again when gone |
| the heat (stage 3) | each burn pulse an embers volume where it stands (its aura's radius, density 1.6), the last pulse's stopped as it starts: embers and heat haze round it; the ring of flames thinned to an accent |
| stage change | its own burst (an override of `stageBurst`): a ring of lava surging out to the shockwave's reach, rock flung up; on the beat its fists strike (`fistsStrike`: a splash of lava and gobs at each) |
| intro | the crust stands (Fx displays, they jolt on the heaves); on the first heave lava wells up round its feet under the plates (a pool), and on each heave lava spits out through the cracks (thin lava tubes arcing out to its sides and behind it); on the burst the plates go and the crust flies apart as molten rock (rock and lava-bomb debris to its sides and a little back, clear of the card) and a ring of lava runs out round it; the slam: splashes at both fists and a ring of lava round them |
| death | the knees: chips of the ground; the fists: a splash of lava at each; the crumble: a pool of lava it sinks into (`DEATH_POOL_RADIUS` 3.2, to the scene's end), rock and molten gobs flung out round it, embers rising (no spikes, no displays) |
| hiding | a jet of lava bores along the opened line |

**The lava wave seen from ahead** (shared look, `Fx2Shapes.wave`, lava only): its nose now bulges in heavy lobes along it
(two noise octaves, stronger: a lumpy front, not a straight slab) and its crust breaks up at the nose: plates of crust
carried over the front and rolled down its face, torn apart, the molten core glowing between them, melting back in as
it slumps. Horizontal only: `waveCrestTop` (the hit's vertical reach) and every pinned hit value are unchanged.

**The obsidian shell as parts of the model.** `tools/art/titans/magma_titan.py` builds eight `shell_*` bones after every
base bone (a breastplate and a back shield on the chest, pauldrons over the shoulder boulders, tassets over the thighs,
vambraces over the forearms; crying-obsidian shader `shell`: big glassy facets, violet tears, lava in a few cracks),
kept out of the base cubes' baked AO like the stage parts (the model looks as before with them hidden). The texture grew
to 512x256 (png 1024x512); the stage textures were regenerated (`gen_stages.py`: only the Magma Titan's changed); the
animation file is byte-identical (no clip keys the shell). The titan syncs how many plates stand and when they rose
(`SHELL_SHOWN`, `SHELL_ROSE`); `CelestialBoss.toggledBones()`/`boneShown` (new, shared) let `BossRenderer` show that many,
growing in over 8 ticks, the last falling first. They turn with the body, so the shoulder plates dropped in stage a are
back. A reload shows the plates the shell has left at once. `titans/validate.py` counts `shell_*` cubes apart from the base
cubes (at most 40; 26 now).

**Hits.** The crack line's hit is the surge's own front (`Fx2Hits.waveSweepBox` + `waveHits`, the guide's recipe; the
hand-rolled "stretch so far" line is gone): each tick what the front swept since the last, no higher than its crest drawn
there. The geysers hit up the column of their drawn jet (`Fx2Hits.tubePoint(jet, tubeHead(jet, GEYSER_LEAD))`, 5.5 on the
impact; `enemiesInColumn`) and the fissures up their drawn wall (`Fx2Hits.wallHeight`, 3 on the eruption): a player
hovering or on a pillar over them, under the drawn lava, is hit now (a zone alone reached 2.5). Damage numbers and the
hazard/blow classes unchanged.

**Tests added** (MagmaTitanTests): `crackSurgeHitsFollowTheSurge` (a block a tick; hit as the front sweeps over, not
before or after; a block up hit, 3 up not; nobody beyond its end or beside it), `geyserJetsReachUpTheirColumn` (a flier 4
up hit, 8 up not; the jets shoot up before the impact), `fissureWallsReachUpTheirWall` (2.7 up hit, 4 up not),
`effectsStartAndStopWithTheirAttacks` (the flames before the impact, stopped by a stagger; each pool's lava, gone with the
pools at a stage change; nothing left once it is gone), `shellIsPartOfTheModel` (hidden, grown in, a plate hidden per
eighth lost, all gone when broken), `longEffectsReachLateJoiners` (the streams' lava reaches a late joiner at its age),
`stageThreeMixHoldsAtHigh` (budget below). Changed: `introCrustBurstsAndClears` (the burst throws rock debris),
`deathCrumblesInStepInBothModes` (the pool and the flung rock on the crumble's tick, nothing left after).

**Budget.** The real stage-3 mix (`stageThreeMixHoldsAtHigh`: streams, the cracks' heat, its heat, pools standing while
the molten rain falls, then the cataclysm; 8 moments, a fighter 8 blocks off) costs at most 74k of the 70k at high, under
the 77k where the budget starts lowering: nothing lowered (the cataclysm's 12 walls and seams with the 12 stream tubes are
the peak). The shared `bossStageThreeMixesHoldAtHigh` Magma entry is now its own effects.

**Showcase.** `-PshowcaseOnly="boss2_magma_titan_fx.*"` (`magmaFxShots`: 45 shots, every attack at its windup, impact and
peak, wide and from a fighter's eyes, day and night; the shell rising, losing a plate, broken; the stage-2 burst, the
cracks' surge and heat, the streams flowing and standing, its heat from inside), with the full tour, `fx_gallery_lava_*`
and the AnimCheck (`[AnimCheck] PASS: 6850 frames watched`); every shot looked at. Fixed from the shots: the breath's light
was a white screen for a camera inside the cone (dimmer colours), the geysers' eye shot stood inside a jet (moved).

**Known limits.** The breath's tongues are light tubes (no flame texture): they flicker and churn, but up close inside
the cone they still glow over the view. The stream channels show their tube joints where segments bend. The
meteors' trails are short (their fall is 16-20 ticks). The cracks' surge is low (0.8) and mostly hidden by the stage
card in its scene.

**Shared files touched (stage c, Magma):**

| File | Change |
|---|---|
| `boss/CelestialBoss.java` | the hooks `toggledBones()` (default none) and `boneShown(bone, partialTick)` (default 1) |
| `client/BossRenderer.java` | `preRender` shows, hides and grows a boss's toggled bones after the stage parts (a no-op for every other boss) |
| `client/fx/DebrisPainter.java` | a `ROCK` piece with a colour is deepslate in that colour (without one as before) |
| `core/Fx2Shapes.java` | the lava wave's lobes along its nose and its crust breaking at the nose (horizontal and crust only; `waveCrestTop` and every pinned hit value unchanged) |
| `client/Showcase.java` | `magmaFxShots()`, `magmaFx(...)`, one call in `magmaShots()` |
| `test/Fx2PaintTests.java` | the Magma entry of `bossStageThreeMixesHoldAtHigh` is its own effects now |
| `tools/art/titans/validate.py` | `shell_*` bones counted apart from the base cubes (at most 40) |
| stage textures | `gen_stages.py` re-run for the bigger atlas: only the Magma Titan's four stage PNGs changed |
| `docs/bosses2/LANE-GUIDE.md` | §3.10 "Added in stage c" (the toggled bones, the tinted rock, jets and walls that hit up their drawn height, the budget note) |

### Fix round (stage-c review)

The review rated the lane ready after fixes. What changed, item by item, with its test:

| Item | Change | Test |
|---|---|---|
| Flag bits | `CLOSING` moved to bit 11 (Stars holds 7 with `SPREAD`); `TURBULENT` on 12; `Fx2.FLAGS`, `QUALITY_BITS` public; the allocation table in LANE-GUIDE §3.10 | `Fx2Tests.flagBitsAreDistinct` |
| Tempest gaps | the ring split at the gaps' exact edges (`tempestArcs`), arcs of at most 5 blocks | `tempestArcsAreItsHitRing` (3600 angles, 5 gap angles, 4 radii: drawn exactly where it hits) |
| Early ends | `attackEndedEarly()` copied from the Stars lane verbatim; `endAttackFx` stops a cut attack's `attackFx` (the spear's lance, the geysers' pools and jets, the cataclysm's seams and walls, the fire geyser's pool and jet, the breath's flames), a finished one's run out | `cutAttacksStopTheirEffects` (Magma: a geyser cut, a cataclysm cut), the spear cut in Storm's `effectsStartAndStopWithTheirAttacks` |
| Stage-burst hook | `stageChangeFx` gone; both titans override the protected `stageBurst`, as every lane does | (the stage tests) |
| Unshot scenes | the intro, the death and the Storm burst of both bosses shot (below) | |
| Magma budget | the heat's last volume stops at the next pulse; the seams stop as their walls rise; glob splashes 14 ticks, meteor splashes 32; stream tubes without the hot band; the cracks' heat at density 0.6 | `stageThreeMixHoldsAtHigh` with four players (4 pools, 4 aimed globs a volley, a second set of pools under the cataclysm): at most 63.8k at high, 44.4k at medium, 34.7k at low, each under its budget |
| Lava particles | every vanilla `LAVA` particle gone from the Magma Titan (the checkered squares): `ambientParticle()` is `DRIPPING_LAVA`, the accents are its Fx lava | (shots) |
| Cloud | `Fx2.Material.CLOUD` with its own sprite `fx_cloud` (billows lit from above, slate): the eye wall, the intro knot; a cloud volume is storm rain under a dark slate gloom (the storm, the tempest) | `kindAndMaterialIdsAreSafe` (id 6) |
| Daylight bolts | `BoltPainter.daylight`: by day a wider glow and a dark rim round the core; the night look unchanged (after the merge one daylight for every painter, `FxPainters.daylight`, and the rim tinted from the bolt's colour: LANE-GUIDE §3.10, Daylight) | (shots) |
| Chain | glow 0.75, core 0.13, 18 ticks, a bolt where it lands | (shots) |
| Storm stage burst | 5 bolts from the sky on the shockwave ring | `stageThreeBoltsFitThePlainScene` counts only the call's bolts |
| Turbulent jets | `TURBULENT` in the tube's shape (looks only); the geysers two jets each with spray, the fire geyser | `shapesStayInsideTheirBounds` |
| Flickering breath | short turbulent tongues every 3 ticks, denser embers | `effectsStartAndStopWithTheirAttacks` |
| Small surge lobes | the lava wave's lobes and nose plates scale with its width (horizontal and crust only; every pinned hit value unchanged) | `Fx2Tests.hitFrontsAreUnchanged` |
| Meteor | a molten boulder: crusted lumps round the glowing core, a longer trail | |
| Hit with the sent spec | every hit that reads a drawn shape reads the spec its handle returns (`BossFx` seeds a spec without a seed, and the crest, the wobble and the churn vary with it): the crack surge seeded before it is sent and taken from its handle, the geysers' jets, the cataclysm's walls, the eye's wall; the eye wall's golden test on a fixed seed; the rule beside the hit recipe in LANE-GUIDE §3.10 | `MagmaTitanTests.hitsReadTheSpecsAsSent`, `StormTitanTests.eyeWallHitsReadTheSpecAsSent` |
| Minors | the fire geyser's jet 3 ticks before its impact; `GEYSER_LEAD` 5; jets and walls fall back 7-9 ticks after their hit; the eye wall's wobble under its band; `geyserJetsReachUpTheirColumn` at the head -0.3 and +0.6; docstrings; dead code; `validate.py`'s per-model `toggled` prefixes; the scene points exported (`clap_hands`, `intro_*`, `death_*`, the shell plates) | |

Budget numbers (the real mixes, nothing lowered, each under its budget): Storm 47.8k at high, 32.0k at medium, 21.5k at
low; Magma's four-player worst case 63.8k, 44.4k, 34.7k. Not done: a cloud ceiling (a coarse sheet is still over the
budget), volumes that know roofs (noted in §3.10), a shared `attackFx` helper (left for the merge, beside Stars' own).
Still weak on the fix round's shots: a cloud funnel's top is a hard rim, so the intro's knot and the eye wall seen
from above read as a slate tub (from the ground, inside and outside, the wall reads as cloud); the crack surge seen head
on is a smooth glowing wedge (its lobes show from the side only); the breath seen from in front of it is pale puffs.

Shared files in this round: `core/Fx2.java` (flags, CLOUD), `core/Fx2Shapes.java` (TURBULENT, the closing wobble, the
lobes' scale, STORM_RAIN, CLOUD's volume style), `client/fx/SheetPainter.java`, `VolumePainter.java`, `BeamPainter.java`,
`BoltPainter.java`, `DebrisPainter.java`, `FxSprites.java`, `FxRenderer.java` (one line: the daylight), `client/FxShowcase.java`
(`cloudsAndChurn`), `boss/CelestialBoss.java` (`stageBurst` protected, `attackEndedEarly`, `stageChangeFx` gone),
`test/Fx2Tests.java`, `test/Fx2PaintTests.java`, `tools/art/fx/gen_fx_textures.py` (`fx_cloud`; every other sprite
byte-identical), `tools/art/titans/validate.py`, `docs/bosses2/LANE-GUIDE.md`.

### Second fix round (re-review)

The re-review rated the lane ready after small fixes, all inside it. What changed, with its test:

| Item | Change | Test |
|---|---|---|
| Effect cap | `holdsAtHigh` fails a mix with more effects running than `FxStore.MAX_PER_ENTITY` (64) and keeps the most; the Titans' tests want at most 56. The rain's glob splashes keep 3 gobs for 24 ticks, a lava bomb lies 6 ticks after it lands (its splash takes over), a stream's lava is one tube over every two segments (6, not 12): the molten rain's worst moment from 65 effects to 39 | both `stageThreeMixHoldsAtHigh` |
| Worst case | the pools then the meteors on four players (k 24 to 31, three volleys' splashes) added; the meteors' splashes 20 ticks with 6 gobs (they cost 41k at low before); both tests seed the boss's random draws as each attack and stage change starts (`MagmaTitanTests.seeded`) | Magma `stageThreeMixHoldsAtHigh` (12 moments) |
| Cloud | a cloud funnel's top frays (`Fx2Shapes.funnel`), it dissolves by its erosion and thins edge-on (`SheetPainter.bodyColor`), lighter tops, depth only where opaque, square 5-block billows shrinking with a closing wall (at most to half); the intro's knot is three offset whirls turning against each other, dissolving as it wakes | `Fx2PaintTests.cloudFunnelFraysAtItsTop` (top row at most 0.15, mid height at least 0.9, foot whole; every other funnel's body bit for bit; the hit ring unchanged) |
| TURBULENT | swell 0.36, lumps 0.22 (was 0.2, 0.13), bounds 1.71; turbulent tubes on a finer grid (the breath's tongues smooth) | `shapesStayInsideTheirBounds` |
| Fire geyser | no sheath of light (a glass capsule by night): gobs thrown up round the jet instead; a rim-lit sheath can come with the Stars lane's RIM mode at the merge | `cutFireGeyserStopsItsJet` |
| Breath | thinner tongues on the finer grid; a fade near the camera is left for the merge (the Stars lane's near-fade) | (shots) |
| Surge head on | molten spray flung ahead off its nose; vertical crest jitter left out (it would move the crest its hits read); the T1 lane's `WaveLipPainter` could take lava at the merge | (shots) |
| Tempest | arcs live `TEMPEST_RING_EVERY + 2` ticks (at most 3 degrees off the hit's gaps) | `tempestRingIsDrawnAtItsGaps` (every arc sent on a ring tick ends on the edges `tempestArcs` gives for `tempestAngle`) |
| Minors | `Fx2.FLAGS` lists the constants, `KNOWN_FLAGS` public and checked to be their union with the quality; a big lava wave's lobes and torn crust exactly as before (frequencies 0.42 and 1.1, the finer tearing only under about 6 wide); the seams' cut tested before the walls rise | `flagBitsAreDistinct`, `cutAttacksStopTheirEffects` |

Measured, the most over 8 runs (seeded; runs still spread a few thousand with tick timing): Storm 60.2k at high, 38.5k
at medium, 25.1k at low, 37 effects at once (the tempest's two sets of arcs cost most of the 10k more than before); Magma
60.4k, 44.0k, 35.5k, 44 effects at once.

### Effects polish pass (after the four lanes' merge)

- **The crack surge head on** (shared: `WaveLipPainter` for lava): a molten curtain drapes over the surge's nose, its
  crust breaks into dark plates along the top, embers fly forward (`magma_fist_surge_head_on`: no longer a smooth glowing
  wedge). The stage-2 cracks' surges have it too; their scene shot is framed clear of the stage card
  (`cracks_surge_framed`: the surges run under the card in the scene, by design, the cracks being the scene's).
- **The breath is a torrent of fire** (second polish round, review A1 and look B1; the first round's 20 re-spawned
  light tongues cost 81-88k at high in stage 3 with four pools standing, and no mix test saw it): two wide layers of the
  new `FIRE` material (`breathTorrent`: a churning outer torrent widening to `BREATH_SPREAD` of the cone's width, a hot
  core along `BREATH_CORE_REACH` of it), leaving the maw `BREATH_LEAD` before the impact so the head reaches the cone's end
  on it, standing through the breath; its detail is the material's (flame noise rushing along it, white-yellow at the maw
  through orange to red); embers at density 2.5 (`BREATH_EMBERS`); a camera standing in the cone is still in the fire
  (35 %). Its smoke: the fire's own smoke band was a glassy hull round a camera in the cone and a glassy blob from the
  side by day; the third round's soft `CLOUD` funnel over the far end read as a flat black fin from the side by day and
  a dark slab with a hard lower edge from inside. Since the fourth round it is one vanilla campfire puff every
  3 ticks over the far end and the upper edge of the fire (`breathSmoke`, `BREATH_PUFF_*`: from 0.6 of the reach on, 2.4
  or more over the floor, drifting up and fading; the level's random, not the boss's), and the fire's ramp ends in a dark
  ember going out (no hard end). Fourth round, review I1: the breath's drawn fire lies flat inside its cone
  (`breathFire`, `Fx2.SHALLOW` tubes: the outer torrent leaves `BREATH_JAW` under the maw and runs to the cone's reach,
  `BREATH_SPREAD` 0.62 of its width there; the core `BREATH_CORE_SPREAD`): past the titan's front its top stays at most
  3.0 over the floor and its lumps at most half a block past the cone's sides (`breathFireStaysInItsCone`, stage 1 and 3);
  the hit is unchanged. `stageThreeMixHoldsAtHigh` casts it over four standing pools: see LANE-GUIDE §3.10's table (red
  on the tongues).
- **Meteors with long trails**: each starts 10 ticks into a longer fall from higher up (`METEOR_PREROLL`, started in its
  past), already falling fast as it shows; its trail is a continuous tapered fire streak fading to smoke with its embers
  in it (second round, `DebrisPainter.streak`: it was a row of dots); it still lands on its hit's tick.
- **Streams without pinches**: each tube reaches 1.1 past its joints into its neighbours (`STREAM_JOINT`), down to a
  third at a sharp bend (second round: a rounded end poked out of the channel there).
- **The crack surge's curtain** drapes over the whole nose (second round: it hung from the tip, inside the bulge).
- Budget (`MagmaTitanTests.stageThreeMixHoldsAtHigh`, four players): see LANE-GUIDE §3.10's table.

## Open for phase 3 (the Titans lane)

The reviewer's list at the lane's end (after the Magma Titan's stage-b review), with what this lane left open itself:

1. **Fx 2.0** for all three titans (the sections "Effects for the effects pass"), and the Magma Titan's obsidian shell as
   parts of the model instead of block displays moved at 20 Hz.
2. **Balance:**
   - poise against the 8 % cap (lane guide §9: one capped hit exceeds the 6 % poise);
   - Magma: the molten rain deals 49 to a player standing still, a lava pool 25, all damage over time at once up to 11
     a second;
   - the Tide's tsunami is easier to clear by swimming up than by jumping;
   - fight lengths within ±20 % of 1.1.0.

   Since B1 all four are decided: PHASE3.md "Balance", BALANCE.md Tasks 23 to 26 and 33.
3. **Hazard damage is blocked by shields** (every hit is `mobAttack`): decide on a shield-ignoring hazard damage type,
   framework-wide (the burn clock, the streams, the pools, the Storm's strikes, the Tide's currents).
4. **`passiveTick` keeps running during a stagger** (the Magma Titan's heat and burn clock, the Storm's strikes).
5. **Storm:**
   - two Storm Titans in one level save each other's storm as the weather;
   - the lightning rod in the port pass (newer versions add weathering copper parts);
   - a sky strike and a rod strike within 10 ticks of each other: the second is swallowed;
   - the flakes were seen once only (`arenaChangesOffFallsBack`, `stormDashRuns`).
6. **Tide:** the drain's edge cases with chunks unloaded; a waterlogged slab keeps its water.
7. **`groundingPulseWithoutOwnAntiAir`** needs a test boss of its own once every lane is merged (no unconverted ground
   boss is left).
8. **Animation:**
   - the Frost Titan's `_transition` lifts both feet at once and holds them off the ground until the strike (the same
     pattern the Magma Titan's had; fixed there by stepping one foot at a time and rearing up with the trunk);
   - walk strides are not corrected for `stageSize`: the feet slide 8-16 % in stages 2-3 (the Frost Titan too);
   - move `solve(..., ground=)` (and the Magma script's `check_contacts`) into `animkit.rig`;
   - bosses with blend 0 could adopt `SpinningBone` and blend 5;
   - the shared Euler helper (another lane's): the Tide's local `near` turns only the two solved trident keys that
     the scan flagged. Applied to every solved trident turn, the same rule would shorten the whirlpool's biggest step
     (209 to 98 degrees) and its stage changes' (188 to 172) but lengthen the water jet's (71 to 119) and the rising
     tide's way back to rest, because the clips' fixed end keys then lie on the other branch: the shared helper should
     choose the branch with the following fixed keys in view;
   - the Magma Titan's limb overlaps (the shoulder boulders against the chest, "Limb overlaps left in");
   - the bake's 0.35-degree key reduction lets a planted sole drift up to ~0.07 (the Magma intro's tick 4: 0.05).
9. **Pulls:** `SafePush.walkablePull` should replace the Tide's `WHIRL_PULL` 0.09 and the Storm's eye pull (on land the
   cap is 0.0733).

## Phase 3: the animation round (lane T, branch `feature/bosses-2-titans`)

The brief's lane T items (P3-C), in order. `tools/art/animkit/` changed additively: lane SE's files rebuild
byte-identical (every `tools/art/bosses/` script and `gen_stages.py` run, `bosses/validate.py` 0 errors).

**0. A build fix found first.** `titans/build_all.py` painted the Magma Titan's texture unlike its own script (13056
pixels): each titan wraps the painter's AO once per process to keep its hidden parts out of its base cubes' AO, and only
the first wrapper took (the Frost Titan's, blind to the shell plates). build_all now puts the plain AO back and installs
each titan's own wrapper before painting it (d5d0554e).

**1. Euler for every titan** (9f678b83 animkit, 803573cc Tide, 5e6414b3 Frost, 7b68f1ed Storm, 9737d4bc Magma).
- `euler.keys(c, bone, keys, rest)` with `euler.free(v)`: a solved key's triple is chosen with every fixed key before
  AND after it in view, and what the clip already sums on the channel (a stage pose); a held solved pose stays one
  triple, `k * free` scales the chosen one. The Tide's local `near` is gone; every solved trident turn goes through it:
  the whirlpool's trident turns 488 degrees over the clip (was 895; its opening step 67, was 250), phase2 665 (698),
  phase3 620 (653); the water jet (71), the throw and the rising tide keep theirs.
- `rig.Legs.apply(..., continuous=True)`: the leg IK through `euler.track` (its grid solves cached apart, so the other
  channels bake bit-identical); `euler.settle` last in every clip (intro "end", held death "start"); the Tide samples
  its trident chain finer (`euler.sample_finer`). No leg solve of any titan wraps today: the Frost, Storm and Magma
  files rebuilt byte-identical; the tracks guard the clips to come.
- `euler.check(..., spins=)`; `titanlib.export_anims` runs it after every export of every titans-family model, over its
  geo's rests, sparing only the model's own `SPINS` (the Storm's rings and shards; the shardling's and the wisp's death
  tumbles, per clip; none for the rest). Hand-keyed fling arms take the short path and are in no list.

**2. The Frost Titan's `_transition`** (3da1f002): both feet slid out together over ticks 6-14, both up at 10; now the
right steps 3-7, then the left 7-11, the other planted.

**3. Walk strides** (30dd95f1). The feet did not slide 8-16 %: measured against the titans' real ground speed they slid
6-38 % (Frost 32/29/6, Tide 38/35/13, Magma 30/24/34), too slow, so the titans skated forward. A titan walks
`TitanBoss.walkSpeed` = 0.98 s^2 / (1 - 0.546) blocks a tick (an attribute of 0.24: 2.5 blocks a second); `TitanAnimTests`
holds it to the game (each titan driven by its move control, within 1 %; the Magma Titan enraged too). `exportWalk`
writes `walk_speed` (model pixels a second per stage) and `stage_size` into the three walkers' timings; the walks stride
by `rig.stride(speed, size, duty, period)`, their cycles quicker so each stride stays within its crouch's reach (Frost
0.85/1.0/1.2 s, Tide 0.8/0.95/1.15, Magma 0.95/1.1/0.9): slides 0.1-0.3 % in every stage. `check.foot_slide` measures
the middle half of each contact; `titans/validate.py` fails a walk over 3 % (`SLIDE_MAX`). Tested in `test_rig`.

**4. Contacts in animkit** (117e74f1; d835f6c8, b7348f44, 97572fb6, b65efa2a). `rig.solve(..., strict=, ground=,
corners=, verify=, follow=)` and `rig.check_contacts` are the Magma script's, for every titan (the Magma file rebuilt
byte-identical through them); `rig.shrug`/`shrug_pos` replace the four identical shrugs. New: `follow` allows for what
a later step adds to the arm (the shrug), so a contact lands where it was solved in the finished clip. The check found
the Storm intro's overhead clap 4 units apart in the finished clip (fixed: the hands meet); every titan's contacts moved
by the shrug's share. Still warnings (loose contacts): the Frost slam's fists stop 4.3 short of their mark horizontally
(they do strike the ground: the lowest corner 0.8 in at the impact), the ice spikes' fist 1.5.

**5. Planted soles in the bake** (4bbe73c7; aa653090, f79168aa, b3248c18). `clip.Chain` reduces a leg's channels
together in world space: a sole on the ground stays within 0.005 of its authored spot on the bake's samples, and halfway
between samples (where frames land too) within that, or a tenth of how far it moves there. Before: up to 0.2-0.26 on a
sample (the Magma fire geyser, tick 26) and 0.6-1.3 between samples (a body dropping within a tick). Now every clip but
the deaths' break-ups and the 1.x `phase` is within 0.005 on samples and 0.007 between. Cost: the walkers' animation
files grow 1.7-1.9x (Magma 250 to 468 KB, 123 KB zipped). Tested in `test_rig`.

**6. Magma limb overlaps: no model fix.** Measured over the frames where the arms rise or cross (the chest-beats, the
guard, the slams), the deepest the boulder and its vents sink into the chest and the hump: 9.8 as built; moved out 2:
10.0; down 2: 8.5; tilted 25 degrees: 9.9; shrunk 1.5 on every side by a negative inflate (UVs kept): 7.0-8.3. The
overlap comes from the poses (the arms crossing over the chest), not the boulders' size, so the geo stays as it was;
the chest-beats got a pose fix in the quality pass. Left in: obsidian_shell's guard (the upper arms 8.4 into the chest
at t4), the stagger's slumped forearm (7.1), the slams' held fists (5-6).

**7. The obsidian shell as model parts** was done in stage c (7af31f88, "The obsidian shell as parts of the model"
above): eight `shell_*` bones shown by `SHELL_SHOWN`/`SHELL_ROSE` (entity data), grown in, a plate dropped per eighth
lost, all gone with shards when broken, turning with the body; the mechanic and its tests unchanged. Nothing to add.

**8. The quality pass.** Every clip's sheet looked at (surveys in the lane's scratch folder). Picked, and why:
- **Magma intro and phase2, the chest-beats** (a45e3c9b): the arms sank 8 units into the chest on every beat (item 6).
  The shoulders square out, up and forward through the beats (`POUND_SHOULDER`), the fists solved onto the chest with
  it: the deepest overlap 8.1 to 5.1 (intro), 7.9 to 4.7 (phase2); the beats read broader. Verdict: better, not gone
  (the forearms still cross the chest plates where they strike).
- **Storm death** (87249f02): from the last bolt (80) to the burst (96) it held one pose, and its blow-apart barely
  moved the arms (8 units) and the head (6). Now the charge builds over 80-93 (arching back, the arms straining, the
  shudder growing), it gathers itself over 93-96, and at the burst the arms are flung off out and up, tumbling, and
  fall, the head thrown up and back. Verdict: reads as an explosion now; the torso still only shrinks.
- **Frost slam, tried and dropped**: the warning "4.3 short" looked like hovering fists; measured, they already strike
  the ground (the lowest corner 0.77 in at the impact, 3.1 at the overshoot), and a solve on a nearer mark only tucked
  them in. Reverted.
- The Frost and Tide Titans got no clip of their own beyond items 1-5, which changed their big moves already (the Frost
  stage changes' steps, the Tide whirlpool's and stage changes' trident, every walk and every planted foot).

**Verified**: the suite three times in a row, 1222 of 1222 each (1217 plus the five `TitanAnimTests`); `runData` leaves the
tree clean; the animkit tests (41 then; 52 after the fix rounds below), `titans/validate.py` and `bosses/validate.py` 0 errors; every titans and bosses art
script rebuilds byte-identical. Showcase (`boss2_(frost_titan_(walk_p|phase[23]_t)|tide_titan_(walk_p|phase[23]_t|whirlpool)|
magma_titan_(walk_p|phase2_t|intro_t(40|51|56))|storm_titan_(intro_t(84|100)|death_(1|2|3|gather|burst))).*|anim_check.*`):
`[AnimCheck] PASS: 10361 frames watched`, no FAIL line; looked at: the Storm intro's clap meets (`_intro_t84`), its death
throws its arms off (`_death_3`, `_death_burst`), the Magma beats square their shoulders, the walks keep their feet.

**Still weak** (for a later round): the Magma guard and the forearms on the chest plates in the beats; the Frost slam's
fists land nearer than its mark; the Storm torso has no break-up of its own; the Tide's trident has no overlap of its
own (it is solved onto contacts, so a drag would move its butt off them); the walk cadence is quick for titans that size
(2.3-3.6 blocks a second is what they really walk).

## Phase 3: the animation round's fix round (after the review: READY AFTER FIXES)

Both lanes merged at 7f1b4712; the review's items, in order (one commit each; the walkers' foot-slide check and the
Chain fix went in before the walkers' fit, so the walks were fitted against the final check and bake).

**Important**
1. **The Void's death flash on its chest** (65367b3e). The arch began on 95-96, the tick the flash fires (deathFx's
   sphere on DEATH_STAR): the star 13.9 px off on 96, 25-26 on 97-98. The body holds the flare's pose under the flash
   for its first two scene ticks in both modes (clip 96, 97 cinematic; 96.5, 98.25 plain at 1.75x) and arches from 99;
   `star_point_check` checks every one (`flash_ticks`; 0.03 px). The hands, spines and cloak hold their kneel to the arch
   (a snap ease from the kneel had flung them most of the way there by t70). `animkit.timings`: `scene_speed`,
   `scene_tick`, `clip_tick` (Java's sceneSpeed / sceneTickOf and the inverse). Shot: `_death_collapse` (and `_plain`).
2. **The Void's veterans' intro** (706d5a2d). INTRO_STAND 33 (sceneTickOf 39, was 42 with 36); the rise retimed into
   22-33; the asserts lag-aware (Void and Herald, `scene_tick`); `VoidSovereignTests.introFollowsTheClip` asserts the
   stand shows before the cut; INTRO_STAR re-measured (0.0, 45.9, -10.5). Shot: `_intro_veteran` (scene tick 39).
3. **The Leviathan's coil** (24b5dc08, eabd0d80). The 22-26 degree bank put the curled tail under the ground Java coils
   it over (0.95 blocks at stage 1, 1.24 at stage 3). It banks 13-16 degrees and its body rides up 4.5 px as it banks;
   `coil_ground_check` asserts every tick from the swoop against 0.4 x 16 / stage size (the model is drawn at its stage
   size: BossRenderer's float is the shadow radius, not a scale, so the review's "scale 1.2" was too strict).
4. **`euler.keys`'s tests can fail** (08c33d52): margins of 10 degrees and more, a held solve turning toward the fixed
   key after, a held Free whose stage pose differs between its keys. Each of the review's six mutations now fails 1-2
   tests.
5. **`Legs.apply(planted=)` for `BodyLegs`** (bfe710ba): the body in the soles' kinematics and the chain; chains that
   share the body take turns until none adds a key. `test_body_hung_soles_too`: 0.217 -> 0.0037.

**euler_local into animkit** (ea2aa23f): the bosses' walkers key their legs through `Legs.apply(continuous=True,
shared_cache=True)` (the grid solves in the samples' cache, as euler_local did: their files byte-identical);
`bosslib.euler_check`/`spins_of` (titanlib's twin); both libs check before `json.dump`; SPINS are (clip, bone) pairs or
`()` (the Storm `()`, the Sentinel's plates in intro/phase3/phase, the Colossus's crown in phase, the minions' death
pieces and the drone's rune), `euler.check_spins` refuses anything else; `euler._product` refuses more than KEYS_MAX;
euler_local.py deleted.

**Walkers** (db483434 export and speed tests; c41eb1f2 the fit; b3e2ae9c the Sentinel's charge). walkSpeed/exportWalk
moved to CelestialBoss; the Herald, Void, Sentinel and Colossus export walk_speed (50.4/50.4/46.7/43.2 px a second) and
are held to it in game (Stars/EmpireAnimTests). Their planted feet slid 27-79 % (worst contact); now 0.1-1.6 %, each
cycle as quick as its legs reach (Sentinel 0.6/0.65/0.8 s, Colossus 0.85/1.0/1.15, Void 0.9/1.0/1.1, Herald 13/14/15
ticks), the feet rolled on their soles (`Legs.pivoted`) and held in the bake. bosses/validate.py fails a walk over 3 %.
The charge's run lifted each foot while it slid back: now lifted as it swings forward.

**Minor**: the foot-slide check measures every sole corner on the ground over the whole contact and fails on the worst
(9b6fd5dc; it found 1.2-3.4 px toe-off scuffs on the Frost/Tide/Magma stage 1-2 walks, fixed with `Legs.pivoted`);
`Chain.refine` probes eighths and each contact's edge (35953275; titans' planted clips rebaked); Magma phase2's
forearms 4.0 -> 2.0 (POUND_HIT 7 px out), Frost phase2's shin 1.78 -> 1.05 (hips back at t10); the Herald's flare sun
0.06-0.58 px at every tick (was 0.8-2.1); spinningBonesAreNeverKeyed checks 4 bosses, spinsOnItsOwn pins the state
speeds; the Titan previews regenerated and complete (deterministic); stale docs.

**Verified**: the suite three times in a row, 1231 of 1231 each (1225 plus the six walk-speed tests); `runData` leaves
the tree clean; the animkit tests (48), `titans/validate.py` and `bosses/validate.py` 0 errors; every titans and
bosses art script rebuilds byte-identical (gen_stages too) and a second `build_all.py` leaves the tree clean.
Showcase (`anim_check.*`, the Sovereign's death collapse in both modes, intro t33 and the veterans' intro, the coil,
every walker's walks, the Sentinel's charge, the Magma and Frost phase2 frames, the Herald's flare):
`[AnimCheck] PASS: 49033 frames watched`, no FAIL.

**Still open**: the walkers' cadences are as quick as their gameplay speed asks (2.7-3.1 blocks a second: the Herald
and the Sentinel nearly run); in the Sovereign's plain death the arch starts within the flash's second tick (clip 99,
the tick spans 98.25-100); the Leviathan's coil body rides 4.5 px over the ring.

### Fix round 2 (after the re-review of 1d58387c)

1. **The Void's flash covers the star for its whole life** (e27abef3). The flash lives 8 scene ticks (swells over 3,
   holds, pops over 2); the half-tick snap of the arch left it 12-27 px off from clip 99.5 on (outside its 15.2 px
   radius). The trunk now arches over 6 ticks (io) with the pelvis kept forward and the hips driven 4.8 px forward
   (the head and the arms still snap back at once); `flash_check` holds the star within the radius it has at every
   quarter tick, both modes: once swelled 4.2 px inside its edge cinematic, 1.3 px plain. The flash is not shortened.
   `DEATH_FLASH_RADIUS` / `DEATH_FLASH_TICKS` exported as "death_flash". Shots: `_death_flash_t3`, `_t5` (and `_plain`).
2. **Foot-slide tests** (35825133): the worst foot, a slide that comes back, every corner (a heel drag), corners
   touching down at different times, and a sole trembling between samples that only the Chain's eighths see (they
   stay: 0.30 px with PROBES 2, 0.012 with 8). Every mutation in the review's mutate2.py now fails.
3. **The coil hover** (c4c70c90): `NebulaLeviathan.COIL_HOVER`, exported as "coil_hover" with "stage_size".
4. **One euler cache: not done.** Without `shared_cache` the Sentinel's, Colossus's and Void's files differ by up to
   0.35 degrees (the body's rotation keys choosing other, equally good samples: within the bake's 0.35 tolerance,
   positions 0.04 px), above the 0.1 degree bar; `shared_cache` stays.
5. **The Herald's calmer walk** (7a3c14e7): hips sunk under the robe (hip to ankle 0.82 of the leg at mid-stance, was
   1.00/0.95/0.91), duty 0.55, cycles 18/19/20 ticks (were 13/14/15), the swing leaving and landing at the stance's
   speed; slide 0.05/0.56/0.61 % (was 1.6/0.8/0.3). The Void's walk stays: its feet-together frames, where a foot is
   under the hip, are the base pose (base_check).

**Verified**: the suite three times, 1231 of 1231 each; `runData` clean; the animkit tests (52) and both validators 0
errors; every art script rebuilds byte-identical and a second `build_all.py` leaves the tree clean; showcase (the
flash mid-life in both modes, the Herald's walks, `anim_check.*`): `[AnimCheck] PASS: 36111 frames watched`.
