# C2 "Builds": coordinator decisions, answers and rulings

> **Rulings B.17 to B.29 during execution changed parts of this; BALANCE's C2 section is the record** (`docs/bosses2/BALANCE.md`, "C2: Builds").

The binding decisions behind `2026-12-24-evolution-c2-builds.md`, as given to the planner and the plan writers. References to `maps/...`, `planner_notes.md` and `api_additions_*.md` point at the coordinator's working notes, which are not in the repo; every fact they carry is restated in the plan.

Sections: 1. the decisions (A–N), 2. the answers to the planner's questions (Q1–Q10), 3. the rulings made while the plan was written and reviewed, 4. the rulings during execution (B.17 to B.29).

---

## 1. Decisions


These are binding. Where they and the spec (`docs/superpowers/specs/2026-12-20-evolution-2-design.md`, `fb8621d0`, §3–5 and the C2 parts of §6) differ, these win, and the plan's header lists every difference as an amendment with its reason. The maps in `maps/` (`station.md`, `hooks.md`, `bench_tests_show.md`) are the code facts at `44ba2ecc`; cite them, and check a fact in the code before you build a task on it. C1's rules still hold (`docs/superpowers/plans/2026-12-20-evolution-c1-decisions.md`, scratchpad `c1/answers.md` R1–R23, `docs/bosses2/LANE-GUIDE.md`).

## A. Scope
C2 is §3 (perks), §4 (sockets), §5 (station tabs, data, Codex, JEI), the C2 tests of §6.2, the C2 showcase of §6.3, the re-measured bench of §6.4 and §6.6's C2 row. It ends with three full suite runs in a row and preview15. The gallery section is the coordinator's job after the closing task; the plan only names the shots it must deliver.

Two older follow-ups go in too:
1. `Coins.format` uses the system locale (I.1 below).
2. `PylonBlock` can fail silently after taking the items (I.3).
The grid 11 "forgot 2 stale arena-edit records" log line is investigated in the first task: fix it if the root cause is small and local; otherwise record why in BALANCE "Known limits".

## B. Amendments to the spec (list them in the plan header)
1. **Pending perk choice (§3.1, §5.1):** the Evolve tab shows the next stage's two perks. The player picks one there before the stage-up. The pick is stored on the piece at once as that stage's choice, "pending" until the stage is reached. Changing a pending pick is free. The station's stage-up waits (progress 0, a note in the Evolve tab) until the next stage has a pick.
2. **A free choice for every empty reached stage (§3.1):** a reached stage without a choice is chosen for free. This covers the spec's "existing pieces at II or III" and any piece whose perks were cleared. Re-choosing is replacing an existing reached choice, at the spec's coin costs.
3. **Upgrading a piece that has sockets or perks into the next set (§4.4):** stations run on their own, with no player at the moment a recipe finishes (station.md §0.1). So:
   - such an upgrade waits until a player presses "Confirm upgrade" in the Evolve tab. The button says that the splitters come back and the perks are cleared.
   - The block entity keeps the confirming player's UUID and a fingerprint of the base. Any change of the base clears both.
   - When the upgrade finishes, the splitters go to that player: into the inventory, or dropped at their feet when it is full. If the player is offline or more than 8 blocks away, they go through `PendingItems` when that API fits (the planner checks it). Otherwise they drop at the station.
   - Nothing leaves the piece before the upgrade finishes, so the confirm can't be used to remove splitters for free.
   - `Empire.upgrade` also clears perks and sockets, as a safety net.
4. **Stacking (§4.1) is counted per power:** a boss's armour power and its weapon power are two powers, each counted at most 3 times. Weapon powers come only from the main hand, which holds at most 3 sockets, so the cap binds the armour powers (4 pieces × 3 sockets). The multitool's sockets give weapon powers.
5. **A counted power scales linearly:** n copies give n × the value. That covers amounts, chances and durations: three Frost armour copies slow attackers for 3 s, and three Nebula copies dodge 15 % of melee hits.
6. **Armour, toughness and knockback past the vanilla caps (hooks.md §0.4, §5):** vanilla caps armour at 30, toughness at 20 and knockback resistance at 1.0, and full sets reach them early. So perks and powers give these as C1's stage ward (R8), which no cap limits:
   - 1 armour point = 1 % less damage taken; 1 toughness point = 0.5 %.
   - This applies to Iron Will, Roots' armour, and the Sentinel and First Ascendant armour powers.
   - Knockback perks scale the knockback itself: Steadfast is −10 % knockback taken, and Roots is no knockback while sneaking.
   - The ward keeps C1's rule: it lets `BYPASSES_INVULNERABILITY` and `BYPASSES_EFFECTS` through.
7. **Two perks that do nothing in PvE are replaced:**
   - **Fortune's Favour (Multitool II B):** +1 luck never touches block loot. It becomes **+1 Fortune level on blocks mined with the multitool, never together with Silk Touch** (`GetEnchantmentLevelEvent`, which exists in NeoForge 21.1.219).
   - **Shieldbreaker (Battleaxe II B):** monsters have no shields, so it would only work in PvP. It becomes **Woodcutter: +50 % mining speed on logs and wood** with the battleaxe (`PlayerEvent.BreakSpeed`, which runs on both sides).
8. **Battle Lust (Chestplate II A):** vanilla Strength is counted by the gear score with its fight-long ratchet (hooks.md §1.6), which would make bosses tougher. It becomes **+15 % damage for 5 s after a kill**, a dispatch bonus timed by `PlayerStamps`. It counts toward the +30 % against bosses.
9. **Rename "Steadfast" (Leggings II B):** the Steadfast potion already has that name. The new names are EN "Firm Stance" and DE "Standfest"; the planner checks that the German name is unused.
10. **Whirlwind (Battleaxe V B):** sneak + attack means sneaking while hitting a target (`AttackEntityEvent`). An empty swing doesn't count, so no new payload is needed. The spin hits every monster within 3 blocks except the target already struck.
11. **Extra hits never strike the target already hit:** Star Blade's wave, Quake's shockwave and Whirlwind's spin hit everything else in their area. Bleed is the exception: it hits the struck target over time (see G.4).
12. **Concussion and every socket slow, blind or push skip bosses** (§4.3 and §3.3 together). Hunter's Sight is a client-only glow (E, Helmet II A), so it changes nothing about a boss.
13. **Fall perks (Soft Landing, Featherfall, the Astral Seraph armour power) do nothing while the wearer is Grounded,** so Grounded's landing keeps its damage (§3.3 "Grounded ... as before"). `zenith_fall` stays untouched.
14. **Armour pierce and shred against bosses:** Cleaver 10 %, the Sentinel weapon power 5 % per copy and Armourbreaker 2 % per stack do not change a boss's armour. Against a boss they count as +X % damage inside the +30 % cap, at those same numbers. Against other targets they pierce and shred as written, with one combined pierce modifier and one cap (hooks.md §2.5). Void's existing 50 % cap stays.
15. **Dodges** (the Nebula and Ender Colossus armour powers) work against boss melee and boss projectiles. They never work against boss hazards (`BossHazardDamage`, warning zones) or the fixed costs (`#minecraft:bypasses_effects`), following the R16/R22 rule.
16. **The bench (§6.4)**, see K. The spec's floor ≥ 1.0 holds for stages alone. A full build has its own floor of ≥ 0.85. The coordinator tells the user, and the floor is one constant.

