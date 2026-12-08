# Ascension tiers and the boss rush (Celestial Ascent 2.0, sub-project B2): design

Designed with the user on 2026-12-04; every decision below was chosen by the user (the recommended option each time). It builds on B1 (`2026-12-02-endgame-b1-difficulty-design.md`): presets, per-boss values, gear scaling, the safety net, the balance rules R1–R3 and the rule that defensive cooldowns never get shorter.

## Where B2 sits
| Part | Contents |
|---|---|
| B1 | difficulty presets, per-boss values, gear scaling, safety net, balance pass (done) |
| **B2 (this spec)** | **B2a** Ascension tiers for the ten existing bosses; **B2b** the boss rush trial, built on B2a |
| B3 | the new final boss after the Void Sovereign |

B2 is one spec built in two parts on `feature/bosses-2`: B2a first, with its own preview jar, then B2b with its own preview jar. The Ender Dragon (vanilla) takes no part in either.

## Decisions taken with the user
- **Tiers per boss**, not a world-wide New Game+: each player climbs each boss's tiers on their own, so friends at different stages on one server never get in each other's way.
- **General reinforcements**, not new attacks: each tier adds a fixed reinforcement that works for all ten bosses through existing systems.
- **Rewards:** a new material for Evolution 2.0 (sub-project C) plus trophies.
- **Choosing a tier:** at the summoning block, cycling through the unlocked tiers; from tier II on a summon also costs an Ascension Seal.
- **Groups:** everyone who fought goes up one tier of their own, at most to the tier after the one beaten.
- **Unlock:** a boss's tiers open with its first kill.
- **Rush form:** three short rushes by region plus a great rush of all ten.
- **Rush place:** a trial dimension of its own, one arena per group.
- **Rush tier:** chosen per run, at most the lowest tier unlocked among the rush's bosses.
- **Rush reward:** its own reward (a trophy and a rare Trial Star on the first win per rush and tier; splitters and coins on repeats) and best times.
- **The four design parts** (§1–§4 below): approved as presented.

---

## Part B2a: Ascension tiers

### 1. What a tier changes in the fight

| Tier | Name (EN / DE) | Health | Damage | Added (and kept on higher tiers) |
|---|---|---|---|---|
| I | – | ×1 | ×1 | the normal fight |
| II | Empowered / Erstarkt | ×1.2 | ×1.25 | – |
| III | Unbound / Entfesselt | ×1.4 | ×1.5 | **earlier moves:** the attacks and combos of the boss's next stage are available one stage earlier |
| IV | Besieging / Bedrängend | ×1.6 | ×1.75 | **more adds:** every add cap ×1.5 (rounded down); **longer hazards:** arena hazards and lingering zones last ×1.5 |
| V | Relentless / Unerbittlich | ×1.8 | ×2 | **rage** below 25 % health: threats come 20 % faster (attack pace 0.8 on threat cooldowns only) |

