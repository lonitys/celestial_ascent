# The final boss: the First Ascendant (Celestial Ascent 2.0, sub-project B3): design

Designed with the user on 2026-12-08 and 2026-12-09. The user chose every decision below: the recommended option each time, except the boss's identity, where the user chose the suggested combination of two options. It builds on:
- A: the boss framework, `2026-11-25-bosses-2-design.md`;
- B1: presets, gear scaling, the safety net and the balance rules R1–R3, `2026-12-02-endgame-b1-difficulty-design.md`;
- B2a: Ascension tiers;
- B2b: the Trial and its runs, `2026-12-04-endgame-b2-ascension-design.md`, as built and amended in `docs/superpowers/plans/2026-12-06-endgame-b2b-trial-decisions.md`.

## Where B3 sits
| Part | Contents |
|---|---|
| B1 | difficulty presets, per-boss values, gear scaling, safety net (done) |
| B2 | B2a Ascension tiers, B2b the boss rush "the Trial" (done) |
| **B3 (this spec)** | **the eleventh boss, the First Ascendant, above the Void Sovereign; his place, the Zenith; the Great Rush's last act** |

B3 is one spec built in two parts on `feature/bosses-2`, each with its own preview jar (§4.5). After B3 come C (Evolution 2.0), D (3D arsenal), E (port pass) and the 2.0.0 release.

## Decisions taken with the user
1. **Identity:** the fallen First Ascendant, the first who ever ascended, who seized the powers of all four realms (Elements, Ender, Stars, Void).
2. **Size:** a knight of about 3 blocks for a duel at eye level. In his last phase his armour breaks and he grows into a giant ascended form of about 9 blocks.
3. **Place:** his own place, the **Zenith**: a small dimension of its own with one arena per group, reached through the Ascension Altar.
4. **Ladder:** after the Ascendant armour. Players meet him as Ascendants. The fight is tuned against the full Ascendant set, so every phase needs answers to fliers (decision 10). Existing saves are unchanged.
5. **Main drop:** the **Spark of the First**, the material Evolution 2.0 (C) consumes for stage V of weapons, tools and armour. Until C it is collected, as the splitters are.
6. **Structure:** five phases in a fixed order. The knight goes through the four realms in ladder order (Elements → Ender → Stars → Void). Each realm transforms the arena and brings its own moves. At 40 % his armour breaks and the ascended form mixes all four realms.
7. **Length:** about 10 minutes of hurtable time, solo, Standard, at reference gear (the Void Sovereign takes about 7.5). He hits the hardest of all bosses. Every attack is clearly telegraphed: the difficulty comes from mechanics, not endurance.
8. **Death:** as in the Trial. A player who dies keeps everything, wakes beside the Ascension Altar and is out of this fight. When everyone has fallen, the fight is lost.
9. **Cost per attempt:** a **Zenith Sigil** crafted from materials of the four realms. Each attempt uses one.
10. **Flight:** the sky is bound until the armour breaks. In phases 1–4 creative flight and elytra do not work. At the break the binding ends: the platform shatters into floating islands and the finale is an aerial fight.
11. **Adds:** short echoes of the realm at each realm change. No adds in the finale.
12. **Speech:** short lines at the turning points, shown as subtitles under the title card, EN and DE, no voice. A Codex chapter tells his story.
13. **Great Rush:** it ends in the Zenith. After the tenth boss the group is moved into a Zenith arena and fights him as the last act.
14. **Name:** "The First Ascendant" / "Der Erste Aufgestiegene". Epithet: "Fallen Crown of the Four Realms" / "Gefallene Krone der vier Reiche".
15. **Technical base:** the Zenith fight runs on the Trial's run system, as a second kind of run.
- **The four design parts** (§1–§4 below): approved as presented.

---

## 1. The way into the Zenith and back

### 1.1 The Zenith Sigil
- **Item:** `zenith_sigil`, rare.
- **Recipe (crafting table, shaped):**
  ```
  T S T
  V G V
  I S I
  ```
  `T` Titan Shard, `S` Stardust, `V` Void Essence, `I` Imperial Plating, `G` Gold Ingot.
  - Titan Shards and Imperial Plating come only from bosses: Titans, Sentinel Constructs and the Colossus. The sigil needs two of each, so a player's leftovers from the ladder last for many attempts, and every rematch brings more.
