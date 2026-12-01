## Celestial Ascent 2.0.0 (in progress)

- Boss ruins became ruin complexes (Ruins 2.0). The Ruined Capital is a whole city quarter now, with the throne hall as the Ender Colossus's arena and a vault beneath the treasury; a master Titansmith sells a map to the nearest capital
- New: the Abyss Citadel, a fortress in a hall carved into the Abyss's rock, its throne floor made for the Void Sovereign (the Abyssal Beacon still works anywhere below height 40)
- Existing worlds: boss ruins generated before this update stay as they were. With retrogen on (the default), the Abyss Citadel is carved into Abyss land that was generated before, and may cut through caves you have explored there (never through your builds); set retrogen off in the config to keep that land as it is

## Celestial Ascent 1.1.0

Weapons, tools and boss counters.

- 15 new weapons and tools: a sword, a battleaxe and a multitool for each of the five tiers (Titan, Imperial, Stellar, Void, Ascendant), forged at the same stations as the armor from netherite upward
- The battleaxe is a real axe (disables shields, strips logs); the multitool is a pickaxe, an axe and a shovel in one
- Weapons evolve through three stages like armor: more damage, a stronger ability and a new look at each stage
- Abilities: Titan elements (Frost slows, Tide knocks back, Storm arcs lightning, Magma burns), Imperial Ender Strike, Stellar falling stars on critical hits at night, Void armor pierce and lifesteal, Ascendant all at once
- Multitools: 3x3 mining (Imperial+), ore sense (Stellar+), drops straight into the inventory (Void+)
- Boss weaknesses and resistances: each boss takes 1.5x damage from the right weapon and half from the wrong element; Ascendant weapons do 1.25x against every boss
- Four treasure enchantments from boss loot and the Relic Dealer: Celestial Bane, Stage Breaker, Starward and Resonance
- Celestial Oil: coats a weapon for 5 minutes, 1.25x damage against bosses
- Potion of Steadfastness: 40% less damage from boss ultimates
- New codex chapter "Weapons & Tools", a "Weak to" line for every boss, JEI info pages for weapons, weaknesses, the oil and the potion
- Config: combat.weaknessMultiplier, combat.resistanceMultiplier, combat.oilSeconds
- Fixed (ProjectE): crafted items were worth more EMC than their ingredients, so crafting and selling them made EMC. Now only boss drops, world blocks and coins have fixed values; everything crafted, brewed or made at a station is worth what goes into it
- Fixed: the Sky Altar's "Needs the open night sky" line covered the screen title; it now sits below the output slot
- Development: GameTests no longer disturb each other (boss tests remove their boss and mock player and the Storm Titan's thunderstorm; the titan kill test runs alone)

## Celestial Ascent 1.0.1

- Fixed: the Ascendant armor's wings were invisible from the front; the Stellar star crown and star wings and the Void crystal shards could only be seen from one side

## Celestial Ascent 1.0.0

First release for Minecraft 1.21.1 (NeoForge 21.1.219+, requires GeckoLib 4.9.3+).

- Ten bosses on an endgame ladder past the Ender Dragon: four Elemental Titans, the Ender Colossus, three Celestials and the Void Sovereign
- Every boss evolves through three stages with new model parts, new attacks and an ultimate
- Five armor sets (Titan, Imperial, Stellar, Void, Ascendant) that evolve through three stages each
- Two new dimensions: the Fallen Stars and the Abyss
- Economy: coins, banks, player shops, quest boards, growing villages and three villager professions
- Walled trade cities in five biome styles with the Star Spire, a bank, a market hall, a forge, an inn and outskirts; the Celestial Crystal decoration block
- The Celestial Codex, an in-game guide that shows your next step
- Constellations with permanent bonuses
- Structures are also built into land explored before the mod was installed, never over player builds
- English and German translations
- Optional JEI support: station recipes, armor evolution, boss summons and drops, villager trades, info pages
- Optional ProjectE support