- **Guideline (as B1's Finale):** more dangerous, not much longer, so damage rises faster than health.
- **Layering:** the tier multiplies on top of the preset (B1 §1) and the per-boss section. Gear scaling, group health, the safety net and every B1 rule apply unchanged. Tier V under Modpack Finale is the hardest combination.
- **Earlier moves (III):**
  - In stage *n* the boss draws from the attack and combo lists it would have in stage *n + 1*.
  - Its last stage is unchanged.
  - Defensive attacks with a cooldown floor (heals, shields) keep their real stage (coordinator decision after the tier bench, 2026-12-06).
  - A boss whose attacks are not gated by stage gets a combo cooldown ×0.8 instead. The plan lists each boss's case.
- **More adds (IV):** every strict add cap scales: `ADD_CAP`, `WRAITH_CAP`, every `MAX_MINIONS` and the pending-summon counts. The strict-cap logic of B1 Tasks 30 and 32 stays exactly as it is, on the larger number.
- **Longer hazards (IV):** durations ×1.5. R3 (damage over time per second) is unchanged, because the rate does not change, only the time.
- **Rage (V):**
  - Paced like B1's attack pace: threats faster; defensive cooldowns (heal, shield, immunity) keep their value, per B1 decision 25.
  - It starts once, the first time health drops below 25 %: a sound and particles, and the boss bar turns red.
- **No one-shot (new safety rule):**
  - On no combination of tier and preset may a single boss hit kill a player in the boss's reference armor (its `BossReference` row) at full health.
  - Each hit is capped so that, after that armor, it deals at most 16 (80 % of 20 health).
  - The cap applies to every hit that goes through the boss's damage path: boss, adds, projectiles and hazards.
  - R1–R3 still hold at tier I; the tiers scale every hit evenly up to that cap.
- **What players see:**
  - The boss bar name carries the tier as a Roman numeral after the name and the Finale star: "Frost Titan IV", "Frost Titan ✦ IV".
  - The intro card shows "Tier IV · Besieging" / "Stufe IV · Bedrängend". The veteran short intro shows it too.
  - In rage the bar is red.
- **Bench goal:** with gear a player realistically has at that tier, a tier V fight lasts at most 1.5× its tier I fight (Standard, solo). Until Evolution 2.0 adds stages IV and V, the bench measures tiers III–V with stage III reference gear and records the result; C re-measures.

### 2. Altar, costs, progress, rewards
**Choosing.**
- Sneak + right-click on a boss's summoning block cycles through the tiers the player has unlocked at that boss: the titan altars, the pylon, the throne, the three celestial altars and the abyssal beacon.
- The action bar shows the tier and its cost, e.g. "Tier III · Unbound: 1 seal, 1 splitter".
- A normal right-click summons as before, at the selected tier.
- The block remembers the selection per player (saved with the block). The default is tier I.

**Costs** (on top of the normal summoning item):

| Tier | Extra cost |
|---|---|
| I | – |
| II | 1 Ascension Seal |
| III | 1 seal + 1 Ascension Splitter of this boss |
| IV | 1 seal + 2 splitters |
| V | 1 seal + 3 splitters |

**Items.**
- **Ascension Seal** (`ascension_seal`, one item for all bosses): crafted (shapeless) from one boss core and 4 gold ingots.
  - "Boss core" is the item tag `celestialascent:ascension_cores`: the four titan cores, the Colossus Core, the Dormant Star Core and the Void Heart.
  - The Sentinel's drops are too common to qualify. A player climbing the Sentinel uses any other core.
- **Ascension Splitter** (`ascension_splitter`): one item with a boss component, ten variants, each tinted in its boss's colour and named after the boss. It is the material Evolution 2.0 consumes for stages IV and V and core sockets. B2 only creates and drops it.
- **Trophy** (block with a block entity):
  - Given on the first win per boss and tier, II to V.
  - It renders the boss's real GeckoLib model in miniature (as the JEI boss preview does) on a plinth.
  - Its frame shows the tier: bronze II, silver III, gold IV, starlight V.
  - It is placeable and keeps its boss and tier when broken.

**Rewards per win at tier N ≥ II** (owned loot, per participant who meets the loot share):
- N splitters of this boss less one: 1 at II, 2 at III, 3 at IV, 4 at V;
- the trophy on the first win at that tier;
- the boss's normal loot, unchanged.

**Progress.**
- Saved per player and boss: the highest tier won.
- A boss's tiers open with its first kill: a player who has the boss in their `Progress` counts as having won tier I.
- **Groups:**
  - After a win at tier N, every participant (the B1 participant rule) goes to `min(own + 1, N + 1)`.
  - A newcomer who helps at tier V unlocks tier II.
  - Rewards go to every participant.
- A lost fight costs only what was paid.
- The Codex shows each boss's reached tier.

**Old saves:** existing kills count as tier I won, so tier II is selectable at once.

**Config** (`celestialascent-common.toml`, new section `ascension`, EN + `DE:` comments):
- `enabled` (true);
- `healthPerTier` = [1.2, 1.4, 1.6, 1.8] and `damagePerTier` = [1.25, 1.5, 1.75, 2.0], tiers II–V, each value ≥ 1, validated, a bad list falls back to the defaults.

The rush switch is in §3.

---

## Part B2b: the boss rush

### 3. Rushes, trial dimension, flow, rewards
**Rushes** (ladder order inside each):

| Rush | Bosses | Unlocked when |
|---|---|---|
| Titans | Frost, Tide, Storm and Magma Titan | all four killed once |
| Empire & Abyss | Sentinel Construct, Ender Colossus, Void Sovereign | all three killed once |
| Stars | Astral Seraph, Nebula Leviathan, Sun Herald | all three killed once |
| Great Rush | all ten | all three rushes won (any tier) |

B3's final boss joins the Great Rush later (B3's spec).