## C. Architecture
1. **Packages:**
   - `evolution/perk/`: the `Perk` interface with its hooks, one file per item kind (7), and `Perks` (the registry plus the `perks` component helpers).
   - `evolution/socket/`: `SocketPower`, the 11 powers, and `Sockets` (the component helpers and the per-power count).
   - `evolution/build/`: the shared dispatch `Build`, the boss caps, the side-hit helper and the per-player counters.
   The planner may name the classes differently, but the boundaries stay.
2. **One dispatch:** `Build.of(player)` collects, once per event and with no tick cache:
   - the four worn pieces' reached perks and armour powers;
   - the main hand's reached perks and weapon powers;
   - each power counted at most 3 times.
   Mock players and the bench's attackers never tick (bench_tests_show.md §1.7), so the collection must work without a tick. A per-tick cache is allowed only for the movement perks, and their tests must call that tick.
3. **Hooks:** tick, invulnerability check, the victim's incoming / pre / post damage, the attacker's boss factor (inside `bossHit`) and post-hit effects, kill, fall, jump, the player-move payload, block break, block drops, break speed, enchantment level, equipment change (unequip), logout and respawn. A perk or power implements only the hooks it needs. There are no listeners of their own.
4. **A real swing:** on-hit perks and powers fire only on the main target of a real melee swing.
   - Mark the swing in `AttackEntityEvent` (attacker, target, tick).
   - The blink shockwave, the dash tear and sweep victims are not main targets (hooks.md §0.2).
   - Ender Strike is a real `p.attack`, so it counts.
   - Damage perks (Edge, Heft, Titan Heart, Weak Spot, Execution, Focus, Bloodrush, Battle Lust, Executioner's Axe) apply on any hit from the held weapon with the player as direct attacker (`playerAttack`), so the bench sees them.
   - Counters such as Focus's 5th hit and Star Blade's 4th count only main-target hits. In the bench every hit is one (BossBench calls `boss.hurt(playerAttack)`), so the plan states how the counter treats a hit with no `AttackEntityEvent` and tests it.
5. **Crit:** `CriticalHitEvent` at LOWEST, after which the result is final, stores (player, target, tick). Headhunter and Keen Edge add their % to the hit, and against a boss that % goes into the sum. Quake reacts in Post. "+10 % critical damage" means the critical hit deals 10 % more.
6. **The first mixins in the mod:** one `celestialascent.mixins.json` (common + client), added to the mods.toml, with MixinExtras (bundled with NeoForge; verify) and no other library. Keep them minimal:
   - **common, Sure Footing:** ice friction in `LivingEntity.travel` (or the narrowest point the planner finds) and cobwebs in `Entity.makeStuckInBlock`, both only for a wearer of Sure Footing boots;
   - **client, Hunter's Sight:** `Minecraft.shouldEntityAppearGlowing`.
   Each mixin calls one public static method in mod code, which the tests call directly. LANE-GUIDE gets the rule that new mixins need a coordinator decision. The E notes list them.
7. **One new client→server payload,** for Double Jump (`AbilityKey` stays 0/1, spec §6.5), with a protocol bump. The server re-checks everything. Mock players have no channel, so tests call the server handler.
8. **Side hits** (Bleed ticks, Star Blade's wave, Quake, Whirlwind, Stomper, the Storm socket bolt) go through one helper:
   - one mod damage type, made by datagen like `BossHazardDamage`, in `#minecraft:bypasses_cooldown`;
   - the player stays the causing entity, for poise, loot and kills;
   - the target's hurt cooldown state (`invulnerableTime`, `lastHurt`; AT already there) is restored afterwards, or set through NeoForge's `DamageContainer.setPostAttackInvulnerabilityTicks`, so a side hit never swallows, cuts or delays a real swing (hooks.md §0.3, vanilla `LivingEntity:1189-1205`).
   - On a CelestialBoss a side hit goes through its hurt, so each one meets the 8 % cap.
   - Side hits are flat, not percentage bonuses, so they are outside the +30 %; BALANCE says so.
9. **Attributes:**
   - Unconditional item perks and powers (Padding, Unbending's health, Light Foot, Spring, Flow, Efficiency, Long Reach, the Colossus reach, the Void and First Ascendant health) come from `ItemAttributeModifierEvent`, from the components, with ids from `Stages.modifierId` that are unique per slot and socket.
   - Conditional ones (Charge, Nimble, Hunting Fever, the Storm and First Ascendant speed, Second Skin's `MAX_ABSORPTION`) and the capped armour attribute powers are transient player modifiers, set from a dispatch tick and from `syncBonuses`, so the bench and mock players get them too. Their ids are also `Stages.modifierId`.
   - The gear score skips that prefix (H).
10. **Components:**
   - `celestialascent:perks`: a record of 4 choices (II–V), each {NONE, A, B}. An absent component means none; never store an all-NONE value, so old stacks stay equal.
   - `celestialascent:sockets`: a list of at most 3 `ResourceLocation`. Its codec accepts unknown ids, and the logic checks ids against `BossReference.BOSSES`. A decode failure would delete the item.
   - Both are persistent and synced, and both are class-loaded in the mod constructor (station.md §0.11).
   - Infusions keep both. `Empire.upgrade` clears both (B.3).
11. **Paths that would lose socketed splitters:** the anvil (refuse when the right-hand item has sockets; renaming stays allowed), crafting repair, smithing and the grindstone. The planner checks each path in the code. It either refuses or carries the components over, and tests every path it changes.

## D. The station and its tabs
1. **Tabs:**
   - Three tabs sit outside the 176×166 panel, along its top edge: Evolve, Perks, Sockets.
   - Switching tabs is a `clickMenuButton`, so the server menu knows the tab.
   - In Perks and Sockets the mats, output and arrow are inactive. Server-side, `mayPlace` refuses the mats there, and `quickMoveStack` moves only into the base slot.
   - JEI: register an `IGuiContainerHandler` whose `getGuiExtraAreas` covers the tabs. Recipe transfer only works in Evolve.
2. **Evolve:** what C1 built (the ghosts, the cost tooltip, the R9 warning), plus:
   - the two options of the next stage (pick or change, free);
   - "Confirm upgrade" (B.3);
   - the waiting note.
   The note corner has no room left (station.md §1.5), so the layout is the planner's. It is fit-tested in EN and DE with `FontWidths`.
3. **Perks:**
   - An overlay over the machine area shows four rows, II–V, with two options each. The chosen option is highlighted, a pending one is marked, and unreached stages are greyed out. Hovering shows the full name and description.
   - Re-choosing takes two steps: click the other option (a client-side candidate), then press "Re-choose", which shows the cost.
   - An empty reached stage is chosen with one click, for free.
4. **Sockets:**
   - The base slot stays visible, with 1–3 socket frames by stage: none at I–II, then 1/2/3 at III/IV/V.
   - Clicking an empty frame while carrying a splitter inserts one: the server takes 1 from the carried stack.
   - A filled frame has "Remove" with its cost of 1 Ender Aster. The splitter goes to the inventory, or to the player's feet.
   - The frames show the boss's colour and name.
5. **Where editing is allowed:** perks and sockets can be edited at a station of the piece's own set (`Weapons.station(SetId)`) and at the Ascension Altar. Elsewhere the two tabs show a refusal note and the server refuses every button, which a test covers. The Evolve tab's pending pick works at the station that does the stage-up.
6. **Buttons:**
   - One id table in one class, shared by the screen and the tests (the `TrialAltarMenu.button` pattern).
   - The server re-checks every click: the tab, the stage, the station, the cost, the carried item.
   - A refusal goes to the action bar and names the reason.
   - The client sends `handleInventoryButtonClick`.
   - ContainerData grows on both sides. The bank balance comes through `CAMenu.longData` if the screen shows it.
7. **A shared station:** every viewer sees the same base. The clicking player pays. Call `items.setChanged()` after every server edit (station.md §1.6).
8. **The Ascension Altar:** keep the Zenith Sigil's `useItemOn`, the tier cycle on sneak-click, the NBT keys, the slot order and the JEI catalysts (station.md §1.7).
9. **Art:**
   - The tab and frame sprites go in a new `station_tabs.png` (or the free atlas area).
   - The five station PNGs stay byte-identical, and so does the JEI crop (u24 v12 124×62).
   - The art task stops before its commit for the coordinator's look (R5) and adds its generator to the byte proof (bench_tests_show.md §6).

## E. Perk notes (numbers the spec leaves open are the coordinator's defaults; the planner may refine them, with reasons in BALANCE)
Every perk is tested on its own. EN and DE names are final in LangGen and fit-tested.

**Helmet**
- **Hunter's Sight:**
  - client only: a monster under the crosshair within 32 blocks glows for 5 s, for the wearer alone (the C.6 mixin);
  - the server does nothing;
  - the pure tracker (which entity, until when) is a class the GameTests can call.
- **Clear Head:** in `MobEffectEvent.Added`, Blindness and Nausea get half their duration, through an AT on `MobEffectInstance.duration`. Test a fresh effect and one that refreshes an existing effect.
- **Headhunter:** see C.5.
- **Vigilance:** −25 % on a projectile from behind (the dot rule in hooks.md §2.5).
- **Weak Spot:** +10 % when the target is under 30 % health, bosses included.
- **Iron Will:** +4 % ward while under 30 % health (B.6).
- **Focus:** +50 % on every 5th main-target hit on the same target. Keep one counter per player and target; switching target resets it.
- **Presence of Mind:** vanilla Resistance II for 2 s after a hit that takes more than 20 % of max health after armour, at most every 30 s (`PlayerStamps`).

**Chestplate**
- **Battle Lust:** see B.8.
- **Padding:** +2 max health.
- **Lifesteal:** 3 % of melee damage dealt, healed at Post from `getNewDamage`; boss cap in G.2.
- **Bulwark:** −25 % knockback from bosses. It applies to boss knockback events and, through a victim factor in `SafePush.of` for bosses only, to boss pushes. A boss's push is reduced, never cancelled.
- **Bloodrush:** +5 % per kill in the last 10 s, at most 3.
- **Second Skin:** a transient `MAX_ABSORPTION` of +4, and every 20 s absorption becomes max(current, 4).
- **Titan Heart:** +10 % while above 80 % health.
- **Unbending:** +4 max health, and −15 % on a hit that takes more than 30 % of max health. The cut goes in Pre, before LOWEST.

**Leggings**
- **Charge:** +10 % speed while the server sees `isSprinting()`.
- **Firm Stance:** −10 % knockback taken (B.6, B.9).
- **Breakthrough:**
  - every 10 ticks while sprinting, monsters within 1.5 blocks (no bosses, hitbox at most 1.0 × 2.0) are pushed 0.6 blocks sideways;
  - `SafePush`, horizontal (R12).
- **Endurance:** a tick diff of the exhaustion level, refunding 25 % of each rise.
- **Nimble:** +10 % speed for 3 s after taking a hit.
- **Rock:** −15 % damage while sneaking, a ward.
- **Hunting Fever:** +15 % speed while the wearer is a participant of a living boss outside a scene.
- **Roots:** no knockback while sneaking (`LivingKnockBackEvent`) plus a 2 % ward. Boss pushes through `SafePush` still apply (§3.3).

**Boots**
- **Light Foot:** `STEP_HEIGHT` +0.5.
- **Soft Landing:** ×0.5 fall damage (B.13).
- **Spring:** `JUMP_STRENGTH` set so the jump goes 1 block higher. Compute the value with a pure ballistic test using vanilla's gravity and drag.
- **Sure Footing:**
  - `MOVEMENT_EFFICIENCY` 1.0 covers soul sand and honey;
  - the C.6 mixin covers ice and cobwebs.
- **Stomper:**
  - landing from 4 or more blocks: 1 damage per block fallen above 3, at most 8, to monsters within 3 blocks, bosses included;
  - a side hit, with an Fx ring readable by day;
  - it fires together with Titan Stride, which is fine.
- **Featherfall:** `SAFE_FALL_DISTANCE` +5, so falls up to 8 blocks are safe (B.13).
- **Double Jump:**
  - The client sends the C.7 payload when jump is pressed in the air and the boots have the perk.
  - The server checks:
    - not on the ground, alive, not a spectator, not creative;
    - not flying, gliding, riding or in a fluid;
    - `!SkyBinding.bound`, not Grounded;
    - `mayfly` is false (the Ascendant flight wins);
    - at most every 3 s.
  - It then sets the vertical speed 0.5, `hurtMarked`, and resets the fall distance.
  - The client may predict the jump.
- **Air Step:**
  - The server sees the player leave the ground without a jump that tick and sets `GRAVITY` ×0 for 10 ticks, once per airtime, under the same checks as Double Jump.
  - A jump or a landing ends it.
  - It is synced, so the client follows one round trip later; the notes say so.

**Sword**
- **Edge:** +5 %.
- **Flow:** `ATTACK_SPEED` +5 % in the main hand.
- **Keen Edge:** see C.5.
- **Bleed:**
  - 1 damage per second for 3 s as a side hit, refreshed by each main-target hit;
  - a mod `MobEffect` that keeps the attacker (pattern `BLINDED`);
  - bosses included.
- **Execution:** +20 % against a target under 25 % health, +10 % against a boss.
- **Scythe:** `getSweepHitBox` grown ×√1.5 in x and z for +50 % area, still limited by the vanilla reach check.
- **Star Blade:**
  - every 4th main-target hit sends a wave 6 blocks forward from the player's yaw (horizontal; `BossFx.prepare` refuses a vertical look);
  - it deals 50 % of the held weapon's attack damage as a side hit to every monster in a 1.5-block-wide lane, except the target struck.
- **Soul Harvest:** a kill heals 4 health.

**Battleaxe**
- **Heft:** +5 %.
- **Woodcutter:** see B.7.
- **Cleaver:** see B.14.
- **Concussion:** Slowness I for 1 s; skips bosses (B.12).
- **Quake:** a crit sends out a shockwave of 30 % of the weapon's attack damage to monsters within 3 blocks of the target, except the target (side hit, Fx).
- **Armourbreaker:**
  - −2 armour for 5 s, stacking up to 3 times;
  - a mod `MobEffect` with an amplified `ARMOR` modifier;
  - against bosses see B.14.
- **Executioner's Axe:** +25 % on a fully charged blow (`getAttackStrengthScale(0.5f) > 0.9f` in the swing).
- **Whirlwind:** sneak + hit: 60 % of the weapon's attack damage to every monster within 3 blocks except the target (side hit), every 6 s, with an Fx spin.

**Multitool**
- **Efficiency:** `BLOCK_BREAK_SPEED` +15 % in the main hand (synced, so client and server agree).
- **Fortune's Favour:** see B.7.
- **Long Reach:** `BLOCK_INTERACTION_RANGE` +1 in the main hand.
- **Smelting:**
  - ores and raw ore drops come out smelted, through the smelting recipe, with the recipe's XP;
  - it runs before the existing direct drops;
  - not with Silk Touch.
- **Tunneler:**
  - while sneaking, the area grows by one ring: 3×3 on a Titan multitool, and 5×5 where the existing 3×3 is switched on (Imperial and later);
  - the hardness rule and the per-block `destroyBlock` stay.
- **Lumberjack:**
  - breaking a log fells the connected logs, at most 128, breadth-first;
  - each log goes through `destroyBlock`, so arena and boss-block refusals hold.
- **Vein Finder:**
  - breaking an ore mines the connected blocks of the same ore, at most 16;
  - vein and tree mining win over the area for ores and logs, and the area mines everything else;
  - ore resonance counts each ore mined.
- **Magnet:**
  - mined drops and their XP go straight to the holder;
  - loose items and XP orbs within 6 blocks fly to the holder while it is held;
  - the item part is already on Void and Ascendant multitools; the XP and the pull are new.

**General**
- The nesting guard for area, vein and tree mining moves out of `WeaponAbilities` into one shared place.
- Fix `broke` ignoring `isCanceled()` (hooks.md §4.3).

## F. Socket powers
Armour powers act from every worn piece, and weapon powers only from the main hand. Each is counted at most 3 times, with linear values (B.4, B.5), and each is tested on its own, including on a boss where the spec limits it.
- **Frost:**
  - armour: attackers get Slowness for 1 s per copy; never a boss.
  - weapon: Slowness for 2 s per copy; never a boss.
  - On Frost and Ascendant weapons the existing Frost slow already covers it; note that in BALANCE.
- **Tide:**
  - armour: ½ heart every 10 s in water or rain (the amount per copy);
  - weapon: a small horizontal `SafePush` of 0.3 per copy with a small wave Fx; never a boss.
- **Storm:**
  - armour: +5 % speed per copy;
  - weapon: a 10 % chance per copy, rolled from the attacker's random, of a visual bolt plus 2 damage as a side hit; bosses included.
- **Magma:**
  - armour: attackers burn for 2 s per copy;
  - weapon: the target burns for 3 s per copy (vanilla fire keeps the longer burn).
- **Sentinel:**
  - armour: a 1.25 % ward per copy (B.6);
  - weapon: 5 % armour pierce per copy (B.14).
- **Ender Colossus:**
  - armour: a 10 % projectile dodge per copy, remembered per projectile UUID, with a short sideways teleport to a safe spot;
  - weapon: +0.5 `ENTITY_INTERACTION_RANGE` per copy.
- **Astral Seraph:**
  - armour: −15 % fall damage per copy (B.13);
  - weapon: +10 % against flying monsters per copy. Define "flying" by a tag or by class (FlyingMob, the Phantom, and the mod's fliers), and test it.
- **Nebula Leviathan:**
  - armour: a 5 % melee dodge per copy, in `invulnerableTo`, remembered per source and tick, with a mist Fx (B.15);
  - weapon: Supernova's blind for 1 s per copy; never a boss.
- **Sun Herald:**
  - armour: ½ heart every 8 s in daylight under the open sky;
  - weapon: +10 % against undead per copy (`EntityTypeTags.UNDEAD` or the mob type check of 1.21.1).
- **Void Sovereign:**
  - armour: +2 max health per copy;
  - weapon: 2 % lifesteal per copy (G.2).
- **First Ascendant:**
  - armour per copy: a 1 % ward, +1 max health, +3 % speed;
  - weapon: +5 % damage per copy.

## G. Caps and boss limits
1. **+30 %:** `Build.bossFactor(attacker, boss, source)` sums every percentage bonus from perks and powers. That covers the damage perks, the crit perks on a crit, Focus, Battle Lust, pierce and shred (B.14), Seraph and Herald when they apply, and the First Ascendant weapon power. It returns `1 + min(0.30, Σ)`.
   - For a CelestialBoss it is applied inside `BossCounters.bossHit`, before the stagger and the 8 % cap.
   - For other bosses (`AbilityTargets.boss`) it applies on incoming at HIGH, beside `otherBosses`.
   - For non-bosses it is uncapped, on incoming at HIGH.
   - Never add a percentage at NORMAL (hooks.md §2.3).
   - The existing tests that pin `bossHit` keep perk-free players.
2. **5 % lifesteal against a boss:** at Post, heal `min(Σ lifesteal, 0.05) × getNewDamage()` when the victim is a boss. Σ is Lifesteal plus the Void Sovereign weapon power. The Void weapon's own heal stays separate and unchanged. Against non-bosses it is uncapped.
3. **Never against a boss:** slow, blind, glow effect, push, pull, fool. Damage hits bosses normally through their hurt.
4. **Side hits** follow C.8. Bleed's ticks on a boss are side hits, each through the 8 % cap.
5. **Double Jump and Air Step** under the bound sky or while Grounded: tested with a seam on `SkyBinding.bound` (a test-only override in the mod's test hook style) plus one real Zenith run with grid id 182 or higher.
6. **Warning zones, the one-shot cap and the seals:** victim cuts at NORMAL (Rock, Unbending, Vigilance, the wards) cut the already-capped hit, as C1's ward does. The one-shot cap stays at HIGH plus the LOWEST backstop.

## H. Fairness and the gear score
1. `Stages.asFirstStage` also drops PERKS and SOCKETS, and returns early only when a stack has none of STAGE, PERKS and SOCKETS.
2. Every perk and power modifier, whether item or player-level, uses `Stages.modifierId`, so `GearScore.itemOnly` skips it.
3. No perk or power uses a vanilla effect the score counts. Strength is out (B.8). Resistance in Presence of Mind is not counted (hooks.md §6.2); the plan verifies that in the code.
4. **Tests:** a full build of perks and sockets on every piece leaves the gear score exactly equal to the same gear without perks and sockets. Check it both through the item event and through the player modifiers, and include the bench's reference build.

## I. Coins
1. **`Coins.format` never uses the system locale.** Grouping follows the reader's language: '.' for a language code starting with "de", ',' for everything else.
   - Client callers use the client's selected language.
   - Server callers format for the receiving `ServerPlayer` (`clientInformation().language()`).
   - Fix all 10 call sites (station.md §2), and pin EN and DE in tests, independent of the machine. `TrialMenuTests`' FontWidths fits then stop depending on the machine.
2. **Paying:** C2's costs use `Coins.pay` as it is (inventory or bank, one of the two).
   - A refusal names the shortfall, price − max(carried, bank), and says that one source must cover it.
   - Creative pays nothing, as at the pylon.
3. **PylonBlock** stops taking items when `pay` fails: check `pay` before anything is taken, or take nothing until it succeeds. Add a test.

## J. Display, Codex, JEI
1. **Tooltip:** the C2 lines go after `ArmorStages.tooltip`, so its lines 0 and 1 stay pinned.
   - The perks of reached stages show the chosen name; an empty one shows "choose at a station"; a pending one shows "next: <name>".
   - Sockets show a "◆" in the boss's colour, the boss's name and the power's line.
   - A copy over the cap is marked while worn or held: the client tooltip event (`WeaponsClient`) with the local player's gear. Copies are counted in a fixed slot order: feet, legs, chest, head, then the main hand for weapon powers.
2. **The splitter's tooltip:** a splitter with a boss adds its armour and weapon power lines after C1's two pinned keys. The plain splitter stays as pinned.
3. **Codex:** "Perks" and "Sockets" sections after `evolution_sets`, with anchors `evolution_perks` and `evolution_sockets`, plus a pointer in `weapon_evolution`.
   - The `.p` blocks are split per item kind.
   - A drift test checks every perk's name and numbers, and every power's, in EN and DE, against the code. Codex arguments can't carry translation keys (station.md §0.10).
   - No heading may end a page.
4. **JEI:**
   - A "Sockets" category: 11 recipes in `BOSSES` order, the splitter as input, both powers drawn, and the five stations as catalysts. It has a pure layout class with no JEI imports and an EN/DE fit test.
   - Perk info pages per item kind, built from the same name and description keys.
   - Gear keeps no subtype interpreter.
5. **Numbers in German text:** `0,5`, `10 %`, `4.000`; write `%%` in lang, and no tooltip line ends with a period (station.md §7).

## K. The bench (§6.4)
1. **The stages alone (C1's run, no perks or sockets):** the tier V goal ≤ 1.5 and floor ≥ 1.0 stay checked, unchanged.
2. **The reference build:** a second tier V run, with C1's gear plus:
   - the A perk for every reached stage on every evolving worn piece and on the held sword;
   - sockets 1/2/3 at III/IV/V on the same pieces:

     | Rows | Splitters |
     |---|---|
     | frost and magma titans (tide gear) | Tide Titan |
     | tide and storm titans (frost gear) | Frost Titan |
     | Sentinel and Colossus (Titan gear, frost weapons) | Frost Titan |
     | Seraph, Leviathan, Herald (Imperial) | Sentinel Construct |
     | Void Sovereign (Stellar) | Astral Seraph |
     | First Ascendant | First Ascendant |
   - It is checked twice:
     1. the measured fight: goal ≤ 1.5 and floor ≥ **0.85**;
     2. the worst case at the cap: the stage-only ratio ÷ 1.30 ≥ 0.85. The bench has no crits or sweeps, so it underestimates real play.
   - The new constant `BUILD_FLOOR = 0.85` sits beside C1's constants.
3. **Where it plugs in:**
   - `BenchCompat.prepare`, after `stageGear` (bench_tests_show.md §2.6).
   - No C2 symbol goes into `BossBench`, `BenchGear`, `BenchTests` or `BossReference`.
   - Player-level modifiers are synced through `BenchCompat.syncBonuses`.
4. **The B1 bench** is rerun once at the end and compared with BALANCE's C1 table.
5. **If a check fails,** report it to the coordinator with the numbers before any tuning. Never touch a boss value.
6. **The report:** a BALANCE section in C1's form (bench_tests_show.md §2.6).

## L. Tests and process
1. **Tests the spec names (§6.2):**
   - one per perk (56) and one per power on armour and on a weapon (22);
   - the stacking cap, the two boss caps, Double Jump and Air Step bound and Grounded;
   - choose, re-choose and costs, the free choice;
   - insert and remove;
   - upgrade return and clear, with B.3's confirm flow, offline and full-inventory cases;
   - the gear score;
   - the wrong station.

   Plus:
   - every guarded path from C.11;
   - the coin format, the shortfall and the pylon;
   - the stage-up gate on a real ticked station;
   - the menu's server checks;
   - the mixins' static methods;
   - the payload's server checks;
   - the side-hit helper keeping the hurt cooldown;
   - the components' codecs (unknown ids, absent = none);
   - the bench pins.
2. **Batches and grids:**
   - Name batches `c2_*`. Give their own batch to: the boss caps, Hunting Fever, cross-player things, station menus, config switches.
   - Grid ids start at 182.
   - The plan keeps a count table per task. The base is 1966.
3. **The process rules are C1's** (scratchpad `c1/tasks/00_header.md`, `c1/context.md`):
   - commit as Bleron with the exact trailer, one commit per task, review fixes as their own commits;
   - never push, never `gradlew --stop`, never `git stash`, never amend, never `sed -i`;
   - keep each file's line endings, and make new files LF;
   - run the encodings check before each commit, and keep runData clean;
   - German number style in text;
   - no "Task N" or "the plan" in code comments;
   - run the subset, then the mutations, then one full suite (8.4–8.8 min).
   The planner writes a C2 header from C1's and updates the run times.
4. **Look gates (R5):** the station art, the station screen with its tabs (EN and DE), and every Fx (Star Blade, Quake, Whirlwind, Stomper, the Storm bolt, the Tide wave, the Nebula mist, the Colossus teleport) stop before the commit for the coordinator's look. Fx are readable by day (LANE-GUIDE §3.10).

## M. Showcase, gallery, docs
1. **Showcase:**
   - `c2Shots()` after `c1Shots()`, gated the same way, with names `c2_*` and `hud_c2_*` (filter `(hud_)?c2_.*`);
   - the station's three tabs in EN and DE: Evolve waiting for a pick, Perks with chosen/greyed/pending and the Re-choose cost, Sockets with the Remove cost, the confirm flow;
   - the tooltip's stones;
   - Star Blade's wave, Double Jump, the Storm bolt, Magma fire, Whirlwind, Stomper;
   - the Codex sections in EN and DE (`C2_LONG`), and JEI's Sockets category and perk pages;
   - every frame shootable alone.
2. **Gallery:** the coordinator's job. The plan only lists the shots and their German captions.
3. **Docs:**
   - BALANCE: a C2 section in C1's form;
   - LANE-GUIDE: §3.18 and rules 26 and on (the dispatch, side hits, the caps, mixins need a decision, the payload);
   - the notes for D and E: mixins, the payload, the components, the tabs and the GUI art.
4. **preview15 notes:**
   - in German, in the form of preview14's;
   - a rollback warning: stacks with perks or sockets don't survive opening the world in preview14 or earlier, and socketed splitters go with them.

## N. Suggested order (the planner may change it with reasons)
1. Components, `asFirstStage`, `Empire.upgrade` clearing, the C.11 guards, the grid 11 log.
2. The `Build` dispatch, the side-hit helper and its damage type, the caps in `bossHit` and the lifesteal cap, per-player counters, the real-swing and crit marks.
3. Coins: the format, the shortfall, the pylon.
4. The station menu, server side: tabs, ids, the pending pick and the gate, choose and re-choose, insert and remove, the confirm flow, the wrong station.
5. The station screen, the tabs and the art, the JEI GUI handler (look gate).
6–12. Perks: helmet (with the mixin infrastructure), chestplate, leggings, boots (Sure Footing's mixin, the payload), sword, battleaxe, multitool (the shared nesting guard).
13–14. Socket powers on armour, then on weapons.
15. Tooltips.
16. The Codex and its drift tests.
17. JEI: the Sockets category and the perk pages.
18. The bench: the reference build, the two floors, the B1 rerun.
19. The showcase steps.
20. Docs: BALANCE, LANE-GUIDE, the D/E notes.
21. The closing: three runs, runData, encodings, art proofs, the commit list, preview15 and its notes.

---

## 2. Answers


All ten questions are answered as the planner recommended (`planner_notes.md` §1). Where an answer adds something, it is noted.

- **Q1:** The Void Sovereign armour health (+2 per copy) and the First Ascendant armour health (+1) are transient player modifiers.
  - Rule: an item modifier is used only where one item can never pass the ×3 cap (main-hand powers, every perk).
  - The player sync runs before `restoreHealth` (R10), from the tick and from `syncBonuses`.
- **Q2:** Featherfall works in `LivingFallEvent`: the distance minus 5, never below 0, and nothing while Grounded.
- **Q3:** Firm Stance also takes −10 % off boss pushes, through the `SafePush` victim factor. With Bulwark as well, the push is ×0.9 × 0.75. Roots stays as decided.
- **Q4:**
  - The factor scales only the horizontal change: `cur + (v − cur) × f`.
  - The three pull sites call a new `SafePush.pull(e, v)` with no factor. That is a one-word change in each of three boss files, named in LANE-GUIDE and listed in BALANCE.
- **Q5:** The side-hit damage type is in `#minecraft:bypasses_cooldown` and `#minecraft:no_knockback`. Armour applies. It is not in `bypasses_armor` and not in `no_anger`.
- **Q6:** The main-target rule:
  - (a) a hit is a main-target hit if it lands on the target this tick's `AttackEntityEvent` marked for the player;
  - (b) a `playerAttack` with no mark for the player this tick also counts, unless it is inside `Build.abilityHits(...)`.
  - The blink shockwave and the dash tear are wrapped in `Build.abilityHits`.
  - One test covers all four cases: a real swing, a sweep victim, an ability hit, and a bare `hurt`.
- **Q7:** Crafting repair is refused for any stack with STAGE above I, PERKS or SOCKETS, through an `isRepairable` override. This fixes an existing loss (stage, resonance and enchantments). List it under "Changed for existing gear". The grindstone and anvil guards are as in your facts 7.
- **Q8:**
  - Within 8 blocks, an online player gets the splitters in the inventory, or at their feet when it is full.
  - An offline player gets them through `PendingItems.add`.
  - An online player farther away gets `add` and then an immediate `TrialFlow.deliverOwed`, which is made public.
  - The pending message's EN/DE text is widened so it also names a station.
- **Q9:** Picking, re-choosing, inserting and removing ignore the station's condition. The condition gates only recipes and stage-ups.
- **Q10:** The stage-only tier V test's `tierProblem` checks ÷1.30 ≥ 0.85 itself. The build test checks the goal ≤ 1.5 and `BUILD_FLOOR` on its measured ratio.

Facts accepted:
- Grid 11 needs one sentence in BALANCE.
- 13 `Coins.format` calls.
- The pylon fix is `canPay` before anything is taken.
- The socket keys join `AscendantTextTests`' list.
- The mixin points.
- `GetEnchantmentLevelEvent` has no tool-use context.
- The C.11 paths.
- Both cooldown fields must be restored.
- `bossFactor` is a pure query.
- The Void Sovereign row is perks only.
- `hasClickedOutside` is overridden.

Task list accepted as proposed: 25 tasks, 121 new tests, 1966 → 2087.

---

## 3. Rulings during planning


1. **Two modifier id kinds (review A, C1):** `Build.modifierId(name)` = `celestialascent:stage_build_<name>` is for ITEM modifiers only (BuildEvents.itemAttributes). Player-level modifiers use the new `Build.playerModifierId(name)` = `celestialascent:stage_build_player_<name>`. `Build.isBuildModifier(id)` is true for either kind; the new `Build.isPlayerModifier(id)` is true only for the player kind. `Build.syncPlayer` sets and removes only player-kind ids and never touches an item's modifier. Tests of conditional player modifiers (Charge, Nimble, Hunting Fever, the Storm/First Ascendant speed, Second Skin's MAX_ABSORPTION, Air Step's GRAVITY, the Void and First Ascendant armour health) read `Build.playerModifierId(...)`.
2. **Melee gate in the dispatch (review A, I1):** `Hooks.percent`, `Hooks.pierce` and `Hooks.lifesteal` are asked only for melee hits (`Build.melee(p, src)`): a side hit, a projectile or magic never gets Σ, pierce or lifesteal. Your hooks need not check `hit.melee()` for these three. Task 14 (Edge) asserts ×1 for a side hit and for an arrow.
3. **SafePush knockback (review A, I2):** `SafePush.knockback` (BossKnockback's velocity for a knockback event) takes the unfactored path, as `SafePush.pull` does. A knockback event is cut once, by `Hooks.knockback` (Bulwark only when `byBoss`, Firm Stance always). The victim factor in `SafePush.of` (`Build.pushFactor`) is for boss pushes that are no knockback event.
4. **Respawn (review A, I5):** `Build.forget(UUID)` runs at logout AND at respawn (`BuildEvents.respawn` on `PlayerRespawnEvent`). Per-player state of a part is registered through `Build.onForget`; what must outlive a death is a `PlayerStamps` stamp or `PERSISTED_NBT_TAG` data.
5. **Mixins:** api.md §8 pins three mixins (the header's "two" is wrong).
6. **The grindstone (review A, I3):** `BuildGuards.grindstone` refuses any bottom piece that the crafting repair refuses (stage above I, perks, sockets). Tasks writing BALANCE or showcase text: the anvil repairs as before; the grindstone no longer merges an evolved piece.

## Added after the planner applied review A
7. **`Build.whole(e)`** (a PartEntity's parent, e.g. the Ender Dragon's parts) is used in the swing and crit marks: compare targets through it (api.md §4).
8. **Proofs owed by later tasks (review A, M8):** Task 10's Focus test or Task 14's Star Blade test must prove the `Build.abilityHits` wraps (the blink shockwave and the dash tear are no main-target hits), with a mutation that removes a wrap. Task 18 must prove the +30 % factor through `BossCounters.bossHit` on a real CelestialBoss, with a mutation.
9. **Rename (review A, M13):** Multitool II A is now "Quick Hands" / "Flinke Hände" (id `EFFICIENCY` and its lang key unchanged), so it doesn't share the vanilla enchantment's name.
10. **Dodges and fixed costs (review A, M10):** `BuildEvents.invulnerable` returns early for `BYPASSES_INVULNERABILITY` and `BYPASSES_EFFECTS`, so dodge hooks never see the fixed costs; hazards (`BossHazardDamage`) are still each dodge's own check (B.15).

## Coordinator rulings after Parts B, C1 and E came in
11. **Showcase ownership:** Task 9 creates `Showcase.c2Shots()`, its gate and `S2\t09\run_showcase.sh` (lane c2). Every look-gate task after it (13 Stomper, 14 Star Blade, 15 Quake and Whirlwind, 17 Nebula mist and Colossus teleport, 18 Storm bolt and Tide wave) adds its own frames to `c2Shots()` (named `c2_<fx>` / `hud_c2_<fx>`, every frame shootable alone, set up in shot-less steps before it) and runs ONLY those frames through `S2\t09\run_showcase.sh '<regex>' <tag>` and the c2 lock, before the commit, for the coordinator's look. Task 23 adds the remaining frames (Double Jump, tooltips, Codex, JEI, the Magma fire, whatever the tasks list) and runs the whole `(hud_)?c2_.*` set once.
12. **German terms** in every text: "Perk/Perks", "Sockel", "Aufwertung" (upgrade), "Aufstiegssplitter" (never "Splitter" alone); perk and power names only from Task 4's table.
13. **Accepted from Part C1:** Air Step hovers only past a real drop (no block within 1.05 below the feet). Double Jump is server-side from `getKnownMovement` + `hurtMarked`, with no client prediction.

### Header and cross-part fixes


1. Full suites and bench runs always go through the shell's background mode with a log file; wait for the notification, then read the pass line (review E I5). Applies to every task.
2. The showcase runs in Task 9, in every look-gate task for its own frames (13, 14, 15, 17, 18) through S2\t09\run_showcase.sh, and in Task 23 for the rest (api_changes_1 item 11). The count table marks Task 13 as a look gate.
3. Batches added by the parts: c2_hits_boss (T6), c2_station_upgrade_confirm (T8), c2_sword_boss (T14), c2_axe_boss (T15), plus any others named in api_additions_*.md "Header fixes".
4. Task 14 adds gen_effects.py to tools/art/proof/regen_all.sh (two new effect icons; grounded.png stays byte-identical); the art proof also runs in Task 14, not only Task 9; Task 25 expects the final exit-line count.
5. api.md §7: the Remove id scheme REMOVE = 100 + frame × REMOVE_STRIDE + bossIndex (ids 100–135), Button's sixth component `boss`, the `socket_moved` key (api_additions_B "Header fixes").
6. The api additions of every part (api_additions_B, C1, C2, D, E) are merged into api.md as "added by Task N".
7. Breakthrough's 0.6 is a push SPEED (≈1.3 blocks on the ground), a coordinator ruling (review C1 I2); decisions.md E's "0.6 blocks" wording is superseded.
8. Task 10's subset regex must include c2_hits_boss (review C1 I1); any later subset regex that names c2_hits must too.

---

## 4. Rulings during execution

They win over everything above.

- **B.17 (after Task 12's review):** knockback resistance multiplies after the knockback event, and every full set at stage V has KR ≥ 1.0. So Roots' "no knockback while sneaking" alone does nothing in its own stage-V use. Roots therefore also halves bosses' pushes while sneaking (`Build.pushFactor` ×0.5). `Build.pushFactor` has a floor of 0.5: a perk may weaken a boss push down to half, never cancel it (§3.3). The texts are EN "While sneaking: no knockback, bosses' pushes halved and 2%% less damage taken" and DE "Beim Schleichen: kein Rückstoß, Stöße von Bossen halbiert und 2 %% weniger Schaden". Aimed throws (the Ender Colossus) check their landing at the factored reach. Aloft pushes take the factor too.
- **B.18 (after Task 16's review):** Lumberjack never fells a group that looks built. That means a stripped log or stripped wood in it or broken, or any of its logs next to (26-neighbourhood) planks, wooden slabs or stairs, doors, trapdoors, fences, gates, signs, beds, glass, panes, chests, torches or lanterns. Then the broken log breaks alone. The multi-breaks skip what vanilla refuses for the first block (`mayInteract`, unbreakable, destroy progress 0). On a Lumberjack multitool the 3x3 mines logs wherever no tree is felled.
- **B.19 (after Task 17's review):** a dodge never works against what a warning zone announced. A zone bars it while shown, then until its attack run's recovery begins or the run ends, plus `ZONE_GRACE` ticks, and at any height over the zone (outline only). The Colossus's step never ends in a zone. Frost and Magma answer only blows that landed: no boss hazards, no hit a shield blocked whole; a hit absorption took counts.
- **B.19, completed (after Task 19):** a dodged boss blow covers the same boss's same attack run for 10 ticks (`DODGE_HOLDS`), never inside a zone. A steady zone whose attack was cut short still bars for its plain grace, since its hit still comes (Storm's `chain_lightning`).
- **B.20 (after Task 18's review):** a player's push on a monster never makes a hit weaker. Fliers take it whole, with no landing check; on the ground the strongest safe share of the push is added to the motion the target has; if none is safe, nothing is added. The Tide splitter follows all of it; Breakthrough and the Titan strike only the part for fliers.
- **B.21 (after Task 18's review):** the Nebula weapon power blinds the same target at most once every 5 s (1 s a copy), since the spec says "briefly" and 1 s on every hit is a permanent blind. The Supernova is untouched.
- **B.22 (after Task 18's review, narrows B.18):** a standing torch does not mark a build; wall torches and lanterns still do.
- **B.23 (after Task 19's review):** gear with build lines (stage II and up) has two tooltip pages. Normal: the piece (stage, ward, perks, sockets with their texts). Shift held: the set or the weapon's abilities. Equal stones share a line. Limits: 270 pixels at 480x270 with four enchantments, 240 at 427x240 without. Stage I gear is unchanged.
- **B.24 (after Task 19's review):** the Void Sovereign's chain yank counts as announced although it strikes outside its ring: no dodge. One dodge counts for the same attacker (any mob) within the hold, and nothing is rolled while the hurt cooldown would swallow the blow.
- **B.25 (after Task 20's review, replaces J.3's place):** Perks and Sockets get a Codex chapter of their own (id `builds`, "Perks & Sockets" / "Perks & Sockel") right after Armor Evolution, with a heading per kind of gear.
- **Listener rule (after Task 18's review):** two of the mod's listeners on one event at one priority must not depend on each other's order (a jar registers classes in another order than the dev folder). What a multitool's break does is decided once, before the first extra block goes. The coordinator checked every same-priority pair: only the multi-break (fixed) and the dodge against a set's immunity (`BuildEvents.invulnerable` to LOW) depended on it.
- **B.26 (after Task 21, completes B.23):** an armour piece's page starts with "<set name> · Hold Shift: set bonuses" on one line, so no page needs a row more than the screen has, full resonance included. The piece's page without enchantments must also fit 480x270 in every inventory column, not only over worn armour.
- **B.26, completed (after Task 21's review):** the hint reads "Shift: set bonuses" / "Umschalt: Set-Boni"; at full resonance the ready text replaces the bar on the stage line; at stage V the ward joins the stage line in a short form; a power with every stone over the cap shows no power text; no hint where nothing is behind Shift.
- **B.27 (after Task 21's review):** the Ender Colossus's step lands level first, then on a low step up (`maxUpStep`), only then up to 3 blocks lower. It never ends in or on anything that hurts (own tag `unsafe_step`; `unsafe_landing` stays the pushes').
- **B.28 (after Task 21's review, narrows B.24):** a blow stronger than the last one, which the hurt cooldown lets through for the difference, gets the Nebula's roll like any other, where its amount is known; the dodge sets the amount to 0 and never cancels the event. A blow the cooldown swallows still rolls nothing.
- **B.29 (after Task 22's bench):** "at most +30 % against a boss" is meant literally: in health lost. Until now the build's factor multiplied the raw hit, and armour lets a larger share of a larger hit through, so a hit at the cap took x1.30 to x1.457. The build's factor on a `CelestialBoss` therefore leaves `BossCounters.bossHit` and is applied in `CelestialBoss.finalDamage`, after armour, enchantments, effects and the other listeners, before the boss's own cut (ward, shell) and the safety net. With the bonus a hit still never takes more than 8 % of max health. Weakness, oil, Stage Breaker, the Crown and the stagger bonus stay before the cap and the armour, as they were before C2. Anything but a `CelestialBoss` (the Wither, the Ender Dragon, realm seals, monsters) stays as it is, in the HIGH listener.
- **Known limit (after Task 22):** the tooltip of gear with four enchantments may be taller than the screen in the middle inventory columns (up to 305 of 270 pixels in German), and so may its Shift page there. Accepted; BALANCE names it.
