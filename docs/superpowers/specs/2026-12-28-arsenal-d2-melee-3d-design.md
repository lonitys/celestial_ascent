# 3D models for swords, battleaxes and multitools (Celestial Ascent 2.0, sub-project D, part 2): design

Agreed with the user on 2026-12-27: D2 gives the 15 existing weapons 3D models in all five stages, and everything in D is decided by recommendation and built directly. So this spec has no open questions. It builds on D1's look (`2026-12-27-arsenal-d1-ranged-design.md` §8) and its toolkit, `tools/art/weapons3d`.

**D2 changes looks only.** No damage, speed, reach, ability, recipe, text or save format changes.

## 1. Decisions
1. **The same route as the bows:** element models written by python, a body and a glow file each, one 128 × 128 texture a stage, picked by `celestialascent:stage`, the glow through `celestialascent:weapon_glow` (up to Iris 1.8.8 and with Oculus one pass of it instead of two, as for the bows; under a pack at 35 %). One state a stage, so 5 sets × 3 kinds × 5 stages = 75 looks.
2. **New icons, drawn from the models, at 32 × 32.** Today's 16 × 16 sprites share one shape per kind and differ between sets in colour only; from I to IV they hardly change. Beside the new bows they would look like another mod's. The file names stay (`textures/item/weapons/<id>_<stage>.png`, `_gem_` for what the element tints), so Codex, JEI and advancements follow by themselves.
3. **Every set has its own shapes** (§2). The three weapons of a set belong to its armour and its bow; two sets can be told apart by their black silhouettes.
4. **They stay what they are at a glance:** a sword is a sword at 16 px on the hotbar, a battleaxe has a heavy head on a long haft, a multitool shows pick, axe and spade at one head.
5. **Colour:** Titan's crystals on the sword and the battleaxe are tinted with the element, in the armour's crystal colours like the bow's. The Titan multitool has no element: its crystals are clear, pale ice, untinted.
6. **Where these words and an existing set disagree, the set wins** (D1's ruling R25): Imperial is purpur and gold, Stellar night blue with pale gold, Void near black with violet bone and magenta light, Ascendant pearl and gold with the four elements' gems.

## 2. The shapes

| Set | Sword | Battleaxe | Multitool |
|---|---|---|---|
| Titan | a broad blade of stone and steel, its edge a row of crystal; the guard two stone blocks bound in iron | a boulder of a head split by a crystal wedge, iron bands round the haft | a stone hammer on one side, a crystal pick on the other, a steel spade edge on top |
| Imperial | a straight court blade in three storeys, purpur plates in gold rims, the fuller a rod of end light, a flat purpur inlay in its point, an ender eye in the guard | a double axe with a clear waist, its two blades like a crown, gold rims with a ground edge, an ender eye in its middle; from IV on a second pair of spurs | a sentinel's machine tool: a gear at the head carries pick, blade and spade |
| Stellar | a slim blade, slightly curved, tapering to its point, with stars let into it, the guard a crescent | a crescent moon as its blade, a star on its back | a comet: its star lies in the bend of a crescent moon, the axe; its tail is the pick, a half moon the spade |
| Void | two slim, jagged halves with a clear bend and a violet rift between them, a guard of thorns with the eye | the jaw's bone as its blade, teeth along the edge | hooks and fangs of bone, a rift in the head |
| Ascendant | a blade of light in a golden frame, the guard two wings, a halo round its root | two wings as its blades, the seal ring in the middle | one wing as the pick, longer by a feather from IV on, a prism as the hammer, gold spade with its edge floating close before it at V |

**Stages,** as D1: I is plain but already the set's own shape. II adds the gem and the first light, III a second pair of ornaments, IV glowing edges and lit rims, V parts that float free. III to IV and IV to V are at least as clear as at the bows. A weapon grows little in length (about a quarter from I to V), more in ornament and light.

## 3. In the hand
- **First person:** at rest the crosshair is free. In a swing vanilla's own weapons pass before it for a moment; ours hide it for at most about 5 points of the swing longer than their vanilla counterpart (netherite sword, axe, pickaxe). At rest no weapon comes nearer to it than vanilla's netherite sword, axe or pickaxe does, and none covers more than about a fifth more of the picture.
- **Third person:** the hand is at the grip. No tip goes into the ground when standing; at V loose parts may touch it.
- **Both hands, ground, item frame, armour stand, head slot:** as for the bows. In a frame the whole weapon is inside, loose parts at V may stick out.
- The hand dips for another look only (`CelestialWeapon.dips`), as D1's bows do. Wear, resonance, oil, perks and sockets do not make it dip.
- The bow in the off hand, or a shield, still fits beside the weapon in third person.

## 4. Budget
The bows' (R19): 125 elements / 650 quads a stage from I to IV, 140 / 720 at V. A sword should stay well below. The 75 models and textures add at most 2 MB to the jar.

The body alone is a whole weapon at every stage: a target that loses the glow file loses only the glow.

## 5. Code
- `ItemModelGen.weapons()` gives the melee kinds the same `look`, with the idle state only. A weapon that is not whole stops `runData`. (While the sets were being drawn, a weapon without any 3D file kept its flat sprite. That path went with Task 4.)
- `WeaponsClient.colors`: crystal tint for every weapon with a 3D look.
- `gen_weapons.py` stops writing the sprites of every weapon that has a model; in the end it keeps the oil and the Steadfast icon only.
- `WeaponLookTests` covers all 25 weapons: views, sizes, own texture, no empty glow, every stage's shape differs from the one before, the icon follows the stage, the render type's name.
- Nothing else in Java.

## 6. Proof
- **Gate A,** without the game: the Titan trio at stage III, in hand at rest and in the middle of a swing, third person, icons at 1x, 2x and 4x, silhouettes beside vanilla's and beside the bow's. **Gate B,** in the client: I to V, both hands, a swing in five frames, frame, ground, glint, night, beside the stage V armour, and one run with a shader pack. The other sets then follow in two lanes with one gate each.
- Every other texture and model stays byte-identical.
- The coordinator looks at every set in the game before its commit.

## 7. Tasks
| Task | Contents |
|---|---|
| 1 | the toolkit's melee side, the generator, tests, the Titan trio; gates A and B |
| 2 | Imperial and Stellar trios |
| 3 | Void and Ascendant trios |
| 4 | merge with D1's end, showcase and gallery section, docs (spec, LANE-GUIDE, port notes), review of the whole, three suites, preview17 |

## Out of scope
- Shield and relics (D3), new weapon kinds, animated textures, changed swing animations.
- The bosses' and guards' own weapons.
