# Ranged weapons (Celestial Ascent 2.0, sub-project D, part 1): design

Agreed with the user on 2026-12-27: the order of D, the strength of the ranged weapons, and that everything else is decided by recommendation and built directly ("passt alles direkt umsetzen"). So this spec has no open questions for the user; each choice below gives its reason. It builds on:
- C: Evolution 2.0, `2026-12-20-evolution-2-design.md` (stages I–V, perks, sockets, the caps);
- the weapons, `2026-11-18-weapons-design.md`;
- BALANCE, "Notes for D and E".

## Where D1 sits
| Part | Contents | Ends with |
|---|---|---|
| **D1 (this spec)** | **a bow and a crossbow for each of the five sets, in 3D, with stages I–V, their own perks, and sockets** | **preview16** |
| D2 | 3D models for the 15 existing weapons in all five stages | preview17 |
| D3 | shield and relics | preview18 |
| E | the port pass into all 21 targets, then 2.0.0 | 2.0.0 |

## Decisions
1. **Strength (user):** sustained ranged damage is about 80–85 % of the same set's sword. The bow is quick and mobile, the crossbow slow with a hard single hit.
2. **Which weapons:** ten new items, `<set>_bow` and `<set>_crossbow` for titan, imperial, stellar, void and ascendant. After D1 there are 25 weapons, 9 perk kinds and 72 perks.
3. **The arrow belongs to its weapon.** Whatever an arrow does follows the bow it was shot from, as that bow was at the shot, never the item in hand when it lands.
4. **Damage is a fixed number,** shown in the tooltip: no random crit, no loss over distance, no gain from a faster arrow.
5. **3D from the start.** The look sets the style D2 carries over to the other weapons.
6. **Fairness** (C's rule): no boss is made tougher or weaker. The bosses' answer to archers (gap closers, the projectile ward) stays as it is.

## 1. The items

### 1.1 Making them
- At the Titan Forge, a vanilla bow or crossbow becomes the titan one, for the same materials as the titan sword (one core, 4 Titan Shards). There is no netherite bow to start from.
- Every later set follows at its own station for its usual materials. Enchantments, name and a loaded bolt carry over; the evolution starts over, as for every weapon.
- Titan bows and crossbows carry an element, and can be re-infused.
- They evolve like the sword and battleaxe of their set: same resonance, stations, splitters and materials.

### 1.2 Properties
- Durability, repair material, enchantability, rarity and fire resistance are the set's. The Ascendant ones are unbreakable.
- They are no melee weapons: no attack damage and no attack speed on the item.
- They use normal arrows from the inventory, spectral and tipped arrows too. The crossbow takes arrows only, no firework rockets: a rocket knows no weapon, so none of this would apply to it.
- They shoot from either hand. Perks and sockets act only from the main hand, as for every weapon.

### 1.3 Draw and load
| | Bow | Crossbow |
|---|---|---|
| Full draw / load | 20 ticks | 30 ticks (vanilla 25) |
| Quick Charge I / II / III | – | 27 / 25 / 22 ticks (vanilla 20 / 15 / 10) |
| Moving meanwhile | 60 % of walking speed (vanilla 20 %) | vanilla's 20 % |

- An arrow from a half-drawn bow deals the same share of its damage as vanilla's would (`getPowerForTime`).
- **Loaded crossbows:** after a bolt, a player's next bolt from any of these crossbows waits 15 ticks. Reloading takes longer than that, so only carrying several loaded ones is affected.

## 2. Damage

### 2.1 The numbers
Damage per full shot, from the set's sword damage D at the same stage: arrow 1.45 × D, rounded (a half up), bolt 2 × D.

| Set | Arrow, stages I–V | Bolt, stages I–V |
|---|---|---|
| Titan | 13, 15, 16, 17, 19 | 18, 20, 22, 24, 26 |
| Imperial | 15, 16, 17, 20, 23 | 20, 22, 24, 28, 32 |
| Stellar | 16, 17, 19, 22, 23 | 22, 24, 26, 30, 32 |
| Void | 17, 19, 20, 23, 25 | 24, 26, 28, 32, 34 |
| Ascendant | 20, 22, 23, 25, 26 | 28, 30, 32, 34, 36 |

**Why these:** a sword swings 1.6 times a second; a bow shoots about every 22 ticks and the crossbow every 33.
- Without armour that is 80 % (bow) and 76 % (crossbow) of the sword.
- Armour lets big hits through better, so against the eleven bosses the mean is 90 % and 93 % of a sword that never crits, and 75 % and 77 % of one that crits on 30 % of its hits. Real play lies between the two.
- A Titan I bow with Power V deals as much as a vanilla bow with Power V, before its element and the boss weaknesses. A Titan I crossbow with Quick Charge III deals more than vanilla's. So the step from vanilla is never a step back.

The bench (§7.2) measures it, and the factors are tuned there if a value leaves its band.

### 2.2 Enchantments
Vanilla multiplies an arrow's enchantment damage by its speed, which would make Celestial Bane V worth +37.5 a shot. Here:
- **Power** adds 1 damage per level to a full shot.
- **Any other damage enchantment** counts what it adds to a sword's hit, × 1.45 for an arrow and × 2 for a bolt. Celestial Bane V is +18 and +25 (a sword: +12.5).
- Celestial Bane and Power exclude each other, as Bane and Sharpness do.
- Stage Breaker and Resonance work as on the sword. Punch, Flame, Infinity, Multishot, Piercing, Unbreaking and Mending are vanilla's.

### 2.3 What else counts
- **By the arrow's own weapon:** boss weaknesses and resistances, the Ascendant's bonus against bosses, Celestial Oil, Stage Breaker.
- **Bonuses of the mod to attack damage and attack speed** (the Ascendant set's +6 damage and +25 % speed, a constellation's +5 %) count for ranged weapons too: flat damage × 1.45 or × 2, attack speed as draw and load speed. Without this an archer in Ascendant armour would fall to 40–49 % of the sword. Strength potions stay melee only, as in vanilla.
- **Players as targets:** a bolt deals 75 % to a player. With a full build it then hits about as hard as the best jump crit of the sword (ruling B.30's concern: no one-hit kills through good armour).
- **The boss's rules** apply unchanged: the 8 % cap, poise, the safety net, the one-shot cap.
- **A reflected arrow** (the bosses' projectile ward) comes back with vanilla damage, not with the weapon's.

### 2.4 The gear score
A bow or crossbow on the hotbar, or in the off hand, from which it shoots as well, counts with its sustained damage at stage I, like a melee weapon. An archer without a sword then meets bosses scaled to their gear, instead of as if unarmed. Whoever carries the sword too sees no change, as the sword is worth more.

## 3. Set abilities
Values are the sword's rows for the stage unless stated.

| Set | Ability on arrows and bolts |
|---|---|
| Titan | the element: Frost slows, Tide pushes back and deals +2 to wet targets, Storm arcs, Magma burns |
| Imperial | **Ender Arrow:** a full shot at a target you look at, up to 24 / 32 / 40 / 48 / 56 blocks away, blinks to it and hits at once. Cooldown as the Ender Strike: 8 / 7 / 6 / 5 / 4.25 s, on a timer of its own, so the weapon can go on shooting |
| Stellar | a full shot's hit calls a falling star (at night or in the Fallen Stars; at most every 3 s) |
| Void | armour pierce as the sword; heals half of what the sword heals, since an archer stands in safety |
| Ascendant | Frost, Magma, Ender Arrow, the falling star at any time, and Void |

- **Why no teleport of the shooter:** the sword's Ender Strike carries its user to the target, the last place an archer wants to be, and every trigger for it (sneaking, the right button) already has another use while shooting. The Ender Arrow lets the shot make the jump.
- The Ender Arrow needs a clear line of sight. It is a normal arrow when it arrives: a raised ward reflects it.

## 4. Perks
Two new perk kinds, bow and crossbow. The rules, costs and station are C's.

| Stage | Bow A | Bow B |
|---|---|---|
| II | **Taut String:** +5 % damage | **Light Step:** full walking speed while drawing |
| III | **Eagle Eye:** +1 % damage per block of distance, at most +15 % | **Swift Escape:** a hit gives +15 % speed for 2 s |
| IV | **Volley:** every 4th full shot sends two more arrows, 50 % damage each, to the left and right | **Gale Arrow:** arrows fly 50 % faster |
| V | **Comet Arrow:** every 5th full hit bursts, 60 % of the bow's damage to all other monsters within 3 blocks | **Skyhunter:** drawing in the air, you fall slowly for up to 2 s |

| Stage | Crossbow A | Crossbow B |
|---|---|---|
| II | **Heavy Bolt:** +5 % damage | **Quick Crank:** loads 5 % faster, at least one tick |
| III | **Armor Piercer:** ignores 10 % of armour (on a boss: +10 % damage, as the Cleaver) | **Nail Bolt:** pins a monster to the ground for 1 s, the same one at most every 5 s |
| IV | **Blast Bolt:** every hit bursts, 35 % of the crossbow's damage to all other monsters within 2.5 blocks | **Running Reload:** full walking speed while loading |
| V | **Siege Bolt:** +25 % damage when shot sneaking | **Cover:** −20 % damage taken while loading |

**Limits:**
- The +30 % cap against bosses and players covers all of them (`Build.bossFactor`).
- Nail Bolt never touches a boss, a realm seal or a player; the hit that nails a monster on the ground does not push it, neither with its knockback nor with a Tide splitter, nor does the falling star it calls; every other hit and star pushes as before, and one that flies is always pushed.
- Skyhunter does nothing while Grounded or where the sky is bound, as Air Step.
- Volley adds nothing on a single target: its two arrows meet it in the hurt cooldown of the shot's own.
- Bursts are side hits: no block damage, no bursts from bursts, never on the target itself.

**Armour perks with arrows:**
- Weak Spot, Focus, Battle Lust, Bloodrush and Titan Heart count for arrows.
- Headhunter does not: every full shot would be a "crit", so it would be a permanent bonus. An arrow is `charged`, never `crit`.
- Lifesteal stays melee only, as its text says.

## 5. Sockets
- All weapon powers act on arrows and bolts, with C's values, stacking and caps.
- **One main target a shot:** the first creature the shot's own arrow hits. Pierced creatures, Multishot's outer arrows and Volley's extra arrows deal damage but set off no on-hit power or perk, like a sweep's victims.
- **Ender Colossus:** a ranged weapon has no use for +0.5 reach. There its power is +10 % arrow speed per copy, with its own text.
- **Tide Titan** pushes away from the shooter. On another player the push comes in the arrow's own knockback, and Punch makes it smaller: both together throw no farther than the sword's Tide with Knockback, or than Punch alone.

## 6. Resonance
A monster killed by an arrow feeds the weapon that shot it: the matching one in the main hand, the off hand or the inventory, in this order. If it is gone, nothing is fed. Boss kills feed the held weapon, as today.

## 7. Technology, tests, build

### 7.1 Structure
- **`weapons/ranged/`** (new): `CelestialBowItem`, `CelestialCrossbowItem`, `RangedValues` (the numbers of §1.3 and §2), `Shot` (what an arrow remembers besides its weapon: full or not, main or extra, which hand, whether its main target was hit), `ShotDamage` (the total at the impact), `RangedAbilities` (§3).
- **The damage** is set at `ProjectileImpactEvent`, last and only if the impact is not cancelled: `base = (total − 0.5) / speed − what the enchantments add`, so vanilla's own formula returns the total. This runs before `CelestialBoss.hurt`, whose 8 % cap needs the real number.
- **One question, one answer:** `BossCounters.weapon(DamageSource)` returns the held weapon of a melee hit or the arrow's own weapon. The callers of `meleeWeapon` move to it.
- **The build** gets a ranged branch in `Build.hitOf`: worn armour plus the arrow's stack. It never reads the swing marks.
- **Perks** in `evolution/perk/BowPerks` and `CrossbowPerks`. New hooks only where needed (a shot being made).
- **The client:** the draw and load states of the models, field of view, the hidden other hand, the walking speed while drawing (`MovementInputUpdateEvent`). The load time has one source for item, first and third person: a small mixin at the return of `CrossbowItem.getChargeDuration`.

### 7.2 Bench
A ranged run beside the sword's on the bosses of three armour classes (a titan, the Ender Colossus, the Void Sovereign), at stages I and V, same armour, no crits, within 12 blocks:
- ranged time to kill at 75–105 % of the sword's speed on each row, and 80–95 % on average;
- in Ascendant armour no lower than 75 %.

### 7.3 Tests
- Every number of §1.3 and §2 by set and stage; the exact damage at 5, 20 and 50 blocks, and with Gale Arrow (no change).
- Power, Bane, their exclusion, Quick Charge, Punch, Flame, Infinity, Multishot, Piercing.
- Switching to a sword in flight; an off-hand shot; a reflected shot; an arrow after a save and reload.
- Every set ability, one test per perk (16), every weapon power on an arrow (11), the caps, one main target per shot.
- Crafting, infusing, evolving to V, upgrading with splitters coming back; resonance after a switch.
- The gear score with a bow alone, with a sword alone and with both.
- Loaded crossbows in a row; a rocket refused.
- All pinned counts and texts of C (`maps/kinds.md` §9).

### 7.4 Texts
- Names, perks and powers in English and German; tooltip with the shot's damage; Codex (weapons, perks, sockets, weaknesses); JEI.
- "Projectiles never count" goes away wherever it stands.
- The Codex says what stays vanilla: Endermen dodge arrows, a Wither at half health refuses them.

### 7.5 End of D1
A showcase and a gallery section, a review of the whole part, three full suite runs in a row, preview16, then the merge into `develop` and its push. Nothing goes to CurseForge before 2.0.0.

## 8. The look

### 8.1 The route
Vanilla JSON element models written by python for the hand, the ground, item frames and other players; a flat 32×32 icon, rendered from the same model, in the inventory (`neoforge:separate_transforms`).
- Other players see the draw state, and dropped items, frames, the glint and the element colours work without code of ours.
- The geometry files are valid on all 21 targets. A GeckoLib item would need a new renderer at 1.21.4 and 1.21.5, and it cannot see who holds it.
- What it gives up: a perfectly smooth string and moving parts. Animated glow textures replace some of that.

### 8.2 States
- Bow: idle and three pulls. The limbs bend, the string follows, the arrow lies on the shelf.
- Crossbow: idle, three pulls, loaded with a bolt.
- So 5 sets × 5 stages × (4 + 5) states = 225 models, 50 textures (128×128), 75 icons (a bow's; a crossbow's, empty and loaded) and the titan ones' gem layers.
- The titan crystals are grey and tinted by the element: no extra models.

### 8.3 The five styles
Each follows its armour, with the armour's material shaders.

| Set | Bow | Crossbow |
|---|---|---|
| Titan | carved stone limbs bound with iron, crystal growths in the element's colour along the back, the string a line of the element | a stone block of a stock with crystal horns as the prod |
| Imperial | white and gold recurve with plated limbs, an ender gem in the riser | a sentinel's precision weapon: plates, gears at the latch, gold rails |
| Stellar | a crescent of star metal, star points at the tips, a string of light | a comet: the prod is its tail, a star crystal at the front |
| Void | limbs of dark thorns around a violet rift, no visible string until it is drawn | a jaw of void bone that closes as it loads |
| Ascendant | gold and light, wing-shaped limbs, a halo ring around the riser | wings as the prod, a seal ring over the groove |

**Stages:** I is plain. II adds the gem and trims, III a second pair of ornaments and tip blades, IV a glowing string and edges, V floating parts and lit rims. The stage shows in ornament and light more than in size: a bow grows only from 22 to 30 pixels, or it would leave the screen when drawn.

### 8.4 Proof
- One bow and one crossbow go through the game first, in every view (both hands, first and third person, frame, ground, glint, night), before the other 48 textures are drawn.
- Every existing texture and model stays byte-identical.
- The coordinator looks at every set in the game before its commit.

## Out of scope for D1
- 3D models for the existing 15 weapons (D2), shield and relics (D3).
- New arrow types, quivers, firework rockets in these crossbows.
- Any change to a boss.
