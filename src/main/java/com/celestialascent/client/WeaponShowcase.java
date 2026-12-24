package com.celestialascent.client;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.ArmorStages;
import com.celestialascent.armor.SetId;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.Titans;
import com.celestialascent.weapons.Consumables;
import com.celestialascent.weapons.Enchants;
import com.celestialascent.weapons.WeaponAbilities;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.Weapons;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.CriticalHitEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import static com.celestialascent.client.Showcase.CLEAR;
import static com.celestialascent.client.Showcase.STEPS;
import static com.celestialascent.client.Showcase.cmd;
import static com.celestialascent.client.Showcase.step;

/**
 * Showcase steps for weapons and tools (dev only, part of {@link Showcase}): armor-stand lineups of every weapon at
 * every stage, an item-frame wall, the titan element tints, each ability happening in the world (with a caption
 * that states what was measured), tooltip boards, oil and potion, and the JEI pages.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID, value = Dist.CLIENT)
public final class WeaponShowcase {
    private WeaponShowcase() {}

    private static final String[] TIERS = {"titan", "imperial", "stellar", "void", "ascendant"};
    private static final String[] KINDS = {"sword", "battleaxe", "multitool"};

    /** What the last ability step measured; drawn at the top of HUD shots. */
    static volatile String caption;

    private static String item(String id, int stage, String element) {
        String comp = "\"celestialascent:armor_stage\":" + stage + (element == null ? "" : ",\"celestialascent:element\":\"" + element + "\"");
        return "{id:\"celestialascent:" + id + "\",count:1,components:{" + comp + "}}";
    }

    /** An armor stand seen from its right side, wearing a tier's armor at a stage and holding a weapon at the same stage. */
    private static String stand(double x, double z, String tier, String kind, int stage, String element) {
        return stand(x, z, tier, kind, stage, element, 0);
    }

    private static String stand(double x, double z, String tier, String kind, int stage, String element, int yaw) {
        String[] pieces = {"boots", "leggings", "chestplate", "helmet"};
        StringBuilder armor = new StringBuilder();
        for (int i = 0; i < 4; i++) {
            if (i > 0) armor.append(',');
            String el = tier.equals("titan") ? (element == null ? "frost" : element) : null;
            armor.append(item(tier + "_" + pieces[i], stage, el));
        }
        return "summon armor_stand " + x + " 200 " + z + " {ShowArms:1b,NoBasePlate:1b,NoGravity:1b,Invulnerable:1b,Rotation:[" + yaw + "f,0f],"
                + "Pose:{RightArm:[-145f,0f,0f],LeftArm:[-10f,0f,-10f]},HandItems:[" + item(tier + "_" + kind, stage, element) + ",{}],ArmorItems:[" + armor + "]}";
    }

    private static String frame(int x, int y, int z, String itemNbt) {
        return "summon item_frame " + x + " " + y + " " + z + " {Facing:2b,Invisible:1b,Fixed:1b,Item:" + itemNbt + "}";
    }

    static void build() {
        // ---- lineups: one shot per tier, nine stands (sword, battleaxe, multitool at stages I, II, III), the weapon raised over each head (seen from the side the sprite faces the camera)
        // Leftover bosses in the dev world would keep boss bars and stage banners on screen.
        step(100, null, 0, 0, "kill @e[type=!minecraft:player]", "fill -24 200 -12 24 212 24 minecraft:air",
                "fill -24 199 -12 24 199 24 minecraft:polished_deepslate", "time set 6000", "weather clear");
        for (String tier : TIERS) {
            List<String> cmds = new ArrayList<>(List.of(CLEAR));
            for (int k = 0; k < 3; k++) {
                for (int st = 1; st <= 3; st++) {
                    double z = -6.4 + (k * 3 + st - 1) * 1.6;
                    cmds.add(stand(4, z, tier, KINDS[k], st, tier.equals("titan") && k < 2 ? "frost" : null));
                }
            }
            cmds.add("tp @s -2.9 201.6 0 -90 9");
            step(50, "weapons_lineup_" + tier, -90, 9, cmds.toArray(String[]::new));
        }
        // ---- the wall: every sprite at every stage in item frames (rows: tiers, columns: kind x stage)
        STEPS.add(new Showcase.Step(60, p -> {
            cmd(p, CLEAR);
            cmd(p, "kill @e[type=item_frame]");
            cmd(p, "fill -10 199 9 10 206 9 minecraft:smooth_quartz");
            for (int t = 0; t < TIERS.length; t++) {
                for (int k = 0; k < 3; k++) {
                    for (int st = 1; st <= 3; st++) {
                        int x = 5 - (k * 4 + st - 1);
                        String el = TIERS[t].equals("titan") && k < 2 ? "frost" : null;
                        cmd(p, frame(x, 205 - t, 8, item(TIERS[t] + "_" + KINDS[k], st, el)));
                    }
                }
            }
            cmd(p, "tp @s 0 202.6 3.6 0 4");
        }, "weapons_wall", 0, 4, CameraType.FIRST_PERSON));
        // ---- titan elements: sword and battleaxe in each element (and none) at stage III, frames and stands
        STEPS.add(new Showcase.Step(50, p -> {
            cmd(p, CLEAR);
            cmd(p, "kill @e[type=item_frame]");
            String[] els = {null, "frost", "tide", "storm", "magma"};
            // columns: no element, frost, tide, storm, magma; rows: sword III, battleaxe III, sword I, battleaxe I
            for (int i = 0; i < els.length; i++) {
                for (int k = 0; k < 2; k++) {
                    cmd(p, frame(4 - i * 2, 205 - k, 8, item("titan_" + KINDS[k], 3, els[i])));
                    cmd(p, frame(4 - i * 2, 203 - k, 8, item("titan_" + KINDS[k], 1, els[i])));
                }
            }
            cmd(p, "tp @s -1 202.4 4.2 0 0");
        }, "weapons_elements", 0, 0, CameraType.FIRST_PERSON));
        STEPS.add(new Showcase.Step(40, p -> {
            cmd(p, CLEAR);
            cmd(p, "kill @e[type=item_frame]");
            cmd(p, "fill -10 199 9 10 206 9 minecraft:air");
            cmd(p, "fill -10 199 9 10 199 9 minecraft:polished_deepslate");
            String[] els = {"frost", "tide", "storm", "magma"};
            for (int i = 0; i < 4; i++) {
                cmd(p, stand(4, -2.4 + i * 1.6, "titan", "sword", 3, els[i]));
            }
            cmd(p, "tp @s -0.8 201.3 0 -90 8");
        }, "weapons_elements_stands", -90, 8, CameraType.FIRST_PERSON));

        // ---- abilities in the world (HUD on: hand, hotbar, hearts; caption states the measured result)
        step(20, null, 0, 0, CLEAR, "kill @e[type=item_frame]", "fill -24 200 -12 24 212 24 minecraft:air", "time set 6000", "gamemode survival",
                "effect give @s minecraft:resistance 600 4 true", "effect give @s minecraft:saturation 600 1 true");
        ability("hud_ability_frost", "titan_sword", 3, "frost", 1, p -> {
            Zombie z = zombie(p, 0, 200, 3);
            WeaponAbilities.alwaysArc = false;
            p.attack(z);
            var slow = z.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
            caption = "Frost Titan Sword III hit the zombie: " + (slow == null ? "no effect!" : "Slowness " + (slow.getAmplifier() + 1) + " for " + slow.getDuration() / 20.0 + " s");
        });
        ability("hud_ability_magma", "titan_battleaxe", 2, "magma", 4, p -> {
            Zombie z = zombie(p, 0, 200, 3);
            p.attack(z);
            caption = "Magma Titan Battleaxe II hit the zombie: on fire for " + z.getRemainingFireTicks() / 20.0 + " s";
        });
        ability("hud_ability_tide", "titan_sword", 3, "tide", 9, p -> {
            Zombie z = zombie(p, 0, 200, 2.5);
            z.setNoAi(false);
            Vec3 before = z.position();
            p.attack(z);
            WeaponShowcase.later(p, 6, () -> caption = "Tide Titan Sword III: knockback " + String.format("%.1f", z.position().distanceTo(before))
                    + " blocks (attribute +" + WeaponAbilities.tideKnockback(3) + ")");
        });
        ability("hud_ability_storm", "titan_sword", 3, "storm", 2, p -> {
            Zombie target = zombie(p, 0, 200, 3);
            List<Zombie> others = List.of(zombie(p, -2.5, 200, 4.5), zombie(p, 2.5, 200, 5), zombie(p, 0.5, 200, 6.5), zombie(p, -1.5, 200, 7));
            WeaponAbilities.alwaysArc = true;
            p.attack(target);
            WeaponAbilities.alwaysArc = false;
            long hurt = others.stream().filter(z -> z.getHealth() < z.getMaxHealth()).count();
            caption = "Storm Titan Sword III: lightning arced to " + hurt + " of 4 nearby zombies";
        });
        // (the arc lives 6 ticks: that shot is taken 2 ticks after the hit)
        // Ender Strike: before (8 blocks away) and right after the dash
        STEPS.add(new Showcase.Step(30, p -> {
            cmd(p, CLEAR);
            hold(p, "imperial_sword", 2, null);
            zombie(p, 0, 200, 8);
            cmd(p, "tp @s 0 200 0 0 4");
            caption = "Imperial Sword II: the zombie is 8 blocks away (Ender Strike reaches " + WeaponAbilities.enderRange(2) + ")";
        }, "hud_ability_ender_strike_before", 0, 4, CameraType.THIRD_PERSON_BACK));
        STEPS.add(new Showcase.Step(8, p -> {
            Vec3 from = p.position();
            var result = p.getMainHandItem().use(p.serverLevel(), p, InteractionHand.MAIN_HAND);
            boolean cd = p.getCooldowns().isOnCooldown(p.getMainHandItem().getItem());
            caption = "Ender Strike: " + (result.getResult().consumesAction() ? "dashed " + String.format("%.1f", p.position().distanceTo(from)) + " blocks and struck" : "FAILED")
                    + ", cooldown " + (cd ? WeaponAbilities.enderCooldown(2) / 20 + " s" : "missing!");
        }, "hud_ability_ender_strike", 0, 4, CameraType.THIRD_PERSON_BACK));
        // Falling star: night, a critical hit with a stellar sword
        // Night first: time packets go out once a second.
        step(30, null, 0, 0, CLEAR, "time set 18000", "tp @s 0 200 -4 0 -22");
        STEPS.add(new Showcase.Step(7, p -> {
            caption = "Stellar Sword III critical hit at night: a star crystal falls onto the target";
            hold(p, "stellar_sword", 3, null);
            Zombie z = zombie(p, 0, 200, 4);
            cmd(p, "tp @s 0 200 -4 0 -22");
            var crit = new CriticalHitEvent(p, z, 1.5f, true);
            NeoForge.EVENT_BUS.post(crit);
            later(p, 12, () -> caption = "Stellar Sword III critical hit at night: falling star dealt " + String.format("%.0f", z.getMaxHealth() - z.getHealth())
                    + " damage (" + WeaponAbilities.starDamage(3) + " at stage III)");
        }, "hud_ability_falling_star", 0, -22, CameraType.FIRST_PERSON));
        step(10, "hud_ability_falling_star_impact", 0, -6, "tp @s 0 200 -2 0 -6");
        // Void: lifesteal shown on the hearts
        STEPS.add(new Showcase.Step(20, p -> {
            cmd(p, CLEAR);
            cmd(p, "time set 6000");
            cmd(p, "effect clear @s minecraft:resistance");
            hold(p, "void_battleaxe", 3, null);
            p.setHealth(8);
            Zombie z = zombie(p, 0, 200, 2.5);
            z.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(10);
            float before = p.getHealth();
            p.attack(z);
            caption = String.format("Void Battleaxe III: dealt %.1f through 10 armor, healed %.2f (%d%%)", z.getMaxHealth() - z.getHealth(), p.getHealth() - before,
                    Math.round(WeaponAbilities.voidHeal(3) * 100));
            cmd(p, "tp @s 0 200 0 0 10");
        }, "hud_ability_void", 0, 10, CameraType.FIRST_PERSON));
        // Multitool: 3x3 mining, ore sense, drops into the inventory
        STEPS.add(new Showcase.Step(30, p -> {
            cmd(p, CLEAR);
            cmd(p, "effect give @s minecraft:resistance 600 4 true");
            p.setHealth(20);
            cmd(p, "clear @s");
            cmd(p, "fill -3 200 4 3 204 4 minecraft:stone");
            hold(p, "void_multitool", 2, null);
            p.getMainHandItem().set(Weapons.AREA_MINING.get(), true);
            cmd(p, "tp @s 0.5 200 1.5 0 10");
        }, null, 0, 10, CameraType.FIRST_PERSON));
        STEPS.add(new Showcase.Step(20, p -> {
            p.gameMode.destroyBlock(new BlockPos(0, 201, 4));
            int cobble = p.getInventory().countItem(Items.COBBLESTONE);
            int ground = p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, p.getBoundingBox().inflate(8)).size();
            caption = "Void Multitool (3x3 on): mined " + (9 - countStone(p)) + " blocks with one break; " + cobble + " cobblestone went into the inventory, " + ground + " items on the ground";
            cmd(p, "tp @s 0.5 200 -1.5 0 6");
        }, "hud_ability_area_mining", 0, 6, CameraType.FIRST_PERSON));
        STEPS.add(new Showcase.Step(30, p -> {
            cmd(p, CLEAR);
            cmd(p, "fill -6 199 2 6 205 12 minecraft:stone");
            cmd(p, "fill -6 200 2 6 203 2 minecraft:air");
            String[] ores = {"diamond_ore", "gold_ore", "iron_ore", "redstone_ore", "lapis_ore", "emerald_ore", "coal_ore", "copper_ore"};
            int[][] at = {{-3, 201, 6}, {2, 202, 7}, {4, 200, 5}, {-1, 199, 8}, {0, 203, 9}, {-5, 202, 5}, {3, 204, 10}, {1, 200, 4}};
            for (int i = 0; i < ores.length; i++) cmd(p, "setblock " + at[i][0] + " " + at[i][1] + " " + at[i][2] + " minecraft:" + ores[i]);
            cmd(p, "fill -2 201 4 -1 202 5 minecraft:diamond_ore");
            cmd(p, "setblock 0 201 3 minecraft:iron_ore");
            hold(p, "stellar_multitool", 3, null);
            cmd(p, "tp @s 0.5 200 0.4 0 12");
        }, null, 0, 12, CameraType.FIRST_PERSON));
        STEPS.add(new Showcase.Step(10, p -> {
            p.gameMode.destroyBlock(new BlockPos(0, 201, 3));
            caption = "Stellar Multitool III mined an iron ore: every ore within " + WeaponAbilities.oreRadius(3) + " blocks glows through the rock for 5 s";
        }, "hud_ability_ore_sense", 0, 12, CameraType.FIRST_PERSON));

        // Remove the mining scenes and mend the floor (an unnamed step, so it also runs when shots are skipped).
        step(10, null, 0, 0, CLEAR, "fill -6 199 2 6 205 12 minecraft:air", "fill -24 199 -12 24 199 24 minecraft:polished_deepslate", "time set 6000");
        // ---- oil and potion
        STEPS.add(new Showcase.Step(20, p -> {
            cmd(p, CLEAR);
            cmd(p, "clear @s");
            hold(p, "ascendant_sword", 1, null);
            p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Consumables.CELESTIAL_OIL.get(), 3));
            var r = p.getOffhandItem().use(p.serverLevel(), p, InteractionHand.OFF_HAND);
            caption = "Celestial Oil " + (r.getResult().consumesAction() ? "applied" : "FAILED") + ": the sword glints, x1.25 against bosses for "
                    + Consumables.oilTicks() / 1200 + " min";
            cmd(p, "tp @s 0 200 0 0 0");
        }, "hud_oil_applied", 0, 0, CameraType.FIRST_PERSON));
        STEPS.add(new Showcase.Step(30, p -> {
            cmd(p, CLEAR);
            p.addEffect(new MobEffectInstance(Consumables.STEADFAST, Consumables.STEADFAST_TICKS, 0, false, false, true));
            CelestialBoss boss = Titans.FROST_TITAN.get().create(p.serverLevel());
            boss.moveTo(0, 200, 6, 180, 0);
            boss.setNoAi(true);
            p.serverLevel().addFreshEntity(boss);
            cmd(p, "effect clear @s minecraft:resistance");
            p.setHealth(20);
            p.invulnerableTime = 0;
            boss.hitTarget(p, 4);
            float normal = 20 - p.getHealth();
            p.setHealth(20);
            p.invulnerableTime = 0;
            boss.forceAttack("absolute_zero", p);
            boss.hitTarget(p, 4);
            float ult = 20 - p.getHealth();
            p.setHealth(20);
            boss.discard();
            caption = String.format("Steadfastness: a normal frost titan hit did %.1f, the same hit during its ultimate %.1f (-%d%%)", normal, ult,
                    Math.round((1 - ult / normal) * 100));
            cmd(p, "tp @s 0 200 0 0 0");
        }, "hud_steadfast", 0, 0, CameraType.FIRST_PERSON));
        STEPS.add(new Showcase.Step(10, p -> {
            cmd(p, CLEAR);
            cmd(p, "effect give @s minecraft:resistance 600 4 true");
            Minecraft.getInstance().execute(() -> Minecraft.getInstance().setScreen(new InventoryScreen(Minecraft.getInstance().player)));
        }, "hud_steadfast_inventory", 0, 0, CameraType.FIRST_PERSON));
        STEPS.add(new Showcase.Step(5, p -> Minecraft.getInstance().execute(() -> Minecraft.getInstance().setScreen(null)), null, 0, 0, CameraType.FIRST_PERSON));
        // ---- the four enchantments at work on a frost titan that has just changed stage
        // 80 ticks: Stage Breaker's window opens when the stage change's 70-tick transition scene ends.
        STEPS.add(new Showcase.Step(80, p -> {
            cmd(p, CLEAR);
            cmd(p, "gamemode creative");
            CelestialBoss boss = Titans.FROST_TITAN.get().create(p.serverLevel());
            boss.moveTo(0.5, 200, 8.5, 180, 0);
            boss.setYBodyRot(180);
            boss.setYHeadRot(180);
            boss.skipIntro();
            p.serverLevel().addFreshEntity(boss);
            boss.setHealth(boss.getMaxHealth() * 0.6f); // stage II on its next tick
            enchantBoss = boss;
            cmd(p, "tp @s 0.5 200 -2.5 0 -4");
        }, null, 0, -4, CameraType.FIRST_PERSON));
        STEPS.add(new Showcase.Step(20, p -> {
          try {
            CelestialBoss boss = enchantBoss;
            boss.setNoAi(true);
            var level = p.serverLevel();
            var src = p.damageSources().playerAttack(p);
            ItemStack bane = enchant(new ItemStack(Items.NETHERITE_SWORD), Enchants.CELESTIAL_BANE, 5, level);
            float baneDmg = net.minecraft.world.item.enchantment.EnchantmentHelper.modifyDamage(level, bane, boss, src, 8);
            ItemStack breaker = enchant(new ItemStack(Items.NETHERITE_SWORD), Enchants.STAGE_BREAKER, 3, level);
            p.setItemInHand(InteractionHand.MAIN_HAND, breaker);
            float breakerMult = com.celestialascent.weapons.BossCounters.bossHit(boss, src);
            ItemStack res = enchant(staged("void_sword", 1, null, 0), Enchants.RESONANCE, 3, level);
            ArmorStages.resonate(res, 100, level);
            cmd(p, "gamemode survival");
            cmd(p, "effect clear @s");
            String[] slots = {"head", "chest", "legs", "feet"}, pieces = {"helmet", "chestplate", "leggings", "boots"};
            for (int i = 0; i < 4; i++) cmd(p, "item replace entity @s armor." + slots[i] + " with minecraft:netherite_" + pieces[i]);
            float plain = hitFrom(boss, p);
            for (var slot : new net.minecraft.world.entity.EquipmentSlot[]{net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
                    net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET}) {
                enchant(p.getItemBySlot(slot), Enchants.STARWARD, 4, level);
            }
            float starward = hitFrom(boss, p);
            p.setItemInHand(InteractionHand.MAIN_HAND, bane);
            caption = String.format("Celestial Bane V: 8 -> %.1f damage on the boss.  Stage Breaker III right after its stage change: x%.2f.\n"
                            + "Starward IV on all four pieces: boss hit %.1f -> %.1f (-%d%%).  Resonance III: +100 resonance became +%d.",
                    baneDmg, breakerMult, plain, starward, Math.round((1 - starward / plain) * 100), ArmorStages.resonance(res));
            cmd(p, "gamemode creative");
            cmd(p, "tp @s 0.5 200 -2.5 0 -4");
          } catch (Throwable t) {
            com.mojang.logging.LogUtils.getLogger().error("[showcase] enchantments step failed", t);
          }
        }, null, 0, -4, CameraType.FIRST_PERSON));
        // (outside the ring of ice spikes the stage change raised around the boss)
        step(20, "hud_enchantments", 0, -2, "tp @s 0.5 200 -5.5 0 -2");
        STEPS.add(new Showcase.Step(5, p -> {
            if (enchantBoss != null) enchantBoss.discard();
            cmd(p, "clear @s");
            cmd(p, "effect give @s minecraft:resistance 600 4 true");
        }, null, 0, 0, CameraType.FIRST_PERSON));

        // ---- tooltip boards (real tooltips of real stacks)
        board("tooltips_titan", () -> List.of(staged("titan_sword", 1, "frost", 120), staged("titan_battleaxe", 2, "storm", 1800), staged("titan_multitool", 3, null, 0),
                staged("titan_sword", 1, "magma", 600)));
        board("tooltips_late", () -> List.of(staged("imperial_sword", 2, null, 900), staged("stellar_battleaxe", 1, null, 300), staged("void_multitool", 2, null, 400),
                staged("ascendant_sword", 3, null, 0)));
        board("tooltips_enchantments", () -> {
            var lookup = Minecraft.getInstance().level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
            List<ItemStack> out = new ArrayList<>();
            for (var key : Enchants.ALL) out.add(Enchants.book(lookup, key, Enchants.maxLevel(key)));
            return out;
        });
        board("tooltips_oil_potion", () -> {
            ItemStack oiled = staged("stellar_sword", 2, null, 50);
            Consumables.applyOil(oiled, Minecraft.getInstance().level.getGameTime());
            ItemStack sword = new ItemStack(Items.NETHERITE_SWORD);
            Consumables.applyOil(sword, Minecraft.getInstance().level.getGameTime() - 3000);
            return List.of(new ItemStack(Consumables.CELESTIAL_OIL.get()), oiled, sword,
                    PotionContents.createItemStack(Items.POTION, Consumables.STEADFAST_POTION),
                    PotionContents.createItemStack(Items.SPLASH_POTION, Consumables.LONG_STEADFAST_POTION));
        });
        STEPS.add(new Showcase.Step(5, p -> {
            caption = null;
            cmd(p, CLEAR);
            cmd(p, "clear @s");
            cmd(p, "gamemode creative");
            cmd(p, "effect clear @s");
            cmd(p, "tp @s 0 200 -8 0 0");
            Minecraft.getInstance().execute(() -> Minecraft.getInstance().setScreen(null));
        }, null, 0, 0, CameraType.FIRST_PERSON));
        if (net.neoforged.fml.ModList.get().isLoaded("jei")) jei();
    }

    /**
     * C1: each tier's three weapons at stages III, IV and V on stands (seen from the side, as the stages I to III lineups),
     * and the wall of every sprite at every stage I to V in item frames (rows: tiers; columns: kind and stage, a gap
     * between the kinds; 17 columns from x 9 to -7, so the camera stands farther back than for the old wall).
     */
    static void c1Build() {
        step(40, null, 0, 0, "kill @e[type=!minecraft:player]", "time set 6000", "weather clear");
        for (String tier : TIERS) {
            List<String> cmds = new ArrayList<>(List.of(CLEAR));
            for (int k = 0; k < 3; k++) {
                for (int st = 3; st <= 5; st++) {
                    double z = -6.4 + (k * 3 + st - 3) * 1.6;
                    cmds.add(stand(4, z, tier, KINDS[k], st, tier.equals("titan") && k < 2 ? "frost" : null));
                }
            }
            cmds.add("tp @s -2.9 201.6 0 -90 9");
            step(50, "c1_weapons_lineup_" + tier, -90, 9, cmds.toArray(String[]::new));
        }
        STEPS.add(new Showcase.Step(60, p -> {
            cmd(p, CLEAR);
            cmd(p, "kill @e[type=item_frame]");
            cmd(p, "fill -10 199 9 12 206 9 minecraft:smooth_quartz");
            for (int t = 0; t < TIERS.length; t++) {
                for (int k = 0; k < 3; k++) {
                    for (int st = 1; st <= 5; st++) {
                        int x = 9 - (k * 6 + st - 1);
                        String el = TIERS[t].equals("titan") && k < 2 ? "frost" : null;
                        cmd(p, frame(x, 205 - t, 8, item(TIERS[t] + "_" + KINDS[k], st, el)));
                    }
                }
            }
            cmd(p, "tp @s 1 202.6 1.4 0 4");
        }, "c1_weapons_wall", 0, 4, CameraType.FIRST_PERSON));
        STEPS.add(new Showcase.Step(10, p -> {
            cmd(p, "kill @e[type=item_frame]");
            cmd(p, "fill -10 199 9 12 206 9 minecraft:air");
            cmd(p, "fill -10 199 9 12 199 9 minecraft:polished_deepslate");
        }, null, 0, 0, CameraType.FIRST_PERSON));
    }

    private static CelestialBoss enchantBoss;

    private static ItemStack enchant(ItemStack s, net.minecraft.resources.ResourceKey<net.minecraft.world.item.enchantment.Enchantment> key, int lvl,
                                     net.minecraft.server.level.ServerLevel level) {
        Enchants.holder(level, key).ifPresent(h -> s.enchant(h, lvl));
        return s;
    }

    /** Damage one boss hit does to the player (health restored afterwards). */
    private static float hitFrom(CelestialBoss boss, ServerPlayer p) {
        p.setHealth(20);
        p.invulnerableTime = 0;
        boss.hitTarget(p, 6);
        float d = 20 - p.getHealth();
        p.setHealth(20);
        return d;
    }

    private static int countStone(ServerPlayer p) {
        int n = 0;
        for (int x = -1; x <= 1; x++) for (int y = 200; y <= 202; y++) if (p.serverLevel().getBlockState(new BlockPos(x, y, 4)).is(Blocks.STONE)) n++;
        return n;
    }

    private static Showcase.Step withTicks(Showcase.Step s, int ticks) {
        return new Showcase.Step(ticks, s.server(), s.shot(), s.yaw(), s.pitch(), s.camera());
    }

    /** One ability shot: clear, hold the weapon, face the scene, run {@code action} (which sets the caption). */
    private static void ability(String shot, String weapon, int stage, String element, int wait, java.util.function.Consumer<ServerPlayer> action) {
        STEPS.add(new Showcase.Step(Math.max(2, wait), p -> {
            cmd(p, CLEAR);
            hold(p, weapon, stage, element);
            cmd(p, "tp @s 0 200 0 0 8");
            p.moveTo(0.5, 200, 0.5, 0, 8);
            action.accept(p);
        }, shot, 0, 8, CameraType.FIRST_PERSON));
    }

    private static void hold(ServerPlayer p, String id, int stage, String element) {
        ItemStack s = staged(id, stage, element, 0);
        p.setItemInHand(InteractionHand.MAIN_HAND, s);
        p.getCooldowns().removeCooldown(s.getItem());
    }

    private static ItemStack staged(String id, int stage, String element, int resonance) {
        ItemStack s = new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, id)));
        s.set(ArmorStages.STAGE.get(), stage);
        if (resonance > 0) s.set(ArmorStages.RESONANCE.get(), resonance);
        if (element != null) s.set(Titans.ELEMENT.get(), Element.valueOf(element.toUpperCase()));
        return s;
    }

    private static Zombie zombie(ServerPlayer p, double x, double y, double z) {
        // Husks: zombies that do not burn in the sun (any fire in these shots comes from a weapon)
        Zombie zb = EntityType.HUSK.create(p.serverLevel());
        zb.moveTo(x + 0.5, y, z + 0.5, 180, 0);
        zb.setYBodyRot(180);
        zb.setYHeadRot(180);
        zb.setNoAi(true);
        zb.setPersistenceRequired();
        p.serverLevel().addFreshEntity(zb);
        return zb;
    }

    private static void later(ServerPlayer p, int ticks, Runnable r) {
        com.celestialascent.core.Scheduler.later(p.serverLevel(), ticks, r);
    }

    private static void board(String shot, Supplier<List<ItemStack>> stacks) {
        STEPS.add(new Showcase.Step(15, p -> Minecraft.getInstance().execute(() -> Minecraft.getInstance().setScreen(new TooltipBoard(stacks.get()))),
                shot, 0, 0, CameraType.FIRST_PERSON));
    }

    private static void jei() {
        java.util.function.Function<String, ItemStack> it = id -> staged(id, 1, null, 0);
        STEPS.add(new Showcase.Step(40, p -> Showcase.client(() -> com.celestialascent.compat.jei.JeiShowcase.showStationRecipes(Titans.FORGE,
                new ItemStack(Weapons.get(SetId.TITAN, WeaponKind.SWORD).get()))), "jei_weapon_titan_forge", 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Showcase.Step(40, p -> Showcase.client(() -> com.celestialascent.compat.jei.JeiShowcase.showStationRecipes(com.celestialascent.abyss.Abyss.ASCENSION,
                new ItemStack(Weapons.get(SetId.ASCENDANT, WeaponKind.BATTLEAXE).get()))), "jei_weapon_ascension", 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Showcase.Step(40, p -> Showcase.client(() -> com.celestialascent.compat.jei.JeiShowcase.showStationRecipes(com.celestialascent.empire.Empire.FORGE,
                new ItemStack(Weapons.get(SetId.IMPERIAL, WeaponKind.MULTITOOL).get()))), "jei_weapon_evolution", 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Showcase.Step(40, p -> Showcase.client(() -> com.celestialascent.compat.jei.JeiShowcase.showInfo(
                new ItemStack(Weapons.get(SetId.STELLAR, WeaponKind.SWORD).get()))), "jei_info_weapons", 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Showcase.Step(40, p -> Showcase.client(() -> com.celestialascent.compat.jei.JeiShowcase.showInfo(
                new ItemStack(Consumables.CELESTIAL_OIL.get()))), "jei_info_oil", 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Showcase.Step(40, p -> Showcase.client(() -> com.celestialascent.compat.jei.JeiShowcase.showInfo(
                PotionContents.createItemStack(Items.POTION, Consumables.STEADFAST_POTION))), "jei_info_steadfast", 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Showcase.Step(40, p -> Showcase.client(() -> com.celestialascent.compat.jei.JeiShowcase.showRecipes(
                PotionContents.createItemStack(Items.POTION, Consumables.LONG_STEADFAST_POTION))), "jei_brewing_steadfast", 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Showcase.Step(40, p -> Showcase.client(() -> com.celestialascent.compat.jei.JeiShowcase.showRecipes(
                new ItemStack(Consumables.CELESTIAL_OIL.get()))), "jei_oil_recipe", 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Showcase.Step(40, p -> Showcase.client(() -> com.celestialascent.compat.jei.JeiShowcase.showSummons(0, 6)), "jei_summon_books", 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Showcase.Step(40, p -> Showcase.client(() -> com.celestialascent.compat.jei.JeiShowcase.showTrades("relic_dealer")), "jei_trades_relic_books", 0, 30,
                CameraType.FIRST_PERSON));
        STEPS.add(new Showcase.Step(10, p -> Showcase.client(() -> Minecraft.getInstance().setScreen(null)), null, 0, 0, CameraType.FIRST_PERSON));
    }

    /** Caption on top of HUD shots. */
    @SubscribeEvent
    public static void hud(RenderGuiEvent.Post e) {
        String c = caption;
        if (c == null || !Boolean.getBoolean("celestialascent.showcase")) return;
        GuiGraphics g = e.getGuiGraphics();
        // The action bar fade can leave the shader colour transparent.
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        var font = Minecraft.getInstance().font;
        String[] lines = c.split("\n");
        int w = 0;
        for (String l : lines) w = Math.max(w, font.width(l));
        int x = (g.guiWidth() - w) / 2;
        // Below the middle of the screen: the boss bars and the stage banner (with its edge glow) cover the top,
        // and GUI layers drawn there sit higher in z, so a caption at the top would be hidden behind them.
        int y = (int) (g.guiHeight() * 0.64f);
        g.fill(x - 6, y - 4, x + w + 6, y + 2 + lines.length * 10, 0xC0101018);
        for (int i = 0; i < lines.length; i++) g.drawString(font, lines[i], x, y + i * 10, 0xFFFFE9A0, false);
    }

    /** Dev-only screen: the real tooltips of a few stacks side by side, each under its item. */
    static final class TooltipBoard extends Screen {
        private final List<ItemStack> stacks;

        TooltipBoard(List<ItemStack> stacks) {
            super(Component.literal("Tooltips"));
            this.stacks = stacks;
        }

        @Override
        public void render(GuiGraphics g, int mx, int my, float pt) {
            g.fill(0, 0, width, height, 0xFF1C1E26);
            int n = Math.max(1, stacks.size()), col = width / n;
            List<List<Component>> all = stacks.stream().map(st -> Screen.getTooltipFromItem(Minecraft.getInstance(), st)).toList();
            for (int i = 0; i < n; i++) {
                int x = i * col + 6;
                g.pose().pushPose();
                g.pose().translate(x + col / 2f - 30, 6, 0);
                g.pose().scale(3, 3, 1);
                g.renderItem(stacks.get(i), 0, 0);
                g.pose().popPose();
                List<Component> lines = all.get(i);
                int h = lines.size() * 10 + 6, w = 0;
                for (Component c : lines) w = Math.max(w, font.width(c));
                float scale = Math.min(1f, (col - 12) / (float) (w + 8));
                g.pose().pushPose();
                g.pose().translate(x, 62, 0);
                g.pose().scale(scale, scale, 1);
                g.fill(-3, -3, w + 5, h, 0xF0100010);
                g.renderOutline(-4, -4, w + 10, h + 5, 0xFF5000A0);
                for (int l = 0; l < lines.size(); l++) g.drawString(font, lines.get(l), 1, l * 10 + (l > 0 ? 2 : 0), 0xFFFFFFFF);
                g.pose().popPose();
            }
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