- **Use:** each attempt uses one. Tiers II–V add the B2a costs (seal, splitters) on top, as for every boss. Creative: free.

### 1.2 The start at the Ascension Altar
- **Starting:** right-clicking the Ascension Altar (`ascension_altar`, the station that crafts the Ascendant armour) with a Zenith Sigil in hand starts an attempt. A right-click without the sigil opens the station's menu as before.
- **Choosing the tier:** sneak + right-click cycles the tier, as at every summoning block (B2a §2). The Ascension Altar becomes a B2a summoning block for the First Ascendant, and its selection is saved per player with the block.
- **Who goes:** every player within 8 blocks of the altar who has defeated the Void Sovereign. A player near the altar who has not stays behind and is told why.
- **Refusals:** refusals work as at the Trial Altar: no free arena, an arena whose template is missing, a starter already in a run, and so on. A refusal takes nothing.

### 1.3 The Zenith
- **Dimension:** `celestialascent:zenith`, with eternal starry night and the void below. It reuses the Trial's starry sky. There are no clouds and no terrain.
- **Arena:** one per group, at slots 2048 blocks apart (as the Trial's). It is placed from a template and is a broken round throne platform about 60 blocks across:
  - the **throne** on a dais at the north rim, where he waits;
  - four **realm gates** on the rim at the cardinal points, the throne inside the north gate's arch. Each gate lights up while its realm is called (visual only);
  - the **arrival pad** and the **return beacon** in front of the south gate;
  - the floor planned as **seven islands** (one central, six around it) joined by **seams** 3 blocks wide. The seams break away at the armour break (§2.3). No gap between islands is wider than 3 blocks, so a player without flight can jump.
- **Building:** none. The Trial's no-building rule applies in the Zenith. Players can neither break nor place blocks, except that they may break blocks the boss raised (`isBossPlaced`, as built in the B2b final fix). Bucket and placement refusals are as in the Trial.
- **Arrival:** as in the Trial. Players land on the arrival pad. After 5 seconds he rises from the throne in his intro scene (120 ticks, or 40 for veterans).
- **Falling (fall rescue):** a player who drops more than 12 blocks below the floor is brought back onto the nearest safe floor block of the arena (the central island first). The rescue costs a fifth of their maximum health as damage that ignores armour and can never kill: it stops at 1 health. It runs before the void's own damage and before the Void and Ascendant sets' void teleport.

### 1.4 Death, giving up, return (as in the Trial)
- **Death:** the player keeps everything (the Trial's stash) and respawns beside the Ascension Altar. They are out of this fight.
- **All fallen:** the fight is lost. He vanishes, the arena resets and the sigil is gone.
- **Refunds:** the sigil and the tier costs come back (through `PendingItems`) only when a run is ended for technical reasons: a server stop or crash, or nobody arrived.
- **Giving up:** two right-clicks on the return beacon, at least half a second apart (`MIN_GAP`, as built).
- **Logout, login, stop, crash:** everything as in the Trial (stash, return, settling at start, discarding stale bosses).

### 1.5 Victory
- **Death scene:** 140 ticks; his constellation draws.
- **Loot:** at the end of the scene each participant (the B1 participant rule) gets their loot at their feet (§3.5).
- **Return:** 20 seconds later (an action-bar countdown) everyone goes back to the altar. Items that did not fit are owed and delivered outside (`PendingItems`, never to the dead, never inside an arena).
- **Progress:** his kill is recorded like every boss kill: `Progress`, Ascension tiers, the constellation.

---

## 2. The fight

### 2.1 Common rules
- **Framework:** every rule of the boss framework applies: attack windows, warning zones, exhaustion (stagger) with poise, the per-hit cap, scenes, the AI rules and arena edits restored after the fight.
- **Phases:** five, entered at 85 %, 70 %, 55 % and 40 % health:

  | Phase | Realm | Health |
  |---|---|---|
  | 1 | Elements | 100–85 % |
  | 2 | Ender | 85–70 % |
  | 3 | Stars | 70–55 % |
  | 4 | Void | 55–40 % |
  | 5 | Ascended form | 40–0 % |

- **Realm changes** (1→2, 2→3, 3→4) are TRANSITION scenes (70 ticks), each with a card naming the realm ("Realm of the Ender" / "Reich der Ender", and so on):
  - the previous realm's arena changes are restored;
  - the new realm's changes are made;
  - its echoes arrive.
- **The armour break** (4→5) is a TRANSITION of 140 ticks with its own card (§2.3). With `cinematicScenes` off: realm changes take 30 ticks and the break takes 60.
- **Realm moves replace each other:** in each realm phase the knight uses his base kit plus that realm's two moves. The previous realm's moves and arena changes are gone.
- **Attacks:** 16, plus the ultimate and 2 combos, each with its own animation. The finale also has four giant variants of realm moves (§2.4), each its own attack with its own clip.

### 2.2 The knight (phases 1–4)

**Base kit (all four realm phases):**

| Attack | What it does |
|---|---|
| `crown_combo` (Crown Strike) | three sword strikes, stepping forward; melee |
| `ascendant_lunge` (Ascendant Lunge) | rushes 12 blocks along a warning line at his target; gap closer |
| `verdict` (Verdict) | leaps and slams down; a ring wave runs outward (warning ring) |
| `riposte_stance` (Riposte) | raises his blade, which glows white for 30 ticks; every hit he takes then (melee, or a projectile's owner) is blocked, and each player who hit him gets one hard counter (one per player) with knockback. Answer: hold back. It is never used twice in a row. |

**Combo:** `ascendant_lunge` → `crown_combo` → `verdict`.

**Phase 1, Elements.**
- **Arena:** the four quarters of the platform turn to ice, shallow water, storm stone and magma cracks. They are arena edits with themed blocks that do no damage of their own: the danger comes from his attacks.
- **Signature, Elemental Blade:** his blade changes element every 12 seconds (240 ticks) in the order frost → tide → storm → magma. Its colour and the gate that is lit show the current element. Every hit he lands carries the element:
  - frost slows (Slowness II, 3 s);
  - tide knocks back hard;
  - storm jumps to the nearest other player within 6 blocks at half damage, so players should spread out;
  - magma leaves a burning 3×3 patch for 6 s, on one damage-over-time clock (R3).
- **Moves:**
  - `elemental_cascade` (Fourfold Cascade): four warning circles strike one after another, one per element, each with its rider;
  - `elemental_wave` (Elemental Wave): a wave of the current element along a cone.

**Phase 2, Ender.**
- **Arena:** four broken imperial pillars rise inside the platform (cover), and two imperial pylons rise on the rim. Both are arena edits.
- **Signature, Imperial Pylons:** while a pylon stands, it sweeps a beam across the platform every 8 seconds, shown first by a warning line. The pillars block the beam (line of sight). Each pylon carries two end rods, which are boss-placed blocks. Breaking both silences that pylon for the rest of the phase. Answer: break the rods.
- **Moves:**
  - `blink_chain` (Blink Chain): he marks three points with warning lines, then blinks through all three in quick succession, cutting along the lines;
  - `imperial_lance` (Imperial Lance): throws a spear of ender energy that sticks in the floor and pulses three warning rings.

**Phase 3, Stars.**
- **Arena:** the floor turns to star glass, and the sky darkens.
- **Signature, Constellation:** he draws a constellation over the platform: 6 to 8 stars joined by warning lines. They ignite after 60 ticks. Players stand in the gaps. He draws one every 15 seconds. Each new one has one more line and a warning 5 ticks shorter, never under 40.
- **Moves:**
  - `starfall` (Starfall): stars fall into warning circles, one following each player;
  - `star_crescent` (Light Crescent): a crescent of starlight that flies out and comes back along its path.

**Phase 4, Void.**
- **Arena:** the outer ring cracks. Void holes open and close in announced patterns: each is warned for 40 ticks, stays open 6 seconds, then closes again. They are arena edits. The fall rescue applies.
- **Signature, Shadow Trail:** each of his attacks leaves a shadow that repeats the same attack 40 ticks later in the same place and facing. The shadow counts as part of the same attack, so attack and shadow together stay within R2.
- **Moves:**
  - `void_grasp` (Void Grasp): pulls every player towards him for 2 seconds, then a ring slash. Answer: run against the pull, or blink;
  - `void_rift` (Rift of the Void): a line of void holes runs across the floor from him outward, shown by a warning line.

**Echoes.**
- **When:** at the start of each realm phase, after the intro and after each realm change, 2 or 3 echoes of that realm arrive.
- **What:** the existing minions with a spectral look, translucent and tinted in the realm's colour:
  - Elements: Frost Shardling, Brine Crawler, Storm Wisp and Magma Brood, picked at random;
  - Ender: Shield Drone and Riftling;
  - Stars: Starling and Crystal Warden;
  - Void: Void Wraith.
- **Lifetime:** 400 ticks, or until killed.
- **Health:** half their normal value.
- **Loot:** none.
- **Caps:** at most 3 at a time; B2a tier IV raises the cap ×1.5.
- **Damage:** through `BossTuning` as minions.

### 2.3 The armour break (at 40 %)
- **Scene:** a TRANSITION of 140 ticks. His armour shatters, and he grows from about 3 to about 9 blocks: model, hitbox and reach. Wings and a halo in the four realms' colours grow in.
- **The platform breaks:**
  - the seams between the seven islands break away as arena edits;
  - a player standing on a seam is moved onto the nearest island's edge.
- **The binding ends:** "The sky is free" / "Der Himmel ist frei" appears in the action bar, and creative flight and elytra work again (§2.5).
- **Echoes:** any left vanish.

### 2.4 The ascended form (phase 5, flying)
| Attack | What it does |
|---|---|
| `wing_gale` (Wing Gale) | a gale cone that pushes players back 10 blocks |
| `crown_dive` (Crown Dive) | picks a target's island, rises and dives onto it: a large warning circle; the island shakes |
| `four_realm_beam` (Four Realm Beam) | a beam in four colours sweeps across the islands, with a warning line ahead of it |
| `shadow_echo` (Shadow Echo) | for his next three attacks every attack leaves a shadow (as in phase 4) |
| `final_ascension` (Last Ascension, ultimate) | see below |

- **Giant variants (one per realm), each its own attack with its own clip:**
  - `elemental_cascade_giant`: island-sized circles;
  - `blink_chain_giant`: island to island;
  - `starfall_giant`;
  - `void_grasp_giant`: also pulls fliers.
- **Combo:** `wing_gale` → `crown_dive`.
- **Last Ascension (ultimate):**
  - He rises to the zenith (20 blocks above the central island) and charges for 160 ticks.
  - Four realm seals orbit him at 6 blocks. They are entities with health, which melee (flying) and projectiles can hit.
  - At the end a blast hits every player in the arena. It deals the ultimate's limit (R2: 3.5 × typical hit) times the share of seals still intact, so each broken seal takes a quarter off. With all four broken it only knocks back.
  - Afterwards he is staggered (framework rule).
  - B2a's one-shot cap applies on every tier: it is "nearly lethal", never certain death at full health.
- **Without flight:** islands are within jumping distance, and every attack reaches the islands. Fliers are hit as well: the beam, the dive and the giant grasp reach the air.

### 2.5 The bound sky
- **When:** in phases 1–4 (including arrival and intro), for every player in a Zenith arena, except creative and spectator players.
- **Creative flight:** off, through a transient attribute modifier (never saved), and a player who is flying is set down.
- **Elytra:** gliding is stopped every tick.
- **Still allowed:** ender pearls, the Imperial and Ascendant blink, and riptide.
- **Messages:** a short message the first time and whenever a bound player tries to fly: "The First Ascendant binds the sky." / "Der Erste Aufgestiegene bindet den Himmel."
- **The binding ends:**
  - at the armour break;
  - when the player leaves the arena (death, return, giving up, logout);
  - when the fight ends.
  
  Everything is as before afterwards.
- **One helper (`SkyBinding`)** does all of this, so the port pass (E) can swap the mechanism on targets without the creative-flight attribute.

### 2.6 His lines
- **Where they appear:** as a subtitle under the title card, EN and DE, keys `boss.celestialascent.first_ascendant.line.<n>`. They never make a scene longer.
- **The six lines (drafts):**

  | When | EN | DE |
  |---|---|---|
  | intro | "Another who would ascend. I was the first. I will be the last." | „Noch einer, der aufsteigen will. Ich war der Erste. Ich werde der Letzte sein.“ |
  | to Ender | "An empire knelt before me. So will you." | „Ein Imperium kniete vor mir. Knie auch du.“ |
  | to Stars | "I tore the stars from the sky. Watch them fall for me." | „Ich habe die Sterne vom Himmel gerissen. Sieh, wie sie für mich fallen.“ |
  | to Void | "The void did not swallow me. I swallowed it." | „Die Leere hat mich nicht verschlungen. Ich habe sie verschlungen.“ |
  | break | "Enough! Behold what ascension truly means!" | „Genug! Sieh, was Aufstieg wirklich bedeutet!“ |
  | death | "The crown... is heavy. Bear it better than I did." | „Die Krone … ist schwer. Trag sie besser als ich.“ |

- **Veterans and rushes:** veterans (every player within 64 blocks has beaten him) get the short intro (40 ticks) with the same line. In a rush he has the rush's short intro, and the lines still show.

---

## 3. Numbers, rewards and integration

### 3.1 Health and length
- **Health:** the starting value is 4000; the Void Sovereign has 3000. The fight bench fixes the final value so that a solo Standard fight at reference gear lasts about 12,000 hurtable ticks (10 minutes).
- **Phase shares:** 15 % per realm, 40 % for the finale.
- **Reference gear (B1, `BossReference` row):** the full Ascendant set and the best weapons the mod gives up to him (Stellar). The row's numbers follow the documented rule in `BossReference`.

### 3.2 Damage
- **Typical hit:** about 22 (the Void Sovereign: 19). R1–R3 hold at tier I with this typical hit.
- **Ultimate:** the Last Ascension with all four seals intact reaches R2's limit for an ultimate, 3.5 × the typical hit. It scales down with each broken seal (§2.4).
- **Shadows:** a shadow counts as part of its attack (R2).
- **Damage over time:** the magma patches, the burning pulses and the beams share the boss's damage-over-time clock (R3).
- **No one-shot:** the B2a cap holds on every tier.

### 3.3 Difficulty (B1)
- **His id:** `first_ascendant` joins `BossReference.BOSSES` after `void_sovereign`. That gives him a config section `[bosses.first_ascendant]`, gear scaling and the safety net.
- **Unchanged rules:** presets, group health and the participant rule apply unchanged.
- **Bench rules:** solo Standard within ±20 % of the target; 4 players at ×1.10 to ×1.50 of solo, both from the same run.

### 3.4 Ascension tiers (B2a)
- **Unlocking:** his tiers open with his first kill.
- **Splitters and trophies:** he gets an eleventh splitter variant, tinted in his colour, and his trophies (the miniature shows the knight).
- **What each tier changes:**

  | Tier | What changes for him |
  |---|---|
  | II | health and damage multipliers only |
  | III | earlier moves: phase *n* also draws the next realm's two moves (phase 4 gets nothing extra). Signature mechanics and arena changes stay in their own phase, and the finale is unchanged: its moves need the islands and flight |
  | IV | more adds: the echo cap ×1.5; longer hazards: burning patches, void holes and beam afterglow ×1.5 |
  | V | rage below 25 %, which falls in the finale |

### 3.5 Loot (per participant)
- **Spark of the First** (`spark_of_the_first`, epic): 1, always. Its tooltip and the Codex say it is used for stage V once Evolution 2.0 arrives.
- **Coins:** 2–3 Void Aster (the Void Sovereign: 1–2). His `BossDrops` row is required: `everyLadderBossHasCoinLoot` fails without it.
- **Tier rewards:** seals, splitters and trophies as B2a gives them for every boss.
- **Constellation:** "The Crown", the eleventh, +4 maximum health (two hearts; the Ender Dragon and the Sun Herald give one). The gear score leaves it out, as it does every constellation.

### 3.6 The Great Rush (B2b)
- **His place in it:** he becomes its eleventh boss through `BOSSES`, and its last act in the Zenith (§4.2).
- **Unlock:** the three regional rushes won **and** the First Ascendant defeated once, so nobody meets him for the first time inside a rush.
- **Cost:** a seal per boss (11), plus the splitters from tier III, as now. No Zenith Sigil.
- **Rewards:** the rush's coins and splitters follow from its bosses as now, his coin row included.
- **Best times:** Great Rush times saved by previews 10 and 11 are dropped once, because the rush is now longer.
- **The other rushes:** unchanged.

### 3.7 Codex and JEI
- **Codex chapter "The First Ascendant":** his story, the way into the Zenith, the bound sky, each realm's signature mechanic and how to answer it, the break, the Last Ascension, the fall rescue, and the Spark of the First.
- **JEI:** the Zenith Sigil's recipe, and his summon entry (Ascension Altar + Zenith Sigil, "in the Zenith").

---

## 4. Technology, tests, build parts

### 4.1 Packages
- **`ascendant`:** the boss (`FirstAscendant`), its attacks, realm phases, the elemental blade, pylons, constellations, shadows, void holes, seals, echoes, the islands' break and `SkyBinding`.
- **`zenith`:**
  - the dimension and its registration;
  - the arena template and its placement (as `TrialArena`'s);
  - the sigil;
  - the Ascension Altar hook (start, B2a summoning block);
  - the fall rescue.

### 4.2 The Trial's runs, extended
- **Run kinds:** a run gets a kind, either a rush (as built) or a Zenith fight. A Zenith fight is a run with one boss, the Zenith arena and dimension, normal loot and records (no rush flag), and the sigil and tier costs as what was paid.
- **An arena per stage:** a run holds an arena per stage (dimension, slot, centre, template). The Great Rush's last stage uses a Zenith arena:
  - after the tenth boss's pause, the roster still in the arena is moved there;
  - ARRIVING runs again;
  - the run's beacon, timer and death rules carry on.
- **Shared and unchanged:** death stash, respawn at the run's altar (the Trial Altar for a rush, the Ascension Altar for a Zenith fight), logout and login, stop and crash settling, refunds, owed items and the stale-boss discard.
- **B2b's code:** stays covered by its 1673 tests, which must all still pass.

### 4.3 Model and animations
- **Model:** a new GeckoLib model with an HD texture, built with the existing rig toolkit.
- **Growing parts:** the wings, the halo and the armour plates that break off are growing parts of the same model.
- **The giant:** an own synced scale value with `refreshDimensions` scales model and hitbox, not the vanilla scale attribute, which the 1.20.x targets lack.
- **Clips:**
  - every attack (16, the four giant variants and the ultimate);
  - idle and walk per realm phase, and idle and fly for the ascended form;
  - the intro, the three realm changes, the break, the 140-tick death and the stagger.
- **Echoes:** the existing minion models with a spectral render layer.
- **Lines:** the subtitle line under the title card is drawn by `SceneOverlay`.

### 4.4 Tests
- **GameTest server:** it has no mod dimensions, so all Zenith code takes any `ServerLevel`. Tests run in the test overworld at far origins, as the Trial's do. The real dimension is checked in the dev world showcase.
- **Unit and GameTests:**
  - every attack's windows, telegraphs and damage within R1–R3;
  - the phase thresholds and realm changes (arena changes made and restored, echoes and their caps);
  - the bound sky: off in phases 1–4, on after the break, restored on death, giving up, logout and the fight's end;
  - the fall rescue (never kills);
  - the riposte (one counter per hitter);
  - the ultimate's scaling by broken seals;
  - the break's seam removal and the restore afterwards.
- **Arena proofs, one per phase, in the arena template, with a player answering the mechanic** (the B2b lesson): spreading out against storm, breaking both pylons' rods, standing in a constellation's gaps, dodging a shadow, breaking the four seals.
- **Flow tests:** start (refusals take nothing, who goes), death, the lost fight, the win (loot once, owed items), refunds on stop and crash, logout inside, and a Great Rush run with `TrialTimings.FAST` whose eleventh stage moves into a Zenith arena and is won.
- **Bench:** solo and four-player Standard lengths against the target, R1–R3 survey, tiers II–V recorded.
- **Showcase:** shots in the real Zenith of every realm, the break, the islands and the ultimate, plus a gallery section.

### 4.5 Build parts
- **B3a (preview 12):**
  - the Zenith (dimension, template, sigil, altar start, run kind, bound sky, fall rescue, death and return);
  - the knight with his base kit, the four realm phases and the echoes;
  - the knight's model and animations.
  
  Until B3b exists, a temporary rule ends the fight at the end of phase 4: he dies at 40 % and drops his loot. It is one constant that B3b removes.
- **B3b (preview 13):**
  - the break, the ascended form, the islands and the aerial finale with its moves, the giant variants and the Last Ascension;
  - his lines, the Codex chapter and JEI;
  - the Great Rush's last act;
  - the bench and balance pass, then a final integration review.

## Out of scope for B3
- **Evolution stage V and what the Spark buys:** C.
- **His sword as a player weapon:** possibly in D.
- **The port pass:** E. B3 keeps it in mind (`SkyBinding`, own scale value).
- **Music and voice acting.**
- **Best times for single Zenith fights:** only the rushes keep times.

## Amendments during B3b's execution

The build departs from this spec's text in six points, each by a coordinator's decision while B3b was built. The binding record is the decisions file's "Corrections after planning" (`docs/superpowers/plans/2026-12-14-endgame-b3b-decisions.md`); the numbers and the reasons are in `docs/bosses2/BALANCE.md`, section "B3b: the break and the ascended form".

- **His group band is ×1.2 the flat band (§3.3).** Four players against solo at ×1.32 to ×1.80, not ×1.10 to ×1.50: his reference set (the full Ascendant set, +25 % attack speed) puts one attacker at the boss's hurt-immunity cap, so a group gains no hits on him. Decision M (his group band; the coordinator's decision on the Task 25 review). BALANCE: the amendment to decision M, B3b decision 41.
- **No intro line in a short intro (§2.6).** His intro line shows only in the full cinematic intro: the veterans' and a rush's 40-tick intro show none, as a line of a dozen words would stand for under a second. His other five lines are unchanged. Decision I (the intro's line; the coordinator's decision after the showcase, the Task 28 fix). BALANCE: B3b decision 43.
- **The blast is 3.5 × the typical hit in two waves (§2.4, §3.2).** Two waves 12 ticks apart, each half of an ultimate's R2 limit (`AscendantDamage.BLAST` = 3.5 × 24 / 2 = 42), 84 for both with every seal intact, at the typical hit the bench measured (24, not the spec's 22); each broken seal still takes a quarter off. Decision G (the blast; the Task 14 and 25 fixes). BALANCE: B3b decision 32, the finale's damage table.
- **The Last Ascension's blast is a hazard (§2.4).** Aimed at no one, it is a hazard, not a blow: no shield answers it, the seals do. It stays ultimate damage (Steadfast, the one-shot cap). Decision G (the blast; the Task 14 fix). BALANCE: B3b decision 32.
- **A seal's health is 26 × group × tier × preset (§2.4).** `RealmSeal.healthFor`: `SEAL_BASE` 26 times his group's factor, his tier's health and his preset's health, nothing else (no gear scaling, no config multipliers), so the seals stay breakable within the 160-tick charge. Decision G (the seals' health; the Task 13 and 15 fixes). BALANCE: B3b decision 31.
- **The ceiling hold is C + 30 in his stage 5 (§2.4: fliers are hit as well).** In his ascended form the soft edge holds fliers under C + 30, under his crown at his flight's ceiling (C + 33), not C + 66, so no flier perches over his crown out of every move's reach. On a throne his gale's and his giant grasp's columns reach up to at least C + 32 (the hold and a flier's height), so no flier perches over his crown while he hovers low over a grounded target either, and down to the fall rescue's line, their warnings drawn over the gaps too, so a flier in a seam's gap or under an island's edge sees them from below. Decision E (the ceiling in his stage 5; the final review, the final fix), decisions E and G (no perch over a low giant; final fix 2) and decision G (the columns under the islands; the final fix, final fix 2). BALANCE: B3b decisions 45 and 46 (and 12).