**Trial Altar** (block):
- Crafted from 4 Ascension Seals, 4 obsidian and 1 lodestone.
- Right-click opens a menu with:
  - the four rushes, locked ones greyed with their condition;
  - the tier, at most the lowest tier the player has unlocked among the rush's bosses;
  - the cost;
  - the best times.
- **Cost per run:** 1 Ascension Seal per boss in the rush. From tier III on, add the same splitters per boss as a single summon (§2).

**Start.**
- Every player within 8 blocks of the altar goes into the trial dimension `celestialascent:trial`: a void, fixed time, no natural mobs, no weather.
- Each run gets its own arena instance, placed far from the others on a fixed grid, so several groups can run at once.
- The run remembers its altar, for the return.

**The arena.**
- A colosseum of starstone floating in a starry void, built as a structure template by the existing structure tooling.
- A flat circular floor about 80 blocks across, at least 3 blocks thick, so the Void Sovereign's throne pit and the Leviathan's dive have ground.
- A ring wall the bosses' push can't throw a player over, and at least 48 blocks of clear height for the flying bosses.
- A Return Beacon at the edge.
- Every boss mechanic works on it, because they all work on the bench's flat floor today. Arena edits restore as in a ruin.
  - *Corrected in planning (2026-12-06):* the bench fights on a 16 × 16 stone floor 1 block thick inside a barrier box, so this premise did not hold. The colosseum is built so that every mechanic works, and a test proves it per boss: the floor's top is Trial Stone (natural ground for the freeze and the cracks), the Nebula Leviathan opens its rifts on a ring of floor where no void edge is in reach, eight pillars give cover from the Sun Herald's supernova, and the biome is warm and dry. Each boss's edit attacks are forced in the colosseum (`TrialArenaMechanicsTests`, `b2b_arena_<boss>`, in the test overworld at a far origin, as the GameTest server has no mod dimension) and checked to happen on the Trial Stone floor and to restore after the boss's removal: the Frost Titan's freeze and walls, the Tide Titan's water, the Storm Titan's rods, the Magma Titan's cracks, the Sentinel Construct's pylons, the Ender Colossus's pillars and guards, the Void Sovereign's collapse and throne, the Astral Seraph's pillars, the Leviathan's ring of rifts, the Herald's fire and rise, and its supernova sparing a player behind a pillar. Details: `docs/bosses2/BALANCE.md`, "B2b: the boss rush (the Trial)".

**Flow.**
- The bosses come one after another, each with its short (veteran) intro. B1's group health counts the players in the arena.
- Between two bosses there is a 15-second pause:
  - the boss bar announces the next boss;
  - every player is healed to at least 50 % health (effects stay);
  - adds and projectiles are removed and arena edits restored.
- Food and potions are allowed.
- **The time** runs from the first boss's intro to the last boss's death, pauses included.

**Death and leaving.**
- A player who dies in the trial keeps their inventory (nothing is lost in the trial). They respawn at the run's altar (if it is gone, at their normal respawn point). The others fight on.
- When every player is dead or out, the run has failed and the costs are spent.
- Right-clicking the Return Beacon gives up (with a confirmation).
- A player who logs out during a run is placed at the run's altar on their next login.
- A server stop aborts every running run and refunds its costs to the players who started it, returned on their next login.

