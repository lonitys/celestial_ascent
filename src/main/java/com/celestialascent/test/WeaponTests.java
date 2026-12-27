package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.ArmorStages;
import com.celestialascent.armor.SetId;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.empire.Empire;
import com.celestialascent.stars.Stars;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.Titans;
import com.celestialascent.weapons.BossCounters;
import com.celestialascent.weapons.CelestialWeapon;
import com.celestialascent.weapons.Consumables;
import com.celestialascent.weapons.Enchants;
import com.celestialascent.weapons.WeaponAbilities;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.WeaponTier;
import com.celestialascent.weapons.Weapons;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** Weapons, tools and boss counters: stats, multipliers, enchantments, consumables and abilities. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class WeaponTests {
    private WeaponTests() {}

    private static ItemStack weapon(SetId set, WeaponKind kind) {
        return new ItemStack(Weapons.get(set, kind).get());
    }

    private static ItemStack titan(WeaponKind kind, Element e) {
        ItemStack s = weapon(SetId.TITAN, kind);
        s.set(Titans.ELEMENT.get(), e);
        return s;
    }

    private static ItemStack enchanted(ItemStack s, ResourceKey<Enchantment> key, int level, GameTestHelper h) {
        s.enchant(Enchants.holder(h.getLevel(), key).orElseThrow(), level);
        return s;
    }

    /** Total attack damage as the tooltip shows it: the player's base 1 plus the main-hand modifiers. */
    private static double damage(ItemStack s) {
        double[] sum = {1};
        s.getAttributeModifiers().forEach(EquipmentSlot.MAINHAND, (attr, mod) -> {
            if (attr.is(Attributes.ATTACK_DAMAGE)) sum[0] += mod.amount();
        });
        return sum[0];
    }

    private static double speed(ItemStack s) {
        double[] sum = {4};
        s.getAttributeModifiers().forEach(EquipmentSlot.MAINHAND, (attr, mod) -> {
            if (attr.is(Attributes.ATTACK_SPEED)) sum[0] += mod.amount();
        });
        return sum[0];
    }

    private static void near(GameTestHelper h, double expected, double actual, String what) {
        if (Math.abs(expected - actual) > 0.01) h.fail(what + ": expected " + expected + " but was " + actual);
    }

    /** A frost titan without natural armor, so health loss equals the damage after the boss's own rules. */
    private static CelestialBoss bareTitan(GameTestHelper h, BlockPos at) {
        CelestialBoss boss = h.spawnWithNoFreeWill(Titans.FROST_TITAN.get(), at);
        boss.getAttribute(Attributes.ARMOR).setBaseValue(0);
        boss.getAttribute(Attributes.ARMOR_TOUGHNESS).setBaseValue(0);
        return boss;
    }

    /** Hits a boss once with the player's main hand and returns the health it lost. */
    private static float hit(CelestialBoss boss, ServerPlayer p, ItemStack weapon, float amount) {
        p.setItemInHand(InteractionHand.MAIN_HAND, weapon);
        boss.setHealth(boss.getMaxHealth());
        boss.invulnerableTime = 0;
        float before = boss.getHealth();
        boss.hurt(p.damageSources().playerAttack(p), amount);
        return before - boss.getHealth();
    }

    // ------------------------------------------------------------------ stats

    @GameTest(template = CoreTests.FLOOR)
    public static void tierStatsAndMining(GameTestHelper h) {
        int[] sword = {9, 10, 11, 12, 14}, durability = {2600, 3000, 3600, 4400, 0}, enchant = {18, 20, 25, 25, 30};
        float[] mining = {10, 11, 12, 13, 15};
        for (SetId set : SetId.values()) {
            int i = set.ordinal();
            CoreTests.eq(h, sword[i], (int) damage(weapon(set, WeaponKind.SWORD)), set + " sword damage");
            CoreTests.eq(h, sword[i] + 2, (int) damage(weapon(set, WeaponKind.BATTLEAXE)), set + " battleaxe damage");
            CoreTests.eq(h, sword[i] - 2, (int) damage(weapon(set, WeaponKind.MULTITOOL)), set + " multitool damage");
            near(h, 1.6, speed(weapon(set, WeaponKind.SWORD)), set + " sword speed");
            near(h, 1.0, speed(weapon(set, WeaponKind.BATTLEAXE)), set + " battleaxe speed");
            near(h, 1.2, speed(weapon(set, WeaponKind.MULTITOOL)), set + " multitool speed");
            ItemStack multi = weapon(set, WeaponKind.MULTITOOL);
            CoreTests.eq(h, durability[i] == 0, multi.has(DataComponents.UNBREAKABLE), set + " unbreakable");
            if (durability[i] > 0) CoreTests.eq(h, durability[i], multi.getMaxDamage(), set + " durability");
            CoreTests.eq(h, enchant[i], multi.getItem().getEnchantmentValue(), set + " enchantability");
            CoreTests.eq(h, true, multi.has(DataComponents.FIRE_RESISTANT), set + " fire resistant");
            for (var block : List.of(Blocks.OBSIDIAN, Blocks.ANCIENT_DEBRIS, Blocks.DEEPSLATE_DIAMOND_ORE, Blocks.OAK_LOG, Blocks.DIRT)) {
                h.assertTrue(multi.isCorrectToolForDrops(block.defaultBlockState()), set + " multitool harvests " + block);
                near(h, mining[i], multi.getDestroySpeed(block.defaultBlockState()), set + " multitool speed on " + block);
            }
            h.assertTrue(weapon(set, WeaponKind.BATTLEAXE).isCorrectToolForDrops(Blocks.OAK_LOG.defaultBlockState()), set + " battleaxe chops logs");
            for (Item item : List.of(weapon(set, WeaponKind.SWORD).getItem(), weapon(set, WeaponKind.BATTLEAXE).getItem(), multi.getItem())) {
                h.assertTrue(new ItemStack(item).is(Weapons.WEAPONS), item + " in celestialascent:weapons");
            }
            h.assertTrue(weapon(set, WeaponKind.SWORD).is(net.minecraft.tags.ItemTags.SWORDS), set + " sword in #swords");
            h.assertTrue(multi.is(net.minecraft.tags.ItemTags.PICKAXES) && multi.is(net.minecraft.tags.ItemTags.AXES)
                    && multi.is(net.minecraft.tags.ItemTags.SHOVELS), set + " multitool in all three tool tags");
        }
        // Evolution: stage III adds 2 damage, or 2 mining speed on the multitool.
        ItemStack three = weapon(SetId.VOID, WeaponKind.SWORD);
        three.set(ArmorStages.STAGE.get(), 3);
        CoreTests.eq(h, 14, (int) damage(three), "void sword stage III");
        ItemStack multi3 = weapon(SetId.VOID, WeaponKind.MULTITOOL);
        multi3.set(ArmorStages.STAGE.get(), 3);
        near(h, 15, multi3.getDestroySpeed(Blocks.STONE.defaultBlockState()), "void multitool stage III mining speed");
        CoreTests.eq(h, 10, (int) damage(multi3), "the multitool's stages add mining speed, not damage");
        h.succeed();
    }

    // ------------------------------------------------------------------ boss counters

    @GameTest(template = CoreTests.FLOOR)
    public static void weaknessResistanceAndCap(GameTestHelper h) {
        CoreTests.clearWeather(h.getLevel()); // a leftover thunderstorm would add Tide's wet bonus to the "neutral" hit
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        CelestialBoss boss = bareTitan(h, new BlockPos(8, 1, 8));
        near(h, 10, hit(boss, p, new ItemStack(Items.NETHERITE_SWORD), 10), "plain weapon");
        near(h, 15, hit(boss, p, titan(WeaponKind.SWORD, Element.MAGMA), 10), "magma is the frost titan's weakness (x1.5)");
        near(h, 5, hit(boss, p, titan(WeaponKind.BATTLEAXE, Element.FROST), 10), "it resists frost (x0.5)");
        near(h, 10, hit(boss, p, titan(WeaponKind.SWORD, Element.TIDE), 10), "tide is neutral");
        near(h, 12.5, hit(boss, p, weapon(SetId.ASCENDANT, WeaponKind.SWORD), 10), "Ascendant x1.25");
        float cap = boss.getMaxHealth() * 0.08f;
        near(h, cap, hit(boss, p, titan(WeaponKind.SWORD, Element.MAGMA), 30), "the 8% cap still holds after the multiplier");
        // Projectiles and off-hand weapons do not count.
        p.setItemInHand(InteractionHand.MAIN_HAND, titan(WeaponKind.SWORD, Element.MAGMA));
        var arrow = EntityType.ARROW.create(h.getLevel());
        CoreTests.eq(h, 1f, BossCounters.bossHit(boss, p.damageSources().arrow(arrow, p)), "arrows get no bonus");
        // The rest of the table.
        ItemStack storm = titan(WeaponKind.SWORD, Element.STORM);
        near(h, 1.5, BossCounters.multiplier("sentinel_construct", storm), "sentinel weak to storm");
        near(h, 1.5, BossCounters.multiplier("ender_colossus", storm), "colossus weak to storm");
        near(h, 1.5, BossCounters.multiplier("tide_titan", storm), "tide titan weak to storm");
        near(h, 0.5, BossCounters.multiplier("storm_titan", storm), "storm titan resists storm");
        near(h, 1.5, BossCounters.multiplier("magma_titan", titan(WeaponKind.SWORD, Element.FROST)), "magma titan weak to frost");
        near(h, 1.5, BossCounters.multiplier("storm_titan", titan(WeaponKind.SWORD, Element.TIDE)), "storm titan weak to tide");
        for (String celestial : List.of("astral_seraph", "nebula_leviathan", "sun_herald")) {
            near(h, 1.5, BossCounters.multiplier(celestial, weapon(SetId.IMPERIAL, WeaponKind.BATTLEAXE)), celestial + " weak to imperial");
            near(h, 1.0, BossCounters.multiplier(celestial, weapon(SetId.STELLAR, WeaponKind.SWORD)), celestial + " not weak to stellar");
        }
        near(h, 1.5, BossCounters.multiplier("void_sovereign", weapon(SetId.STELLAR, WeaponKind.SWORD)), "sovereign weak to stellar");
        near(h, 1.25, BossCounters.multiplier("frost_titan", weapon(SetId.ASCENDANT, WeaponKind.MULTITOOL)), "nothing resists ascendant");
        h.assertTrue(BossCounters.strongAgainst(storm).containsAll(List.of("tide_titan", "sentinel_construct", "ender_colossus")), "tooltip list");
        CoreTests.removePlayers(h, p);
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR)
    public static void celestialBaneHitsBosses(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        CelestialBoss boss = bareTitan(h, new BlockPos(8, 1, 8));
        Zombie zombie = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(3, 1, 3));
        ItemStack sword = enchanted(new ItemStack(Items.NETHERITE_SWORD), Enchants.CELESTIAL_BANE, 5, h);
        var src = p.damageSources().playerAttack(p);
        near(h, 22.5, EnchantmentHelper.modifyDamage(h.getLevel(), sword, boss, src, 10), "Bane V: +12.5 against a boss");
        near(h, 10, EnchantmentHelper.modifyDamage(h.getLevel(), sword, zombie, src, 10), "nothing against a zombie");
        ItemStack one = enchanted(weapon(SetId.TITAN, WeaponKind.MULTITOOL), Enchants.CELESTIAL_BANE, 1, h);
        near(h, 12.5, EnchantmentHelper.modifyDamage(h.getLevel(), one, boss, src, 10), "Bane I on a multitool");
        var dragon = EntityType.ENDER_DRAGON.create(h.getLevel());
        h.assertTrue(dragon != null && dragon.getType().is(Weapons.BOSSES) && EntityType.WITHER.is(Weapons.BOSSES), "dragon and wither are bosses");
        CoreTests.removePlayers(h, p);
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 360)
    public static void stageBreakerWindow(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        // With AI: the stage change happens in the boss's own tick.
        CelestialBoss boss = h.spawn(Titans.FROST_TITAN.get(), new BlockPos(8, 1, 8));
        BossClock clock = BossClock.of(h, boss);
        boss.skipIntro();
        boss.getAttribute(Attributes.ARMOR).setBaseValue(0);
        boss.getAttribute(Attributes.ARMOR_TOUGHNESS).setBaseValue(0);
        ItemStack one = enchanted(new ItemStack(Items.NETHERITE_SWORD), Enchants.STAGE_BREAKER, 1, h);
        ItemStack three = enchanted(new ItemStack(Items.NETHERITE_SWORD), Enchants.STAGE_BREAKER, 3, h);
        CoreTests.eq(h, 1f, Enchants.stageBreaker(boss, three), "no stage change yet");
        clock.at(1, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        // The window opens when the stage change's 70-tick transition scene ends (tick 72).
        clock.at(5, () -> CoreTests.eq(h, 1, boss.phase(), "the boss changed stage"));
        clock.at(75, () -> {
            near(h, 1.5, Enchants.stageBreaker(boss, three), "Stage Breaker III right after the change");
            near(h, 1.2, Enchants.stageBreaker(boss, one), "Stage Breaker I right after the change");
        });
        clock.at(210, () -> {
            CoreTests.eq(h, 1f, Enchants.stageBreaker(boss, one), "level I window (6 s) is over");
            near(h, 1.5, Enchants.stageBreaker(boss, three), "level III window (10 s) still open");
            p.setItemInHand(InteractionHand.MAIN_HAND, three);
            near(h, 1.5, BossCounters.bossHit(boss, p.damageSources().playerAttack(p)), "the bonus scales the hit (before the cap)");
            CoreTests.cleanUp(h, boss, p);
            h.succeed();
        });
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120)
    public static void starwardReducesBossDamage(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        h.getLevel().getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
        CelestialBoss boss = h.spawnWithNoFreeWill(Titans.FROST_TITAN.get(), new BlockPos(8, 1, 8));
        // New players cannot be hurt for their first 60 ticks.
        h.runAfterDelay(SPAWN_SAFE, () -> starward(h, p, boss));
    }

    /** Ticks until a new (mock) player can take damage. */
    private static final int SPAWN_SAFE = 62;

    private static void starward(GameTestHelper h, ServerPlayer p, CelestialBoss boss) {
        // Sticks carry the enchantment without adding armor, so the reduction can be measured exactly.
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        float base = bossHit(boss, p);
        h.assertTrue(base > 1, "the boss's hit lands (" + base + ")");
        p.setItemSlot(EquipmentSlot.HEAD, enchanted(new ItemStack(Items.STICK), Enchants.STARWARD, 2, h));
        near(h, 0.12, Enchants.starwardReduction(p), "Starward II on one piece");
        near(h, base * 0.88, bossHit(boss, p), "12% less damage");
        for (EquipmentSlot slot : slots) p.setItemSlot(slot, enchanted(new ItemStack(Items.STICK), Enchants.STARWARD, 4, h));
        near(h, 0.40, Enchants.starwardReduction(p), "four pieces of Starward IV are capped at 40%");
        near(h, base * 0.60, bossHit(boss, p), "40% less damage");
        Zombie zombie = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(3, 1, 3));
        p.setHealth(20);
        p.invulnerableTime = 0;
        p.hurt(p.damageSources().mobAttack(zombie), 4);
        near(h, 16, p.getHealth(), "no reduction against other mobs");
        CoreTests.cleanUp(h, boss, p);
        h.succeed();
    }

    private static float bossHit(CelestialBoss boss, ServerPlayer p) {
        p.setHealth(20);
        p.invulnerableTime = 0;
        boss.hitTarget(p, 5);
        return 20 - p.getHealth();
    }

    @GameTest(template = CoreTests.FLOOR)
    public static void resonanceEnchantment(GameTestHelper h) {
        ItemStack plain = weapon(SetId.STELLAR, WeaponKind.SWORD);
        ItemStack three = enchanted(weapon(SetId.STELLAR, WeaponKind.SWORD), Enchants.RESONANCE, 3, h);
        ArmorStages.resonate(plain, 100, h.getLevel());
        ArmorStages.resonate(three, 100, h.getLevel());
        CoreTests.eq(h, 100, ArmorStages.resonance(plain), "no enchantment");
        CoreTests.eq(h, 175, ArmorStages.resonance(three), "Resonance III: +75%");
        ItemStack helm = enchanted(new ItemStack(Empire.HELMET.get()), Enchants.RESONANCE, 1, h);
        ArmorStages.resonate(helm, 100, h.getLevel());
        CoreTests.eq(h, 125, ArmorStages.resonance(helm), "Resonance I on armor");
        h.succeed();
    }

    // ------------------------------------------------------------------ evolution and forging

    @GameTest(template = CoreTests.FLOOR)
    public static void weaponResonanceAndEvolution(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        p.setItemInHand(InteractionHand.MAIN_HAND, weapon(SetId.IMPERIAL, WeaponKind.SWORD));
        Zombie zombie = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(4, 1, 4));
        zombie.hurt(p.damageSources().playerAttack(p), 1000);
        CoreTests.eq(h, 7, ArmorStages.resonance(p.getMainHandItem()), "the weapon that landed the kill resonates");
        ItemStack sword = p.getMainHandItem();
        List<ItemStack> mats = List.of(new ItemStack(Empire.IMPERIAL_PLATING.get(), 3), new ItemStack(Empire.ENDER_GEAR.get(), 2));
        h.assertTrue(Empire.FORGE.find(sword, mats) == null, "no evolution before resonance is full");
        ArmorStages.resonate(sword, 10_000, h.getLevel());
        CoreTests.eq(h, 600, ArmorStages.resonance(sword), "stops at 600");
        var r = Empire.FORGE.find(sword, mats);
        h.assertTrue(r != null, "evolves at the Imperial Forge with the armor's materials");
        ItemStack two = r.result().apply(sword.copy());
        CoreTests.eq(h, 2, ArmorStages.stage(two), "stage II");
        CoreTests.eq(h, 11, (int) damage(two), "+1 damage");
        // A multitool also resonates from ores.
        ItemStack tool = weapon(SetId.STELLAR, WeaponKind.MULTITOOL);
        p.setItemInHand(InteractionHand.MAIN_HAND, tool);
        BlockPos ore = h.absolutePos(new BlockPos(6, 1, 6));
        h.getLevel().setBlockAndUpdate(ore, Blocks.DIAMOND_ORE.defaultBlockState());
        p.gameMode.destroyBlock(ore);
        CoreTests.eq(h, ArmorStages.ORE_RESONANCE, ArmorStages.resonance(p.getMainHandItem()), "2 resonance per ore");
        // Upgrading into the next tier starts the evolution over and keeps enchantments.
        ItemStack enchantedTwo = enchanted(two.copy(), Enchants.CELESTIAL_BANE, 2, h);
        ItemStack stellar = Stars.SKY_ALTAR_TYPE.find(enchantedTwo, List.of(new ItemStack(Stars.STAR_CORE.get()), new ItemStack(Stars.STARDUST.get(), 16)))
                .result().apply(enchantedTwo.copy());
        h.assertTrue(stellar.is(Weapons.get(SetId.STELLAR, WeaponKind.SWORD).get()), "upgraded to stellar");
        CoreTests.eq(h, 1, ArmorStages.stage(stellar), "a new tier starts at stage I");
        CoreTests.eq(h, 2, Enchants.level(stellar, Enchants.CELESTIAL_BANE, h.getLevel()), "enchantments carry over");
        CoreTests.removePlayers(h, p);
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR)
    public static void titanWeaponInfusion(GameTestHelper h) {
        List<ItemStack> frost = List.of(new ItemStack(Titans.CORES.get(Element.FROST).get()), new ItemStack(Titans.TITAN_SHARD.get(), 4));
        ItemStack netherite = new ItemStack(Items.NETHERITE_SWORD);
        netherite.set(DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Biter"));
        ItemStack sword = Titans.FORGE.find(netherite, frost).result().apply(netherite.copy());
        h.assertTrue(sword.is(Weapons.get(SetId.TITAN, WeaponKind.SWORD).get()), "netherite sword becomes a titan sword");
        CoreTests.eq(h, Element.FROST, CelestialWeapon.element(sword), "infused with frost");
        CoreTests.eq(h, "Biter", sword.getHoverName().getString(), "the name carries over");
        List<ItemStack> tide = List.of(new ItemStack(Titans.CORES.get(Element.TIDE).get()), new ItemStack(Titans.TITAN_SHARD.get(), 2));
        ItemStack reinfused = Titans.FORGE.find(sword, tide).result().apply(sword.copy());
        CoreTests.eq(h, Element.TIDE, CelestialWeapon.element(reinfused), "re-infused with tide");
        ItemStack axe = Titans.FORGE.find(new ItemStack(Items.NETHERITE_AXE), frost).result().apply(new ItemStack(Items.NETHERITE_AXE));
        CoreTests.eq(h, Element.FROST, CelestialWeapon.element(axe), "battleaxes are infused too");
        ItemStack pick = new ItemStack(Items.NETHERITE_PICKAXE);
        List<ItemStack> storm = List.of(new ItemStack(Titans.CORES.get(Element.STORM).get()), new ItemStack(Titans.TITAN_SHARD.get(), 4));
        ItemStack multi = Titans.FORGE.find(pick, storm).result().apply(pick.copy());
        h.assertTrue(multi.is(Weapons.get(SetId.TITAN, WeaponKind.MULTITOOL).get()), "netherite pickaxe becomes a titan multitool");
        h.assertTrue(CelestialWeapon.element(multi) == null && !multi.has(Titans.ELEMENT.get()), "the multitool has no element");
        // Evolving a titan weapon needs cores of its own element.
        ItemStack ready = titan(WeaponKind.SWORD, Element.MAGMA);
        ready.set(ArmorStages.RESONANCE.get(), 600);
        var own = Titans.FORGE.find(ready, List.of(new ItemStack(Titans.CORES.get(Element.MAGMA).get()), new ItemStack(Titans.TITAN_SHARD.get(), 3)));
        h.assertTrue(own != null && ArmorStages.stage(own.result().apply(ready.copy())) == 2, "magma core evolves a magma sword");
        CoreTests.eq(h, Element.MAGMA, CelestialWeapon.element(own.result().apply(ready.copy())), "keeps its element");
        // Imperial upgrade drops the element (only titan weapons carry one).
        ItemStack imperial = Empire.FORGE.find(sword, List.of(new ItemStack(Empire.IMPERIAL_PLATING.get(), 4), new ItemStack(Empire.ENDER_GEAR.get(), 2)))
                .result().apply(sword.copy());
        h.assertTrue(imperial.is(Weapons.get(SetId.IMPERIAL, WeaponKind.SWORD).get()) && !imperial.has(Titans.ELEMENT.get()), "imperial sword, no element");
        h.succeed();
    }

    // ------------------------------------------------------------------ consumables

    @GameTest(template = CoreTests.FLOOR)
    public static void oilAppliesAndExpires(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.NETHERITE_SWORD));
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Consumables.CELESTIAL_OIL.get(), 2));
        var result = p.getOffhandItem().use(h.getLevel(), p, InteractionHand.OFF_HAND);
        h.assertTrue(result.getResult().consumesAction(), "oil applied");
        ItemStack sword = p.getMainHandItem();
        long now = h.getLevel().getGameTime();
        h.assertTrue(Consumables.oiled(sword, now), "the sword is oiled");
        CoreTests.eq(h, now + 300 * 20, sword.get(Consumables.OIL.get()), "for 5 minutes");
        CoreTests.eq(h, true, sword.get(DataComponents.ENCHANTMENT_GLINT_OVERRIDE), "it glints");
        CoreTests.eq(h, 1, p.getOffhandItem().getCount(), "one oil used");
        CelestialBoss boss = bareTitan(h, new BlockPos(8, 1, 8));
        near(h, 12.5, hit(boss, p, sword, 10), "x1.25 against a boss");
        h.assertTrue(!Consumables.oiled(sword, now + 300 * 20), "gone after 5 minutes");
        h.assertTrue(Consumables.expire(sword, now + 300 * 20), "expiry removes it");
        h.assertTrue(!sword.has(Consumables.OIL.get()) && !sword.has(DataComponents.ENCHANTMENT_GLINT_OVERRIDE), "no oil, no glint");
        near(h, 10, hit(boss, p, sword, 10), "no bonus without oil");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIRT));
        h.assertTrue(!p.getOffhandItem().use(h.getLevel(), p, InteractionHand.OFF_HAND).getResult().consumesAction(), "dirt cannot be oiled");
        CoreTests.removePlayers(h, p);
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120)
    public static void steadfastOnlyAgainstUltimates(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        p.moveTo(h.absoluteVec(new Vec3(3, 1, 3)));
        h.getLevel().getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
        CelestialBoss boss = h.spawnWithNoFreeWill(Titans.FROST_TITAN.get(), new BlockPos(8, 1, 8));
        boss.skipIntro(); // the ultimate is forced at tick 62
        h.runAfterDelay(SPAWN_SAFE, () -> steadfast(h, p, boss));
    }

    private static void steadfast(GameTestHelper h, ServerPlayer p, CelestialBoss boss) {
        float normal = bossHit(boss, p);
        h.assertTrue(normal > 1, "the boss's hit lands (" + normal + ")");
        p.addEffect(new MobEffectInstance(Consumables.STEADFAST, 600));
        near(h, normal, bossHit(boss, p), "steadfast does nothing against a normal attack");
        boss.forceAttack("absolute_zero", p);
        h.assertTrue(boss.dealingUltimate(), "the ultimate is running");
        near(h, normal * 0.6, bossHit(boss, p), "40% less from the ultimate");
        p.removeEffect(Consumables.STEADFAST);
        near(h, normal, bossHit(boss, p), "full damage from the ultimate without the potion");
        CoreTests.cleanUp(h, boss, p); // the forced ultimate would keep running
        h.succeed();
    }

    // ------------------------------------------------------------------ abilities

    @GameTest(template = CoreTests.FLOOR)
    public static void multitoolAreaAndDirectDrops(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        p.getInventory().clearContent();
        for (int x = 1; x <= 3; x++) for (int y = 1; y <= 3; y++) h.setBlock(new BlockPos(x, y, 6), Blocks.STONE);
        h.setBlock(new BlockPos(4, 2, 6), Blocks.STONE); // outside the 3x3
        Vec3 eye = h.absoluteVec(new Vec3(2.5, 1, 3.5));
        p.moveTo(eye.x, eye.y, eye.z, 0, 3);
        ItemStack tool = weapon(SetId.VOID, WeaponKind.MULTITOOL);
        p.setItemInHand(InteractionHand.MAIN_HAND, tool);
        // Sneak + right-click in the air switches 3x3 on.
        p.setShiftKeyDown(true);
        p.getMainHandItem().use(h.getLevel(), p, InteractionHand.MAIN_HAND);
        p.setShiftKeyDown(false);
        CoreTests.eq(h, true, p.getMainHandItem().get(Weapons.AREA_MINING.get()), "3x3 mining on");
        p.gameMode.destroyBlock(h.absolutePos(new BlockPos(2, 2, 6)));
        for (int x = 1; x <= 3; x++) for (int y = 1; y <= 3; y++) h.assertBlockPresent(Blocks.AIR, new BlockPos(x, y, 6));
        h.assertBlockPresent(Blocks.STONE, new BlockPos(4, 2, 6));
        CoreTests.eq(h, 9, p.getInventory().countItem(Items.COBBLESTONE), "all nine drops went into the inventory");
        AABB area = new AABB(h.absolutePos(new BlockPos(0, 0, 4))).inflate(5);
        CoreTests.eq(h, 0, h.getLevel().getEntitiesOfClass(ItemEntity.class, area).size(), "nothing dropped on the ground");
        // Imperial: 3x3 but drops on the ground; titan: no 3x3 at all.
        h.assertTrue(!WeaponAbilities.has(weapon(SetId.IMPERIAL, WeaponKind.MULTITOOL), WeaponAbilities.Ability.DIRECT_DROPS), "imperial keeps drops");
        h.assertTrue(!WeaponAbilities.has(weapon(SetId.TITAN, WeaponKind.MULTITOOL), WeaponAbilities.Ability.AREA_MINING), "titan has no 3x3");
        // Two uses left: one extra block, then the 3x3 stops, so the tool never breaks inside it; its last use is the
        // player's own block, which keeps its drop (vanilla's last block).
        for (int x = 1; x <= 3; x++) for (int y = 1; y <= 3; y++) h.setBlock(new BlockPos(x, y, 6), Blocks.STONE);
        p.getInventory().clearContent();
        ItemStack worn = weapon(SetId.VOID, WeaponKind.MULTITOOL);
        worn.set(Weapons.AREA_MINING.get(), true);
        worn.setDamageValue(worn.getMaxDamage() - 2);
        p.setItemInHand(InteractionHand.MAIN_HAND, worn);
        p.gameMode.destroyBlock(h.absolutePos(new BlockPos(2, 2, 6)));
        int stone = 0;
        for (int x = 1; x <= 3; x++) for (int y = 1; y <= 3; y++) if (h.getBlockState(new BlockPos(x, y, 6)).is(Blocks.STONE)) stone++;
        CoreTests.eq(h, 7, stone, "two uses left: one extra block, then the 3x3 stops");
        CoreTests.eq(h, 2, p.getInventory().countItem(Items.COBBLESTONE), "the extra block's drop and the centre's own: the tool was whole for it");
        h.assertTrue(p.getMainHandItem().isEmpty(), "the last use went to the player's own block, as in vanilla");
        CoreTests.removePlayers(h, p);
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR)
    public static void voidLifesteal(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        p.setHealth(10);
        p.setItemInHand(InteractionHand.MAIN_HAND, weapon(SetId.VOID, WeaponKind.SWORD));
        Zombie zombie = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(4, 1, 4));
        zombie.hurt(p.damageSources().playerAttack(p), 10);
        float dealt = 20 - zombie.getHealth();
        h.assertTrue(dealt > 9, "the hit landed (" + dealt + ")");
        near(h, 10 + dealt * 0.05f, p.getHealth(), "heals 5% of the damage dealt at stage I");
        ItemStack three = weapon(SetId.VOID, WeaponKind.BATTLEAXE);
        three.set(ArmorStages.STAGE.get(), 3);
        p.setItemInHand(InteractionHand.MAIN_HAND, three);
        p.setHealth(10);
        Zombie second = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(6, 1, 4));
        second.hurt(p.damageSources().playerAttack(p), 10);
        near(h, 10 + (20 - second.getHealth()) * 0.12f, p.getHealth(), "12% at stage III");
        // Armor pierce: 40% of the armor's reduction is ignored at stage III.
        Zombie armored = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(8, 1, 4));
        armored.getAttribute(Attributes.ARMOR).setBaseValue(20);
        Zombie control = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(10, 1, 4));
        control.getAttribute(Attributes.ARMOR).setBaseValue(20);
        armored.hurt(p.damageSources().playerAttack(p), 10);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.NETHERITE_SWORD));
        control.hurt(p.damageSources().playerAttack(p), 10);
        float pierced = 20 - armored.getHealth(), blocked = 20 - control.getHealth();
        near(h, 10 - (10 - blocked) * 0.6f, pierced, "armor pierce");
        CoreTests.removePlayers(h, p);
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR)
    public static void enderStrikeDashesAndCoolsDown(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        // Test positions are reused between batches; make sure nothing left over blocks the view.
        for (int x = 0; x < 16; x++) for (int y = 1; y <= 3; y++) for (int z = 0; z < 16; z++) h.setBlock(new BlockPos(x, y, z), Blocks.AIR);
        Vec3 start = h.absoluteVec(new Vec3(4.5, 1, 2.5));
        p.moveTo(start.x, start.y, start.z, 0, 8);
        Zombie zombie = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(4, 1, 8));
        ItemStack sword = weapon(SetId.IMPERIAL, WeaponKind.SWORD);
        p.setItemInHand(InteractionHand.MAIN_HAND, sword);
        var seen = WeaponAbilities.lookTarget(p, WeaponAbilities.enderRange(1));
        h.assertTrue(seen == zombie, "looking at the zombie 5.5 blocks away, saw " + seen);
        var result = p.getMainHandItem().use(h.getLevel(), p, InteractionHand.MAIN_HAND);
        h.assertTrue(result.getResult().consumesAction(), "Ender Strike used");
        h.assertTrue(p.distanceTo(zombie) < 2.0, "dashed to the zombie (" + p.distanceTo(zombie) + ")");
        h.assertTrue(zombie.getHealth() < zombie.getMaxHealth(), "and struck it");
        h.assertTrue(p.getCooldowns().isOnCooldown(sword.getItem()), "now on cooldown");
        near(h, 1.0, p.getCooldowns().getCooldownPercent(sword.getItem(), 0), "full cooldown");
        CoreTests.eq(h, List.of(160, 140, 120), List.of(WeaponAbilities.enderCooldown(1), WeaponAbilities.enderCooldown(2), WeaponAbilities.enderCooldown(3)),
                "cooldown 8 / 7 / 6 s");
        CoreTests.eq(h, List.of(6, 8, 10), List.of(WeaponAbilities.enderRange(1), WeaponAbilities.enderRange(2), WeaponAbilities.enderRange(3)),
                "range 6 / 8 / 10 blocks");
        // Too far for stage I: nothing happens, no cooldown.
        ServerPlayer q = h.makeMockServerPlayerInLevel();
        Vec3 far = h.absoluteVec(new Vec3(12.5, 1, 1.5));
        q.moveTo(far.x, far.y, far.z, 0, 0);
        h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(12, 1, 9));
        ItemStack qs = weapon(SetId.IMPERIAL, WeaponKind.BATTLEAXE);
        q.setItemInHand(InteractionHand.MAIN_HAND, qs);
        q.getMainHandItem().use(h.getLevel(), q, InteractionHand.MAIN_HAND);
        h.assertTrue(!q.getCooldowns().isOnCooldown(qs.getItem()), "out of range: no strike, no cooldown");
        CoreTests.removePlayers(h, p, q);
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR)
    public static void elementalHits(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        Zombie a = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(3, 1, 3));
        p.setItemInHand(InteractionHand.MAIN_HAND, titan(WeaponKind.SWORD, Element.FROST));
        a.hurt(p.damageSources().playerAttack(p), 2);
        var slow = a.getEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN);
        h.assertTrue(slow != null && slow.getAmplifier() == 1 && slow.getDuration() == 60, "frost: Slowness II for 3 s");
        Zombie b = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(6, 1, 3));
        ItemStack magma = titan(WeaponKind.BATTLEAXE, Element.MAGMA);
        magma.set(ArmorStages.STAGE.get(), 3);
        p.setItemInHand(InteractionHand.MAIN_HAND, magma);
        b.hurt(p.damageSources().playerAttack(p), 2);
        h.assertTrue(b.getRemainingFireTicks() >= 150, "magma III: on fire for 8 s (" + b.getRemainingFireTicks() + ")");
        ItemStack tide = titan(WeaponKind.SWORD, Element.TIDE);
        tide.set(ArmorStages.STAGE.get(), 2);
        double kb = 0;
        for (var e : tide.getAttributeModifiers().modifiers()) if (e.attribute().is(Attributes.ATTACK_KNOCKBACK)) kb += e.modifier().amount();
        near(h, 1.5, kb, "tide II: +1.5 knockback");
        CoreTests.removePlayers(h, p);
        h.succeed();
    }
}