**Rewards** (paid at the end, per player who was in the run when it was won; the bosses drop nothing on their own in a rush):
- **First win per rush and tier:**
  - a rush trophy (the rush's emblem on a plinth, the tier frame as in §2);
  - one Trial Star (`trial_star`), the rare material Evolution 2.0 needs for its highest stage.
- **Every win:**
  - each boss's tier splitters (§2) ×1.5, rounded down;
  - coins worth 1.5× the normal coin loot of all the rush's bosses.
  - A tier I run gives coins only, as splitters start at tier II.
- **Best times:** per rush and tier, the server's best five with the players' names, shown in the altar menu and saved with the world.
- **Tier progress:** a won rush at tier N counts as a win at tier N for each of its bosses, under §2's progress rule (every player in the run goes to `min(own + 1, N + 1)` at each boss). It pays only the rush rewards above: no boss trophies and no single-fight splitters on top.

**Config** (section `ascension`): `trialEnabled` (true).

### 4. Technology, saves, tests
**Code.**
- `boss/ascension/`:
  - `AscensionTier` (the table in §1, read through the config);
  - the tier layer in B1's tuning resolver;
  - hooks in `CelestialBoss` for earlier moves, add caps, hazard duration, rage and the one-shot cap;
  - `AscensionProgress` (a player attachment, boss → highest tier, copied on death);
  - the altar selection;
  - the items, the trophy block and its renderer;
  - drops through the owned-loot path.
- `trial/`:
  - the dimension;
  - `TrialRuns` (saved data: per run its players, rush, tier, boss index, phase, start time, the costs paid, its altar);
  - the rules (keep inventory, respawn, login, server stop and refund);
  - `TrialRecords` (best times);
  - the Trial Altar and its menu (client screen and payloads);
  - the Return Beacon.

**Network:** the boss stage payload carries the tier and the rage flag (protocol bump). The altar menu has its own payloads.

*Corrected in planning (2026-12-06):* the Trial Altar's menu sends its state as the menu's extra data when it opens and Start as a vanilla menu-button click (decision G), so B2b adds no custom payload and no protocol bump.

**Saves:**
- The boss saves its tier.
- Player attachments, altar block entities and saved data load symmetrically.
- A 1.1.0 or B1-era save loads with every killed boss at tier I and no runs.

**Texts:**
- The Codex chapters "Ascension" / "Aufstieg" and "The Trial" / "Die Prüfung" (EN and DE).
- JEI: the seal recipe, an "Ascension" category with the costs and rewards per tier, and info pages for splitters, the Trial Star and the trophies.

**Tests (GameTests, batches isolated where participants or config matter):**
- the tier math and the config fallbacks;
- altar cycling, costs and refusal without them;
- progress and the group rule;
- drops, trophies once per tier;
- the one-shot cap on each boss's hardest hit at tier V under Finale;
- every reinforcement on every boss: earlier moves, caps, hazards, rage;
- old-save migration;
- the rush:
  - start and instance placement;
  - pause, heal and restore;
  - death with kept inventory and the respawn at the altar;
  - logout, server stop and refund;
  - give-up;
  - rewards once per rush and tier;
  - best times.

**Bench:** fight lengths per tier (Standard, solo) for every boss, with the §1 goal checked. The bench also checks that no hit in the survey breaks the one-shot cap.

**In-game shots** (showcase): the boss bar with tier and star, the intro card, rage, the altar's action bar, a trophy, the trial altar menu, the arena.

**Build order:**
- B2a tasks, then a preview jar and gallery;
- then B2b tasks, then a preview jar and gallery;
- every task reviewed as in B1.

**Port pass (E):** the trial dimension and the menus are per-version work.

## Out of scope for B2
- New attacks per boss and tier.
- Evolution stages IV and V, core sockets, and what splitters and Trial Stars craft into: all sub-project C.
- The final boss: B3.
- Cross-server leaderboards.
- The Ender Dragon in tiers or rushes.
