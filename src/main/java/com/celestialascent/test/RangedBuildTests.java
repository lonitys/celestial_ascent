package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.PlayerFx;
import com.celestialascent.armor.SetId;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.finale.RealmSeal;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.core.Fx2;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.evolution.Stages;
import com.celestialascent.evolution.build.Build;
import com.celestialascent.evolution.build.BuildTooltip;
import com.celestialascent.evolution.build.Hit;
import com.celestialascent.evolution.build.SideHits;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.perk.PerkValues;
import com.celestialascent.evolution.perk.Perks;
import com.celestialascent.evolution.socket.PowerId;
import com.celestialascent.evolution.socket.PowerValues;
import com.celestialascent.evolution.socket.SocketPower;
import com.celestialascent.evolution.socket.Sockets;
import com.celestialascent.evolution.socket.WeaponPowers;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.Titans;
import com.celestialascent.weapons.CelestialWeapon;
import com.celestialascent.weapons.Enchants;
import com.celestialascent.weapons.WeaponAbilities;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.ranged.RangedValues;
import com.celestialascent.weapons.ranged.Shot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.EnderDragonPart;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The build on an arrow's hit: the worn armour's perks and the sockets of the bow or crossbow that shot it, whatever its
 * shooter holds by then; what acts on everything the arrow hurts and what on its main target alone; the caps.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class RangedBuildTests {
    private RangedBuildTests() {}

    private static final String BUILD = "d1_build", BOSS = "d1_build_boss";
    private static final List<WeaponKind> RANGED = RangedItemTests.RANGED;
    private static final Vec3 AT = new Vec3(7.5, 2, 5.5), BEHIND = new Vec3(7.5, 2, 9.5), FLIES = new Vec3(0, 0, 3);

    /** A Titan weapon at stage V without an element, so without an ability of its own, with these splitters. */
    private static ItemStack weapon(WeaponKind kind, String... bosses) {
        return BuildTestKit.sockets(ShotTests.weapon(SetId.TITAN, kind, 5), bosses);
    }

    private static ItemStack titan(WeaponKind kind, Element el, int stage, String... bosses) {
        ItemStack s = BuildTestKit.sockets(ShotTests.weapon(SetId.TITAN, kind, stage), bosses);
        s.set(Titans.ELEMENT.get(), el);
        return s;
    }

    private static String[] three(String boss) {
        return Collections.nCopies(3, boss).toArray(String[]::new);
    }

    /** What a full shot of {@link #weapon} deals without a build. */
    private static float plain(WeaponKind kind) {
        return RangedValues.damage(SetId.TITAN, kind, 5);
    }

    private static AbstractArrow offHand(GameTestHelper h, ServerPlayer p, ItemStack s) {
        AbstractArrow a = ShotTestKit.shoot(h, p, s, InteractionHand.OFF_HAND, ShotTestKit.fullTicks(p, s), new ItemStack(Items.ARROW)).get(0);
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        return a;
    }

    /** The same arrow as one Volley shoots beside its own. */
    private static AbstractArrow extra(AbstractArrow a) {
        Shot.of(a).volley().put(a);
        return a;
    }

    private static DamageSource source(ServerPlayer p, AbstractArrow a) {
        return p.damageSources().arrow(a, p);
    }

    /** What the arrow takes of {@code target}, who has {@code health} left. */
    private static float loses(AbstractArrow a, LivingEntity target, float health) {
        target.invulnerableTime = 0;
        target.setHealth(health);
        ShotTestKit.hit(a, target, FLIES);
        return health - target.getHealth();
    }

    // ------------------------------------------------------------------ the hit

    /**
     * An arrow's hit as the parts see it: the shooter's own, no melee hit and never a crit, fully charged if the shot was, its
     * main target the first creature the shot's own arrow struck, whichever hand shot it. What the player swings at in the
     * same tick changes nothing of it, nor it anything of the swing. An extra arrow has no main target; an arrow of a vanilla
     * bow, one that is no shot any more and another player's are no hit of the build's.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BUILD)
    public static void theHitOfAnArrow(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h), q = Bosses2Tests.survivalPlayer(h, new Vec3(2.5, 2, 1.5));
        LivingEntity target = ShotTestKit.dummy(h, AT), other = ShotTestKit.dummy(h, new Vec3(2.5, 2, 9.5));
        try {
            for (boolean swings : new boolean[]{false, true}) for (WeaponKind kind : RANGED) {
                String what = kind.key + (swings ? ", in the tick of a swing at another target" : "");
                AbstractArrow a = ShotTestKit.shoot(h, p, weapon(kind));
                if (swings) {
                    BuildTestKit.swing(p, other);
                    BuildTestKit.crit(p, target);
                }
                ShotTestKit.damage(a, target, FLIES);
                DamageSource src = source(p, a);
                Hit hit = Build.hitOf(p, target, src);
                h.assertTrue(Build.own(p, src) && hit.own() && hit.ranged() && hit.shot().equals(Shot.of(a)) && !hit.melee(), what + ": the shooter's own, no melee hit: " + hit);
                h.assertTrue(hit.main() && hit.charged() && !hit.crit(), what + ": a main target, full, no crit: " + hit);
                h.assertFalse(Build.hitOf(p, other, src).main(), what + ": whom it did not strike first");
                h.assertFalse(Build.own(q, src) || Build.hitOf(q, target, src).own(), what + ": not another player's");
                if (swings) h.assertTrue(Build.mainTarget(p, other, p.damageSources().playerAttack(p)) && !Build.hitOf(p, target, p.damageSources().playerAttack(p)).main(), what + ": the swing's own target stays its");
            }
            AbstractArrow half = ShotTestKit.shoot(h, p, weapon(WeaponKind.BOW), InteractionHand.MAIN_HAND, 10, new ItemStack(Items.ARROW)).get(0);
            ShotTestKit.damage(half, target, FLIES);
            Hit hit = Build.hitOf(p, target, source(p, half));
            h.assertTrue(hit.main() && !hit.charged(), "a half draw: a main target, not fully charged: " + hit);

            AbstractArrow off = offHand(h, p, weapon(WeaponKind.BOW));
            ShotTestKit.damage(off, target, FLIES);
            hit = Build.hitOf(p, target, source(p, off));
            h.assertTrue(hit.own() && hit.main() && hit.charged() && !hit.shot().mainHand(), "from the off hand: a main target too: " + hit);

            AbstractArrow inside = ShotTestKit.shoot(h, p, weapon(WeaponKind.BOW));
            Build.abilityHits(() -> {
                ShotTestKit.damage(inside, target, FLIES);
                h.assertTrue(Build.hitOf(p, target, source(p, inside)).main(), "inside a set ability's own hits: an arrow's main target all the same");
            });

            List<AbstractArrow> fan = ShotTestKit.shoot(h, p, ShotTestKit.enchant(h, weapon(WeaponKind.CROSSBOW), Enchantments.MULTISHOT, 1), InteractionHand.MAIN_HAND, 40, new ItemStack(Items.ARROW));
            CoreTests.eq(h, 3, fan.size(), "Multishot's bolts");
            for (AbstractArrow a : fan.subList(1, 3)) {
                ShotTestKit.damage(a, target, FLIES);
                hit = Build.hitOf(p, target, source(p, a));
                h.assertTrue(hit.own() && !hit.main() && hit.charged(), "an outer bolt: no main target: " + hit);
            }

            AbstractArrow vanilla = ShotTestKit.shoot(h, p, new ItemStack(Items.BOW)), stuck = ShotTestKit.shoot(h, p, weapon(WeaponKind.BOW));
            Shot.forget(stuck);
            for (AbstractArrow a : List.of(vanilla, stuck)) {
                hit = Build.hitOf(p, target, source(p, a));
                h.assertFalse(Build.own(p, source(p, a)) || hit.own() || hit.main() || hit.charged(), "an arrow that is no shot of ours: " + hit);
            }
        } finally {
            ShotTestKit.done(h, p, q);
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ the powers

    /** What an arrow's hit did besides its damage; {@code healed}: the shooter. */
    private record Did(boolean slowed, boolean blind, boolean burns, float healed, int waves) {}

    private static int waves(ServerPlayer p) {
        return (int) PlayerFx.sentBy(p).stream().filter(s -> s.spec().kind() == Fx2.Kind.WAVE).count();
    }

    /** One hit of an arrow, the health its target lost to it, and a second creature it may go on to. */
    private static final class Strikes {
        final GameTestHelper h;
        final ServerPlayer p;
        final PowerId id;
        /** What the bolt after the hit must take of each target struck, and the health it had then. */
        final List<Runnable> after;

        Strikes(GameTestHelper h, ServerPlayer p, PowerId id, List<Runnable> after) {
            this.h = h;
            this.p = p;
            this.id = id;
            this.after = after;
        }

        /** {@code counts}: its damage and its pierce count on this hit; {@code acts}: it does what it does on a hit. */
        void check(AbstractArrow a, float full, boolean counts, boolean acts, String what) {
            LivingEntity target = id == PowerId.ASTRAL_SERAPH_WEAPON ? ShotTestKit.dummy(h.spawnWithNoFreeWill(EntityType.BLAZE, AT)) : ShotTestKit.dummy(h, AT);
            if (id == PowerId.SENTINEL_CONSTRUCT_WEAPON) target.getAttribute(Attributes.ARMOR).setBaseValue(20);
            p.setHealth(10);
            int waves = waves(p);
            WeaponPowers.alwaysStorm = true;
            float lost;
            try {
                lost = ShotTestKit.damage(a, target, FLIES);
            } finally {
                WeaponPowers.alwaysStorm = false;
            }
            float kept = CombatRules.getDamageAfterAbsorb(target, full, source(p, a), target.getArmorValue(), 0);
            float want = !counts ? kept : switch (id) {
                case SENTINEL_CONSTRUCT_WEAPON -> full - (full - kept) * (1 - PowerValues.SENTINEL_PIERCE);
                case ASTRAL_SERAPH_WEAPON -> full * (1 + PowerValues.SERAPH_FLYING);
                case SUN_HERALD_WEAPON -> full * (1 + PowerValues.HERALD_UNDEAD);
                case FIRST_ASCENDANT_WEAPON -> full * (1 + PowerValues.ASCENDANT_DAMAGE);
                default -> kept;
            };
            GearScoreTests.near(h, want, lost, 2e-3, what + ": what it takes");
            Did did = new Did(target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), target.hasEffect(MobEffects.BLINDNESS), target.getRemainingFireTicks() > 0,
                    Math.round((p.getHealth() - 10) * 1000) / 1000f, waves(p) - waves);
            float heals = Math.round(lost * PowerValues.VOID_LIFESTEAL * 1000) / 1000f;
            CoreTests.eq(h, new Did(acts && id == PowerId.FROST_TITAN_WEAPON, acts && id == PowerId.NEBULA_LEVIATHAN_WEAPON, acts && id == PowerId.MAGMA_TITAN_WEAPON,
                    acts && id == PowerId.VOID_SOVEREIGN_WEAPON ? heals : 0, acts && id == PowerId.TIDE_TITAN_WEAPON ? 1 : 0), did, what + ": what it does");
            target.clearFire();
            float left = target.getHealth(), bolt = acts && id == PowerId.STORM_TITAN_WEAPON ? PowerValues.STORM_DAMAGE : 0;
            target.moveTo(target.getX(), target.getY() + 30, target.getZ());
            after.add(() -> {
                GearScoreTests.near(h, bolt, left - target.getHealth(), 1e-3, what + ": what the lightning takes after the hit");
                target.discard();
            });
        }
    }

    /**
     * Every boss's power in a socket of a bow and of a crossbow. The shares of damage and armour count on everything the
     * shot hurts: the main target, whom it pierced on to, whom an extra arrow meets. What a power does on a hit, and its
     * healing, happens on the main target alone. An arrow from the off hand brings none of them, nor those of a sword in the
     * main hand. The Ender Colossus's is the arrow's speed.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BUILD, timeoutTicks = 60)
    public static void everyPowerOnAnArrow(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        List<Runnable> after = new ArrayList<>();
        try {
            for (WeaponKind kind : RANGED) for (PowerId id : PowerId.of(PowerId.Side.WEAPON)) {
                Strikes on = new Strikes(h, p, id, after);
                String what = kind.key + " with " + id;
                ItemStack s = weapon(kind, id.bossPath);
                if (kind == WeaponKind.CROSSBOW) ShotTestKit.enchant(h, s, Enchantments.PIERCING, 4);
                float full = plain(kind);
                double speed = kind == WeaponKind.BOW ? 3 : 3.15;

                AbstractArrow a = ShotTestKit.shoot(h, p, s);
                GearScoreTests.near(h, speed * (id == PowerId.ENDER_COLOSSUS_WEAPON ? 1 + PowerValues.COLOSSUS_ARROW_SPEED : 1), a.getDeltaMovement().length(), 0.1, what + ": its speed");
                on.check(a, full, true, true, what + ", the main target");
                if (kind == WeaponKind.CROSSBOW) {
                    h.assertFalse(a.isRemoved(), what + ": it flies on");
                    on.check(a, full, true, false, what + ", the next one");
                }
                a.discard();
                float half = (float) Math.floor(full * RangedValues.VOLLEY + 0.5);
                on.check(extra(ShotTestKit.shoot(h, p, s.copy())), half, true, false, what + ", an extra arrow");

                BuildTestKit.hold(p, weapon(WeaponKind.SWORD, id.bossPath));
                a = offHand(h, p, s.copy());
                GearScoreTests.near(h, speed, a.getDeltaMovement().length(), 0.1, what + ", from the off hand: its speed");
                on.check(a, full, false, false, what + ", from the off hand");
            }
        } catch (RuntimeException | Error e) {
            ShotTestKit.done(h, p);
            throw e;
        }
        h.runAfterDelay(3, () -> {
            try {
                after.forEach(Runnable::run);
            } finally {
                ShotTestKit.done(h, p);
            }
            h.succeed();
        });
    }

    /**
     * The bow's sockets act on its arrow after its shooter switched to a sword; the sword's perks and sockets never do, on
     * neither the hit nor the kill. A punch with the bow has none of the bow's.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BUILD)
    public static void theBowsBuildNotTheSwords(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity target = ShotTestKit.dummy(h, AT);
        int[] kills = {0};
        SocketPower counts = new SocketPower() {
            @Override
            public void kill(ServerPlayer by, LivingEntity victim, int n) {
                kills[0] += n;
            }
        };
        ItemStack sword = BuildTestKit.sockets(BuildTestKit.piece(RangedItemTests.item(SetId.TITAN, WeaponKind.SWORD), 5, PerkId.EDGE, PerkId.BLEED, PerkId.EXECUTION, PerkId.SOUL_HARVEST),
                "sun_herald", "magma_titan", "void_sovereign");
        try {
            for (WeaponKind kind : RANGED) {
                AbstractArrow a = ShotTestKit.shoot(h, p, weapon(kind, "first_ascendant", "first_ascendant", "frost_titan"));
                BuildTestKit.hold(p, sword);
                p.setHealth(10);
                GearScoreTests.near(h, plain(kind) * (1 + 2 * PowerValues.ASCENDANT_DAMAGE), loses(a, target, 200), 1e-3, kind.key + ": its own sockets, not the sword's");
                h.assertTrue(target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && !target.isOnFire(), kind.key + ": its Frost, not the sword's fire");
                CoreTests.eq(h, 10f, p.getHealth(), kind.key + ": the sword heals nobody");
                CoreTests.eq(h, 1, target.getActiveEffects().size(), kind.key + ": no wound of the sword's either");
                target.removeAllEffects();
                a = ShotTestKit.shoot(h, p, weapon(kind));
                BuildTestKit.hold(p, sword);
                GearScoreTests.near(h, plain(kind), loses(a, target, 200), 1e-3, kind.key + " without sockets: nothing");
                h.assertTrue(target.getActiveEffects().isEmpty() && !target.isOnFire(), kind.key + " without sockets: nothing on the target");
                BuildTestKit.hold(p, weapon(kind, "first_ascendant", "void_sovereign", "frost_titan"));
                target.invulnerableTime = 0;
                target.setHealth(200);
                BuildTestKit.meleeHit(p, target, 4);
                h.assertTrue(target.getHealth() == 196 && p.getHealth() == 10 && target.getActiveEffects().isEmpty(), "a punch with the " + kind.key + ": nothing of its sockets");

                for (boolean off : new boolean[]{false, true}) {
                    AbstractArrow kill = off ? offHand(h, p, weapon(kind, "frost_titan", "frost_titan")) : ShotTestKit.shoot(h, p, weapon(kind, "frost_titan", "frost_titan"));
                    BuildTestKit.hold(p, sword);
                    LivingEntity weak = h.spawnWithNoFreeWill(EntityType.HUSK, BEHIND);
                    p.setHealth(10);
                    kills[0] = 0;
                    BuildTestKit.withPower(PowerId.FROST_TITAN_WEAPON, counts, () -> loses(kill, weak, 1));
                    h.assertTrue(weak.isDeadOrDying(), kind.key + ": it kills");
                    CoreTests.eq(h, 10f, p.getHealth(), kind.key + ": the sword harvests no soul of the arrow's kill");
                    CoreTests.eq(h, off ? 0 : 2, kills[0], kind.key + (off ? ", from the off hand: no part of it hears of the kill" : ": its own sockets hear of the kill"));
                    weak.discard();
                }
            }
            BuildTestKit.hold(p, sword);
            LivingEntity weak = h.spawnWithNoFreeWill(EntityType.HUSK, BEHIND);
            weak.setHealth(1);
            p.setHealth(10);
            SideHits.hit(p, weak, 5);
            CoreTests.eq(h, 10 + PerkValues.SOUL_HARVEST, p.getHealth(), "a side hit's kill is the held sword's, as before");
        } finally {
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ the armour's perks

    /**
     * The worn armour's perks on arrows. Titan Heart, Weak Spot, Battle Lust and Bloodrush count on every arrow, one from the
     * off hand too, and an arrow's kill feeds the latter two. Focus counts the main hits of shots, whichever hand holds the
     * bow, whose own sockets sleep in the off hand all the same; an extra arrow neither counts nor takes its bonus. Headhunter
     * never acts (an arrow is no critical hit), nor Lifesteal, which is a share of melee damage.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BUILD)
    public static void theArmoursPerksOnArrows(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity target = ShotTestKit.dummy(h, AT), other = ShotTestKit.dummy(h, new Vec3(3.5, 2, 5.5));
        try {
            for (WeaponKind kind : RANGED) {
                float full = plain(kind);
                p.setHealth(p.getMaxHealth());
                BuildTestKit.wear(p, BuildTestKit.piece(Empire.CHESTPLATE.get(), 5, PerkId.TITAN_HEART));
                for (boolean off : new boolean[]{false, true}) {
                    AbstractArrow a = off ? offHand(h, p, weapon(kind, "first_ascendant")) : ShotTestKit.shoot(h, p, weapon(kind));
                    GearScoreTests.near(h, full * (1 + PerkValues.TITAN_HEART), loses(a, target, 1000), 1e-3, kind.key + ": Titan Heart" + (off ? " from the off hand, whose socket sleeps" : ""));
                }
                p.setHealth(10);
                GearScoreTests.near(h, full, loses(ShotTestKit.shoot(h, p, weapon(kind)), target, 1000), 1e-3, kind.key + ": Titan Heart at half health");

                BuildTestKit.wear(p, BuildTestKit.piece(Empire.CHESTPLATE.get(), 3, PerkId.LIFESTEAL));
                loses(ShotTestKit.shoot(h, p, weapon(kind)), target, 1000);
                CoreTests.eq(h, 10f, p.getHealth(), kind.key + ": Lifesteal is the melee's");
                float lost = loses(ShotTestKit.shoot(h, p, weapon(kind, "void_sovereign")), target, 1000);
                GearScoreTests.near(h, 10 + lost * PowerValues.VOID_LIFESTEAL, p.getHealth(), 1e-3, kind.key + ": beside it the Void Sovereign heals its own share alone");
                LivingEntity weak = h.spawnWithNoFreeWill(EntityType.HUSK, BEHIND);
                p.setHealth(10);
                loses(ShotTestKit.shoot(h, p, weapon(kind, three("void_sovereign"))), weak, 5);
                h.assertTrue(weak.isDeadOrDying(), kind.key + ": it kills");
                GearScoreTests.near(h, 10 + 5 * 3 * PowerValues.VOID_LIFESTEAL, p.getHealth(), 1e-3, kind.key + ": a share of the health it had, never of the overkill");
                weak.discard();

                BuildTestKit.wear(p, BuildTestKit.piece(Empire.CHESTPLATE.get(), 2, PerkId.BATTLE_LUST));
                kill(h, p, kind);
                GearScoreTests.near(h, full * (1 + PerkValues.BATTLE_LUST), loses(ShotTestKit.shoot(h, p, weapon(kind)), target, 1000), 1e-3, kind.key + ": Battle Lust after an arrow's kill");
                Build.forget(p.getUUID());
                BuildTestKit.wear(p, BuildTestKit.piece(Empire.CHESTPLATE.get(), 4, PerkId.BLOODRUSH));
                for (int i = 0; i < 2; i++) kill(h, p, kind);
                GearScoreTests.near(h, full * (1 + 2 * PerkValues.BLOODRUSH), loses(ShotTestKit.shoot(h, p, weapon(kind)), target, 1000), 1e-3, kind.key + ": Bloodrush after two");
                Build.forget(p.getUUID());
                p.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);

                BuildTestKit.wear(p, BuildTestKit.piece(Empire.HELMET.get(), 4, PerkId.HEADHUNTER, PerkId.WEAK_SPOT));
                BuildTestKit.crit(p, target);
                GearScoreTests.near(h, full, loses(ShotTestKit.shoot(h, p, weapon(kind)), target, 1000), 1e-3, kind.key + ": Headhunter never, not even with a crit on the same target in this tick");
                GearScoreTests.near(h, full * (1 + PerkValues.WEAK_SPOT), loses(ShotTestKit.shoot(h, p, weapon(kind)), target, 200), 1e-3, kind.key + ": Weak Spot");

                BuildTestKit.wear(p, BuildTestKit.piece(Empire.HELMET.get(), 5, PerkId.FOCUS));
                BuildTestKit.apply(p);
                for (int i = 1; i <= 5; i++) {
                    float want = full * (i == PerkValues.FOCUS_EVERY ? 1 + PerkValues.FOCUS : 1);
                    GearScoreTests.near(h, Math.floor(full * RangedValues.VOLLEY + 0.5), loses(extra(ShotTestKit.shoot(h, p, weapon(kind))), i == 2 ? other : target, 1000), 1e-3, kind.key + ": Focus, an extra arrow before hit " + i);
                    GearScoreTests.near(h, want, loses(ShotTestKit.shoot(h, p, weapon(kind)), target, 1000), 1e-3, kind.key + ": Focus, hit " + i);
                }
                p.setHealth(10);
                for (int i = 1; i <= 5; i++) {
                    float want = full * (i == PerkValues.FOCUS_EVERY ? 1 + PerkValues.FOCUS : 1);
                    GearScoreTests.near(h, want, loses(offHand(h, p, weapon(kind, "first_ascendant", "void_sovereign", "frost_titan")), target, 1000), 1e-3, kind.key + ": Focus, hit " + i + " from the off hand");
                    h.assertTrue(p.getHealth() == 10 && !target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), kind.key + ": nothing of the off-hand weapon's own sockets on hit " + i);
                }
                Build.forget(p.getUUID());
                p.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            }
        } finally {
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    private static void kill(GameTestHelper h, ServerPlayer p, WeaponKind kind) {
        LivingEntity weak = h.spawnWithNoFreeWill(EntityType.HUSK, BEHIND);
        loses(ShotTestKit.shoot(h, p, weapon(kind)), weak, 1);
        h.assertTrue(weak.isDeadOrDying(), "the arrow kills");
        weak.discard();
    }

    // ------------------------------------------------------------------ the Ender Colossus

    /**
     * The Ender Colossus in a bow or crossbow: every arrow of the shot leaves 10 % faster a copy (three: 30 %), with the damage it
     * had; the weapon itself gets no reach, nor does anything on it say so, one saved and read again neither. A sword's reach
     * stays, and so does the speed of an arrow from the off hand or of a vanilla bow's.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BUILD)
    public static void colossusArrowsFlyFaster(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity target = ShotTestKit.dummy(h, AT);
        try {
            for (WeaponKind kind : RANGED) for (int n = 0; n <= 3; n++) {
                ItemStack s = weapon(kind, Collections.nCopies(n, "ender_colossus").toArray(String[]::new));
                ShotTestKit.enchant(h, s, Enchantments.MULTISHOT, 1); // a bow has as many arrows from it as a crossbow
                List<AbstractArrow> arrows = ShotTestKit.shoot(h, p, s, InteractionHand.MAIN_HAND, 40, new ItemStack(Items.ARROW));
                CoreTests.eq(h, 3, arrows.size(), kind.key + ": the shot's arrows");
                for (AbstractArrow a : arrows) {
                    double speed = (kind == WeaponKind.BOW ? 3 : 3.15) * (1 + 0.1 * n);
                    GearScoreTests.near(h, speed, a.getDeltaMovement().length(), 0.1, kind.key + ", " + n + " copies: the speed of each");
                    CoreTests.eq(h, plain(kind), ShotTestKit.damage(a, target), kind.key + ", " + n + " copies: the damage at that speed");
                }
                ItemStack read = ItemStack.parseOptional(h.getLevel().registryAccess(), (net.minecraft.nbt.CompoundTag) s.save(h.getLevel().registryAccess()));
                for (ItemStack each : List.of(s, read)) {
                    CoreTests.eq(h, n, Sockets.of(each).size(), kind.key + ": its splitters");
                    CoreTests.eq(h, 0.0, reach(each), kind.key + ", " + n + " copies: no reach");
                    h.assertTrue(each.getComponentsPatch().get(DataComponents.ATTRIBUTE_MODIFIERS) == null, kind.key + ": nor a modifier written on the item");
                }
                CoreTests.eq(h, p.getAttributeBaseValue(Attributes.ENTITY_INTERACTION_RANGE), p.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE), kind.key + ": its holder reaches no farther");
            }
            GearScoreTests.near(h, 3, offHand(h, p, weapon(WeaponKind.BOW, three("ender_colossus"))).getDeltaMovement().length(), 0.1, "from the off hand");
            BuildTestKit.hold(p, weapon(WeaponKind.SWORD, three("ender_colossus")));
            CoreTests.eq(h, 3 * PowerValues.COLOSSUS_REACH, reach(p.getMainHandItem()), "the sword's reach");
            GearScoreTests.near(h, 3, offHand(h, p, weapon(WeaponKind.BOW)).getDeltaMovement().length(), 0.1, "a sword's splitters in the main hand");
        } finally {
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /** What the item adds to its holder's attack reach in the main hand. */
    private static double reach(ItemStack s) {
        double[] sum = {0};
        s.forEachModifier(EquipmentSlot.MAINHAND, (attribute, m) -> {
            if (attribute.is(Attributes.ENTITY_INTERACTION_RANGE)) sum[0] += m.amount();
        });
        return sum[0];
    }

    // ------------------------------------------------------------------ Tide

    /**
     * A bolt that pierces one part of the Ender Dragon and hits another has one main hit on it: what the parts do on a hit, and
     * their healing, once. Both hits deal what they did; a creature behind it is no main target either.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BUILD)
    public static void oneMainHitOnTheDragon(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity behind = ShotTestKit.dummy(h, new Vec3(3.5, 2, 9.5));
        EnderDragon dragon = EntityType.ENDER_DRAGON.create(h.getLevel());
        Vec3 up = h.absoluteVec(new Vec3(7.5, 60, 7.5));
        dragon.moveTo(up.x, up.y, up.z, 0, 0);
        dragon.setNoAi(true);
        h.getLevel().addFreshEntity(dragon);
        int[] hits = {0};
        SocketPower counts = new SocketPower() {
            @Override
            public void afterHit(ServerPlayer by, LivingEntity struck, LivingDamageEvent.Post e, Hit hit, int n) {
                hits[0]++;
            }
        };
        try {
            EnderDragonPart body = null, head = null;
            for (EnderDragonPart part : dragon.getSubEntities()) {
                part.setPos(up.x, up.y + 20, up.z);
                if (part.name.equals("body")) body = part;
                if (part.name.equals("head")) head = part;
            }
            EnderDragonPart first = body, second = head;
            first.setPos(h.absoluteVec(AT));
            second.setPos(h.absoluteVec(new Vec3(7.5, 2, 13)));
            AbstractArrow a = ShotTestKit.shoot(h, p, ShotTestKit.enchant(h, weapon(WeaponKind.CROSSBOW, "frost_titan", "void_sovereign"), Enchantments.PIERCING, 4));
            float full = plain(WeaponKind.CROSSBOW), health = dragon.getHealth(), onBody = full / 4 + 1;
            p.setHealth(5);
            BuildTestKit.withPower(PowerId.FROST_TITAN_WEAPON, counts, () -> {
                ShotTestKit.hit(a, first, FLIES);
                GearScoreTests.near(h, onBody, health - dragon.getHealth(), 1e-3, "a quarter and 1 on the body");
                CoreTests.eq(h, 1, hits[0], "its main hit");
                float healed = p.getHealth();
                GearScoreTests.near(h, 5 + onBody * PowerValues.VOID_LIFESTEAL, healed, 1e-3, "which heals");
                ShotTestKit.hit(a, second, FLIES);
                GearScoreTests.near(h, full, health - dragon.getHealth(), 1e-3, "the head makes it the whole");
                CoreTests.eq(h, 1, hits[0], "but no second main hit");
                CoreTests.eq(h, healed, p.getHealth(), "and no second healing");
                h.assertFalse(a.isRemoved(), "the bolt flies on");
                CoreTests.eq(h, full, ShotTestKit.damage(a, behind, FLIES), "whom it meets next");
                CoreTests.eq(h, 1, hits[0], "no main target");
            });
        } finally {
            dragon.discard();
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /**
     * A hit that did nothing is no main hit, whether the bolt pierces or not: an Enderman that steps aside, and a part of the
     * Ender Dragon in the hurt cooldown of the bolt before. The next one it hurts is its main target, and the only one.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BUILD)
    public static void aHitThatDidNothingIsNoMainHit(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity next = ShotTestKit.dummy(h, AT), last = ShotTestKit.dummy(h, new Vec3(3.5, 2, 9.5));
        List<Entity> gone = new ArrayList<>(List.of(next, last));
        EnderDragon dragon = EntityType.ENDER_DRAGON.create(h.getLevel());
        gone.add(dragon);
        Vec3 up = h.absoluteVec(new Vec3(7.5, 60, 7.5));
        dragon.moveTo(up.x, up.y, up.z, 0, 0);
        dragon.setNoAi(true);
        h.getLevel().addFreshEntity(dragon);
        int[] hits = {0};
        SocketPower counts = new SocketPower() {
            @Override
            public void afterHit(ServerPlayer by, LivingEntity struck, LivingDamageEvent.Post e, Hit hit, int n) {
                hits[0]++;
            }
        };
        float full = plain(WeaponKind.CROSSBOW);
        try {
            BuildTestKit.withPower(PowerId.FROST_TITAN_WEAPON, counts, () -> {
                for (int piercing : new int[]{0, 3}) {
                    hits[0] = 0;
                    ItemStack s = weapon(WeaponKind.CROSSBOW, "frost_titan");
                    if (piercing > 0) ShotTestKit.enchant(h, s, Enchantments.PIERCING, piercing);
                    AbstractArrow a = ShotTestKit.shoot(h, p, s);
                    LivingEntity aside = h.spawnWithNoFreeWill(EntityType.ENDERMAN, new Vec3(11.5, 2, 5.5));
                    gone.add(aside);
                    CoreTests.eq(h, 0f, ShotTestKit.damage(a, aside, FLIES), "an Enderman steps aside");
                    CoreTests.eq(h, 0, hits[0], "no main hit");
                    CoreTests.eq(h, full, ShotTestKit.damage(a, next, FLIES), "whom the bolt with Piercing " + piercing + " meets next");
                    CoreTests.eq(h, 1, hits[0], "with Piercing " + piercing + " it is the main target");
                    if (piercing > 0) {
                        CoreTests.eq(h, full, ShotTestKit.damage(a, last, FLIES), "and the one after it");
                        CoreTests.eq(h, 1, hits[0], "is none");
                    }
                    aside.discard();
                }

                EnderDragonPart body = null, head = null;
                for (EnderDragonPart part : dragon.getSubEntities()) {
                    part.setPos(up.x, up.y + 20, up.z);
                    if (part.name.equals("body")) body = part;
                    if (part.name.equals("head")) head = part;
                }
                body.setPos(h.absoluteVec(AT));
                head.setPos(h.absoluteVec(new Vec3(7.5, 2, 13)));
                AbstractArrow before = ShotTestKit.shoot(h, p, weapon(WeaponKind.CROSSBOW)),
                        a = ShotTestKit.shoot(h, p, ShotTestKit.enchant(h, weapon(WeaponKind.CROSSBOW, "frost_titan"), Enchantments.PIERCING, 4));
                ShotTestKit.hit(before, body, FLIES);
                hits[0] = 0;
                float health = dragon.getHealth();
                ShotTestKit.hit(a, body, FLIES);
                CoreTests.eq(h, List.of(health, 0f), List.of(dragon.getHealth(), (float) hits[0]), "the dragon's body in the cooldown of the bolt before: nothing");
                ShotTestKit.hit(a, head, FLIES);
                h.assertTrue(dragon.getHealth() < health - full / 2, "its head: the bolt's damage");
                CoreTests.eq(h, 1, hits[0], "the main hit");
                CoreTests.eq(h, full, ShotTestKit.damage(a, last, FLIES), "whom it meets next");
                CoreTests.eq(h, 1, hits[0], "is no main target");
            });
        } finally {
            gone.forEach(Entity::discard);
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /** A husk that stands still, takes a knockback and keeps its speed. */
    private static Husk standing(GameTestHelper h, Vec3 at) {
        Husk k = ShotTestKit.dummy(h.spawnWithNoFreeWill(EntityType.HUSK, at));
        k.setNoAi(true);
        k.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0);
        return k;
    }

    /**
     * Tide on a creature: the tick after the hit, 0.3 a copy on top of the arrow's knockback, away from where the shooter
     * stands at the hit (here beside the target, not where the arrow came from).
     */
    @GameTest(template = CoreTests.FLOOR, batch = BUILD)
    public static void tidePushesAwayFromTheShooter(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        Husk pushed = standing(h, new Vec3(5.5, 2, 5.5)), plain = standing(h, new Vec3(10.5, 2, 5.5));
        try {
            AbstractArrow a = ShotTestKit.shoot(h, p, weapon(WeaponKind.BOW, "tide_titan", "tide_titan")), b = ShotTestKit.shoot(h, p, weapon(WeaponKind.BOW));
            Vec3 beside = pushed.position().subtract(3, 0, 0);
            p.moveTo(beside.x, beside.y, beside.z, 0, 0);
            ShotTestKit.hit(a, pushed, FLIES);
            ShotTestKit.hit(b, plain, FLIES);
            GearScoreTests.near(h, 0.4, plain.getDeltaMovement().z, 1e-3, "an arrow's knockback");
            GearScoreTests.near(h, 0, pushed.getDeltaMovement().distanceTo(plain.getDeltaMovement()), 1e-9, "inside the hit: the knockback alone");
        } catch (RuntimeException | Error e) {
            ShotTestKit.done(h, p);
            throw e;
        }
        h.runAfterDelay(3, () -> {
            try {
                Vec3 more = pushed.getDeltaMovement().subtract(plain.getDeltaMovement());
                h.assertTrue(more.x > 0.55 && more.x < 0.61, "two copies: 0.6 away from the shooter: " + more);
                GearScoreTests.near(h, 0, more.z, 1e-9, "and nothing along the arrow's flight");
            } finally {
                ShotTestKit.done(h, p);
            }
            h.succeed();
        });
    }

    /** The velocity the arrow's hit leaves on a player who stood still at {@code at}, and its knockbacks. */
    private static Vec3 thrown(GameTestHelper h, ServerPlayer p, ServerPlayer struck, Vec3 at, ItemStack weapon) {
        AbstractArrow a = ShotTestKit.shoot(h, p, weapon);
        WeaponPowerTests.ready(h, struck, at);
        int[] knocks = {0};
        Consumer<LivingKnockBackEvent> counts = e -> {
            if (e.getEntity() == struck) knocks[0]++;
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, LivingKnockBackEvent.class, counts);
        try {
            ShotTestKit.withPvp(h, () -> ShotTestKit.hit(a, struck, FLIES));
        } finally {
            NeoForge.EVENT_BUS.unregister(counts);
        }
        h.assertTrue(struck.getHealth() < 100, "the arrow lands");
        CoreTests.eq(h, 1, knocks[0], "one knockback");
        return struck.getDeltaMovement();
    }

    private static final Vec3 STANDS = new Vec3(7.5, 2, 4.5);

    /**
     * Tide on a player: in the arrow's own knockback, once, 0.3 a copy as the sword's; no push after it. An arrow has one
     * knockback, so what its shooter does to the target in the same tick takes nothing out of it again, and a hit
     * inside the hurt cooldown, which has none, leaves nothing to a later one. At a ledge it is the plain knockback; with Punch
     * the throw that comes right after counts to where the target lands.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BUILD)
    public static void tideJoinsTheArrowsKnockbackOnAPlayer(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h), struck = Bosses2Tests.survivalPlayer(h, STANDS);
        Bosses2Tests.hurtable(struck);
        Vec3 left;
        try {
            for (WeaponKind kind : RANGED) for (int n = 0; n <= 3; n++) {
                Vec3 v = thrown(h, p, struck, STANDS, weapon(kind, Collections.nCopies(n, "tide_titan").toArray(String[]::new)));
                GearScoreTests.near(h, 0.4 + 0.3 * n, v.z, 1e-3, kind.key + ", " + n + " copies: along the arrow's flight");
                GearScoreTests.near(h, 0, v.x, 1e-3, kind.key + ": straight");
            }
            thrown(h, p, struck, STANDS, weapon(WeaponKind.BOW, three("tide_titan")));
            struck.knockback(0.5, 0, -1);
            GearScoreTests.near(h, 1.3 / 2 + 0.5, struck.getDeltaMovement().z, 1e-3, "another knockback by the same player in this tick: vanilla's half, the push not a second time");

            AbstractArrow late = ShotTestKit.shoot(h, p, weapon(WeaponKind.BOW, three("tide_titan")));
            WeaponPowerTests.ready(h, struck, STANDS);
            struck.hurt(h.getLevel().damageSources().generic(), 1);
            struck.setDeltaMovement(Vec3.ZERO);
            ShotTestKit.withPvp(h, () -> ShotTestKit.hit(late, struck, FLIES));
            CoreTests.eq(h, Vec3.ZERO, struck.getDeltaMovement(), "inside the hurt cooldown: no knockback");
            struck.knockback(0.5, 0, -1);
            GearScoreTests.near(h, 0.5, struck.getDeltaMovement().z, 1e-3, "nor is anything left for the next one by the same player");

            // 7 up: under the test's barrier roof, the floor too far below to land on
            for (int z = 0; z <= 6; z++) h.setBlock(new BlockPos(7, 6, z), Blocks.STONE);
            Vec3 ledge = new Vec3(7.5, 7, 6.4);
            Vec3 bare = thrown(h, p, struck, ledge, weapon(WeaponKind.BOW)), tide = thrown(h, p, struck, ledge, weapon(WeaponKind.BOW, three("tide_titan")));
            CoreTests.eq(h, bare, tide, "at a ledge: the plain knockback");
            // where the knockback with one share of the push still stops on the stone, but not with Punch's throw after it
            Vec3 near = new Vec3(7.5, 7, 2.5);
            ItemStack punch = ShotTestKit.enchant(h, weapon(WeaponKind.BOW), Enchantments.PUNCH, 1), both = ShotTestKit.enchant(h, weapon(WeaponKind.BOW, three("tide_titan")), Enchantments.PUNCH, 1);
            h.assertTrue(thrown(h, p, struck, near, weapon(WeaponKind.BOW, "tide_titan")).z > 0.45, "4.5 blocks before the edge a push is safe");
            CoreTests.eq(h, thrown(h, p, struck, near, punch), thrown(h, p, struck, near, both), "but none with Punch, whose own throw goes farther");
            left = thrown(h, p, struck, STANDS, weapon(WeaponKind.BOW, three("tide_titan")));
        } catch (RuntimeException | Error e) {
            ShotTestKit.done(h, p, struck);
            throw e;
        } finally {
            for (int z = 0; z <= 6; z++) h.setBlock(new BlockPos(7, 6, z), Blocks.AIR);
        }
        List<Vec3> later = new ArrayList<>();
        for (int i = 1; i <= 2; i++) h.runAfterDelay(i, () -> later.add(struck.getDeltaMovement()));
        h.runAfterDelay(3, () -> {
            try {
                h.assertTrue(later.stream().allMatch(v -> v.z <= left.z + 1e-6), "no push after the knockback: " + left + ", then " + later);
            } finally {
                ShotTestKit.done(h, p, struck);
            }
            h.succeed();
        });
    }

    /** How far a player on even ground is thrown by this velocity: vanilla's travel, with the ground's friction and in the air. */
    static double flight(Vec3 v) {
        double way = 0, y = 0, speed = v.horizontalDistance(), up = v.y;
        boolean ground = true;
        for (int t = 0; t < 200 && (speed > 1e-3 || y > 0); t++) {
            way += speed;
            y += up;
            double drag = ground ? 0.546 : 0.91;
            ground = y <= 0;
            if (ground) {
                y = 0;
                up = 0;
            }
            speed *= drag;
            up = (up - 0.08) * 0.98;
        }
        return way;
    }

    /**
     * Punch and Tide together throw a player no farther than Knockback of the same level and Tide do on a sword, whatever the
     * level and the copies; more copies never less. Punch alone stays vanilla's. Both velocities are measured, the distances
     * follow from them; one real flight says the calculation is right.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BUILD, timeoutTicks = 80)
    public static void punchAndTideThrowNoFartherThanASword(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h), struck = Bosses2Tests.survivalPlayer(h, STANDS);
        Bosses2Tests.hurtable(struck);
        Husk flies = h.spawn(EntityType.HUSK, new BlockPos(2, 2, 2));
        flies.goalSelector.removeAllGoals(g -> true);
        flies.targetSelector.removeAllGoals(g -> true);
        Vec3 from = h.absoluteVec(new Vec3(2.5, 2, 2.5)), sample;
        List<String> report = new ArrayList<>();
        try {
            for (int level = 1; level <= 2; level++) {
                Vec3 alone = thrown(h, p, struck, STANDS, ShotTestKit.enchant(h, weapon(WeaponKind.BOW), Enchantments.PUNCH, level));
                GearScoreTests.near(h, 0.4 + 0.6 * level, alone.z, 1e-3, "Punch " + level + " alone: vanilla's");
                double before = flight(alone);
                report.add(String.format(java.util.Locale.ROOT, "Punch %d alone: %.3f/%.3f = %.2f blocks", level, alone.z, alone.y, before));
                for (int n = 1; n <= 3; n++) {
                    String[] tide = Collections.nCopies(n, "tide_titan").toArray(String[]::new);
                    WeaponPowerTests.duel(h, p, struck, STANDS, ShotTestKit.enchant(h, weapon(WeaponKind.SWORD, tide), Enchantments.KNOCKBACK, level));
                    Vec3 sword = WeaponPowerTests.motions(struck).get(0);
                    Vec3 arrow = thrown(h, p, struck, STANDS, ShotTestKit.enchant(h, weapon(WeaponKind.BOW, tide), Enchantments.PUNCH, level));
                    double bySword = flight(sword), byArrow = flight(arrow);
                    report.add(String.format(java.util.Locale.ROOT, "level %d, %d copies: sword %.3f/%.3f = %.2f blocks, arrow %.3f/%.3f = %.2f blocks", level, n,
                            sword.horizontalDistance(), sword.y, bySword, arrow.z, arrow.y, byArrow));
                    h.assertTrue(byArrow <= Math.max(bySword, flight(alone)) + 1e-6, "no farther than the sword, or Punch alone: " + report);
                    h.assertTrue(byArrow >= before - 1e-6, "no less than with fewer copies: " + report);
                    before = byArrow;
                }
                h.assertTrue(before > flight(alone) + 1, "three copies are felt beside Punch: " + report);
            }
            com.mojang.logging.LogUtils.getLogger().info("Punch and Tide on a player: {}", report);
            sample = new Vec3(0, 0.38, 1.0);
            flies.moveTo(from.x, from.y, from.z);
            flies.setOnGround(true);
            flies.setDeltaMovement(sample);
        } catch (RuntimeException | Error e) {
            ShotTestKit.done(h, p, struck);
            throw e;
        }
        h.runAfterDelay(50, () -> {
            try {
                GearScoreTests.near(h, flight(sample), flies.getZ() - from.z, 0.35, "a real flight against the calculated one");
            } finally {
                flies.discard();
                ShotTestKit.done(h, p, struck);
            }
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ what a power hurts

    private static int gained(ItemStack s) {
        return Stages.resonance(s);
    }

    /**
     * What a part of the bow's build hurts because of an arrow's hit or kill is no shot and no hit of the build's: no part
     * answers to it. Its kill feeds the bow the arrow came from, in the hit and when it comes later (Storm's bolt), not the
     * sword held by then. What the held sword's build hurts after a kill that is no arrow's own (an arc's) feeds the sword.
     * And another player's kill in between is that player's.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BUILD)
    public static void whatAnArrowsBuildKillsFeedsTheBow(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h), q = Bosses2Tests.survivalPlayer(h, new Vec3(1.5, 2, 1.5));
        ItemStack bow = titan(WeaponKind.BOW, Element.FROST, 4, "frost_titan", "storm_titan"), sword = titan(WeaponKind.SWORD, Element.FROST, 4, "magma_titan");
        ItemStack blade = titan(WeaponKind.SWORD, Element.FROST, 4);
        LivingEntity target = ShotTestKit.dummy(h, AT);
        List<LivingEntity> weak = new ArrayList<>();
        for (int i = 0; i < 6; i++) weak.add(h.spawnWithNoFreeWill(EntityType.HUSK, new Vec3(1.5 + 2 * i, 2, 12.5)));
        for (LivingEntity k : weak) k.setHealth(1);
        int[] hits = {0};
        List<DamageSource> dealt = new ArrayList<>();
        Consumer<LivingIncomingDamageEvent> sees = e -> {
            if (weak.contains(e.getEntity())) dealt.add(e.getSource());
        };
        SocketPower onHit = new SocketPower() {
            @Override
            public void afterHit(ServerPlayer by, LivingEntity struck, LivingDamageEvent.Post e, Hit hit, int n) {
                hits[0]++;
                SideHits.hit(by, weak.get(0), 5);
                BuildTestKit.meleeHit(q, weak.get(1), 5);
            }

            @Override
            public void kill(ServerPlayer by, LivingEntity victim, int n) {
                if (victim != weak.get(0) && victim != weak.get(3)) SideHits.hit(by, weak.get(3), 5);
            }
        };
        SocketPower onKill = new SocketPower() {
            @Override
            public void kill(ServerPlayer by, LivingEntity victim, int n) {
                if (victim == weak.get(4)) SideHits.hit(by, weak.get(5), 5);
            }
        };
        NeoForge.EVENT_BUS.addListener(sees);
        Runnable cleanUp = () -> {
            weak.forEach(Entity::discard);
            ShotTestKit.done(h, p, q);
        };
        LivingEntity bolted;
        try {
            BuildTestKit.hold(q, blade);
            AbstractArrow a = ShotTestKit.shoot(h, p, bow), kills = ShotTestKit.shoot(h, p, bow);
            BuildTestKit.hold(p, sword);
            p.getInventory().setItem(20, bow);
            BuildTestKit.withPower(PowerId.FROST_TITAN_WEAPON, onHit, () -> loses(a, target, 1000));
            h.assertTrue(weak.get(0).isDeadOrDying() && weak.get(1).isDeadOrDying(), "both weak ones die");
            CoreTests.eq(h, 1, hits[0], "the side hit is no hit of the build's");
            h.assertTrue(dealt.size() == 2 && SideHits.is(dealt.get(0)) && Shot.of(dealt.get(0)) == null && !Build.own(p, dealt.get(0)), "nor a shot: " + dealt);
            CoreTests.eq(h, List.of(7, 0, 7), List.of(gained(bow), gained(sword), gained(blade)), "the side hit's kill is the bow's, the other player's kill their own");

            LivingEntity shot = weak.get(2);
            BuildTestKit.withPower(PowerId.FROST_TITAN_WEAPON, onHit, () -> loses(kills, shot, 1));
            h.assertTrue(shot.isDeadOrDying() && weak.get(3).isDeadOrDying(), "the arrow kills, and what the bow does on a kill too");
            CoreTests.eq(h, List.of(21, 0), List.of(gained(bow), gained(sword)), "both feed the bow");

            AbstractArrow storm = ShotTestKit.shoot(h, p, titan(WeaponKind.CROSSBOW, Element.STORM, 4));
            ItemStack crossbow = p.getMainHandItem();
            BuildTestKit.hold(p, sword);
            p.getInventory().setItem(21, crossbow);
            Vec3 near = target.position().add(1.5, 0, 0);
            weak.get(4).moveTo(near.x, near.y, near.z);
            WeaponAbilities.alwaysArc = true;
            try {
                BuildTestKit.withPower(PowerId.MAGMA_TITAN_WEAPON, onKill, () -> loses(storm, target, 1000));
            } finally {
                WeaponAbilities.alwaysArc = false;
            }
            h.assertTrue(weak.get(4).isDeadOrDying() && weak.get(5).isDeadOrDying(), "the arc kills, and what the held sword does on that kill too");
            CoreTests.eq(h, List.of(21, 7, 7), List.of(gained(bow), gained(sword), gained(crossbow)), "the arc's kill is the crossbow's, the sword's build's its own");

            AbstractArrow late = ShotTestKit.shoot(h, p, bow);
            BuildTestKit.hold(p, sword);
            p.getInventory().setItem(20, bow);
            bolted = ShotTestKit.dummy(h, new Vec3(12.5, 2, 5.5));
            WeaponPowers.alwaysStorm = true;
            try {
                loses(late, bolted, 1000);
            } finally {
                WeaponPowers.alwaysStorm = false;
            }
            bolted.setHealth(1);
        } catch (RuntimeException | Error e) {
            cleanUp.run();
            throw e;
        } finally {
            NeoForge.EVENT_BUS.unregister(sees);
        }
        h.runAfterDelay(3, () -> {
            try {
                h.assertTrue(bolted.isDeadOrDying(), "Storm's bolt kills after the hit");
                h.assertTrue(gained(bow) > 21 && gained(sword) == 7, "and feeds the bow: " + gained(bow) + ", the sword " + gained(sword));
            } finally {
                cleanUp.run();
            }
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ a shooter who is gone

    /**
     * An arrow that lands after its shooter has gone to another dimension: it deals its whole damage, the shares of its
     * sockets included, and the set's Frost and Magma, which need nobody, act. Nothing acts for the shooter there: no arc, no
     * star and no healing of the set, no power on the hit, no healing, no bolt, nothing on the kill; the kill still feeds the bow.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BUILD)
    public static void nothingActsForAShooterInAnotherWorld(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        ServerLevel here = h.getLevel(), there = here.getServer().getLevel(Level.NETHER);
        LivingEntity target = ShotTestKit.dummy(h, AT), beside = ShotTestKit.dummy(h, new Vec3(9, 2, 5.5));
        int[] kills = {0}, hits = {0};
        SocketPower probe = new SocketPower() {
            @Override
            public void afterHit(ServerPlayer by, LivingEntity struck, LivingDamageEvent.Post e, Hit hit, int n) {
                hits[0]++;
            }

            @Override
            public void kill(ServerPlayer by, LivingEntity victim, int n) {
                kills[0]++;
            }
        };
        float[] left = new float[2];
        LivingEntity[] bolted = new LivingEntity[2];
        try {
            for (int i = 0; i < 2; i++) {
                boolean gone = i == 1;
                String what = gone ? "in another world" : "in this world";
                AbstractArrow storm = ShotTestKit.shoot(h, p, titan(WeaponKind.BOW, Element.STORM, 5, "storm_titan", "void_sovereign", "first_ascendant"));
                AbstractArrow magma = ShotTestKit.shoot(h, p, titan(WeaponKind.BOW, Element.MAGMA, 5, "tide_titan", "nebula_leviathan", "frost_titan"));
                AbstractArrow heals = ShotTestKit.shoot(h, p, ShotTests.weapon(SetId.VOID, WeaponKind.BOW, 5));
                ItemStack bow = titan(WeaponKind.BOW, Element.FROST, 4, "frost_titan");
                AbstractArrow last = ShotTestKit.shoot(h, p, bow);
                bolted[i] = ShotTestKit.dummy(h, new Vec3(3.5 + 2 * i, 2, 9.5));
                LivingEntity struck = bolted[i], weak = h.spawnWithNoFreeWill(EntityType.HUSK, new Vec3(11.5, 2, 9.5));
                beside.setHealth(1000);
                beside.invulnerableTime = 0;
                p.setHealth(10);
                hits[0] = kills[0] = 0;
                int fx = PlayerFx.sentBy(p).size();
                if (gone) p.setServerLevel(there);
                WeaponAbilities.alwaysArc = WeaponPowers.alwaysStorm = true;
                try {
                    float lost = loses(storm, struck, 1000);
                    GearScoreTests.near(h, plain(WeaponKind.BOW) * (1 + PowerValues.ASCENDANT_DAMAGE), lost, 1e-3, what + ": the whole damage");
                    h.assertTrue(gone == (p.getHealth() == 10), what + ": the Void Sovereign's healing: " + p.getHealth());
                    left[i] = struck.getHealth();
                    float health = p.getHealth();
                    loses(heals, target, 1000);
                    h.assertTrue(gone == (p.getHealth() == health), what + ": the Void set's healing: " + p.getHealth());
                    loses(magma, target, 1000);
                    h.assertTrue(target.isOnFire(), what + ": the Magma set's fire");
                    h.assertTrue(gone != target.hasEffect(MobEffects.BLINDNESS) && gone != target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), what + ": the Nebula's and the Frost Titan's power: " + target.getActiveEffects());
                    BuildTestKit.withPower(PowerId.FROST_TITAN_WEAPON, probe, () -> loses(last, weak, 1));
                } finally {
                    WeaponAbilities.alwaysArc = WeaponPowers.alwaysStorm = false;
                    p.setServerLevel(here);
                }
                h.assertTrue(weak.isDeadOrDying(), what + ": the last arrow kills");
                CoreTests.eq(h, List.of(gone ? 0 : 1, gone ? 0 : 1), List.of(hits[0], kills[0]), what + ": what a socket hears of a hit and a kill");
                CoreTests.eq(h, 7, gained(bow), what + ": the kill feeds the bow");
                h.assertTrue(gone == (beside.getHealth() == 1000), what + ": the Storm set's arc");
                h.assertTrue(gone == (PlayerFx.sentBy(p).size() == fx), what + ": something of the player's to see");
                target.removeAllEffects();
                target.clearFire();
                weak.discard();
            }
        } catch (RuntimeException | Error e) {
            ShotTestKit.done(h, p);
            throw e;
        }
        h.runAfterDelay(3, () -> {
            try {
                GearScoreTests.near(h, PowerValues.STORM_DAMAGE, left[0] - bolted[0].getHealth(), 1e-3, "in this world: the Storm Titan's bolt");
                GearScoreTests.near(h, 0, left[1] - bolted[1].getHealth(), 1e-3, "in another: none");
            } finally {
                ShotTestKit.done(h, p);
            }
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the bursts

    private record Struck(LivingEntity who, ItemStack by) {}

    /**
     * A burst (Comet Arrow, Blast Bolt) deals its share of the weapon's own damage, as the axe's Quake: a monster beside the one
     * struck loses exactly that, and nothing that made the hit itself stronger or weaker counts: not the Ascendant set's bonus,
     * not Celestial Bane against the boss that was struck, not Power, not the bolt's three quarters against a player.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BOSS)
    public static void aBurstIsItsShareOfTheWeaponAlone(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h), q = Bosses2Tests.survivalPlayer(h, new Vec3(3.5, 2, 13.5));
        Bosses2Tests.hurtable(q);
        q.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        SentinelConstruct boss = ArmorPerkKit.boss(h, new BlockPos(9, 2, 9));
        LivingEntity one = ShotTestKit.dummy(h, new Vec3(12.5, 2, 13.5)), other = ShotTestKit.dummy(h, new Vec3(1.5, 2, 6.5));
        try {
            ShotTests.ascend(p);
            for (WeaponKind kind : RANGED) {
                boolean bow = kind == WeaponKind.BOW;
                ItemStack plain = ShotTests.weapon(SetId.ASCENDANT, kind, 5);
                Perks.set(plain, bow ? PerkId.COMET_ARROW.stage : PerkId.BLAST_BOLT.stage, bow ? PerkId.COMET_ARROW.option : PerkId.BLAST_BOLT.option);
                ItemStack bane = ShotTestKit.enchant(h, plain.copy(), Enchants.CELESTIAL_BANE, 5), power = ShotTestKit.enchant(h, plain.copy(), Enchantments.POWER, 5);
                float share = bow ? PerkValues.COMET * 26 : PerkValues.BLAST_BOLT * 36;
                for (Struck hit : List.of(new Struck(boss, plain), new Struck(boss, bane), new Struck(one, power), new Struck(q, plain))) {
                    LivingEntity struck = hit.who;
                    if (bow) for (int i = 1; i < PerkValues.COMET_EVERY; i++) ShotTestKit.damage(ShotTestKit.shoot(h, p, hit.by), other, FLIES);
                    LivingEntity beside = ShotTestKit.dummy(h, h.relativeVec(struck.position()).add(-struck.getBbWidth() / 2 - 1, 0, 0));
                    AbstractArrow a = ShotTestKit.shoot(h, p, hit.by);
                    ShotTestKit.withPvp(h, () -> h.assertTrue(loses(a, struck, struck.getMaxHealth()) > 0, kind.key + ": the hit on " + struck.getType()));
                    float lost = beside.getMaxHealth() - beside.getHealth();
                    beside.discard();
                    GearScoreTests.near(h, share, lost, 1e-3, kind.key + ", " + hit.by.getEnchantments() + ", at " + struck.getType() + ": beside it");
                }
            }
        } finally {
            for (Entity e : List.of(one, other, boss)) e.discard();
            ShotTestKit.done(h, p, q);
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ the caps

    /**
     * On a boss an arrow's build is capped as a sword's: +35 % and three Sentinel splitters' 15 % come to +30 %, the Void
     * Sovereign's 6 % to 5 % of what it lost, on a realm seal too. No slow, no push, no blindness, but fire and lightning reach it. A
     * swing that has the Lifesteal perk's 3 % beside the 6 % meets the same 5 %; the arrow has the 6 % alone.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BOSS)
    public static void theCapsOnABoss(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        // a second one for the bolt: after so many hits in one tick the first one's safety net lets hardly any through
        SentinelConstruct boss = h.spawn(Empire.SENTINEL.get(), new BlockPos(8, 2, 9)), bolted = h.spawn(Empire.SENTINEL.get(), new BlockPos(3, 2, 13));
        for (SentinelConstruct each : List.of(boss, bolted)) {
            each.setNoAi(true);
            each.skipIntro();
        }
        RealmSeal seal = Ascendant.REALM_SEAL.get().create(h.getLevel()); // never added to the level
        seal.setHealth(seal.getMaxHealth() * 0.2f); // low enough for Weak Spot
        float[] left = {0};
        try {
            boss.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1024); // no arrow here meets its 8 % cap
            for (Holder a : Holder.values()) boss.getAttribute(a.attribute).setBaseValue(0);
            for (WeaponKind kind : RANGED) {
                p.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
                p.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
                p.setHealth(p.getMaxHealth());
                float bare = loses(ShotTestKit.shoot(h, p, weapon(kind)), boss, 1000);
                h.assertTrue(bare > 1, kind.key + ": the arrow lands: " + bare);
                GearScoreTests.near(h, 1.15, loses(ShotTestKit.shoot(h, p, weapon(kind, three("sentinel_construct"))), boss, 1000) / bare, 2e-3, kind.key + ": a pierce is damage on a boss");
                BuildTestKit.wear(p, BuildTestKit.piece(Empire.HELMET.get(), 4, PerkId.WEAK_SPOT), BuildTestKit.piece(Empire.CHESTPLATE.get(), 5, PerkId.TITAN_HEART));
                GearScoreTests.near(h, 1 + Build.BOSS_PERCENT_CAP, loses(ShotTestKit.shoot(h, p, weapon(kind, three("first_ascendant"))), boss, 250) / bare, 2e-3, kind.key + ": +35 % is +30 %");
                AbstractArrow a = ShotTestKit.shoot(h, p, weapon(kind, three("first_ascendant")));
                ShotTestKit.damage(a, ShotTestKit.dummy(h, new Vec3(2.5, 2, 5.5)), FLIES);
                GearScoreTests.near(h, 1.35, 1 + Build.percent(p, boss, source(p, a)), 1e-5, kind.key + ": the sum itself");
                GearScoreTests.near(h, 1.30, Build.bossFactor(seal, source(p, a)), 1e-5, kind.key + ": a realm seal's");

                BuildTestKit.wear(p, BuildTestKit.piece(Empire.CHESTPLATE.get(), 3, PerkId.LIFESTEAL));
                p.setHealth(5);
                float lost = loses(ShotTestKit.shoot(h, p, weapon(kind, three("void_sovereign"))), boss, 1000);
                GearScoreTests.near(h, 5 + Build.BOSS_LIFESTEAL_CAP * lost, p.getHealth(), 1e-3, kind.key + ": 5 % of what the boss lost");
                p.setHealth(5);
                lost = loses(ShotTestKit.shoot(h, p, weapon(kind, "void_sovereign", "void_sovereign")), boss, 1000);
                GearScoreTests.near(h, 5 + 2 * PowerValues.VOID_LIFESTEAL * lost, p.getHealth(), 1e-3, kind.key + ": 4 % under the cap, without the perk's 3 %");
                BuildTestKit.hold(p, weapon(WeaponKind.SWORD, "void_sovereign", "void_sovereign"));
                p.setHealth(5);
                boss.invulnerableTime = 0;
                float before = boss.getHealth();
                BuildTestKit.meleeHit(p, boss, 40);
                GearScoreTests.near(h, 5 + Build.BOSS_LIFESTEAL_CAP * (before - boss.getHealth()), p.getHealth(), 1e-3, "a swing with both: 7 % is 5 %");
            }
            int waves = waves(p);
            loses(ShotTestKit.shoot(h, p, weapon(WeaponKind.BOW, "frost_titan", "tide_titan", "nebula_leviathan")), boss, 1000);
            h.assertTrue(!boss.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && !boss.hasEffect(MobEffects.BLINDNESS) && waves(p) == waves, "no slow, no blindness, no push");
            WeaponPowers.alwaysStorm = true;
            try {
                loses(ShotTestKit.shoot(h, p, weapon(WeaponKind.BOW, "storm_titan", "magma_titan")), bolted, bolted.getMaxHealth());
            } finally {
                WeaponPowers.alwaysStorm = false;
            }
            h.assertTrue(bolted.isOnFire(), "fire");
            bolted.clearFire();
            left[0] = bolted.getHealth();
        } catch (RuntimeException | Error e) {
            seal.discard();
            ShotTestKit.arrows(h, p).forEach(Entity::discard);
            bolted.discard();
            CoreTests.cleanUp(h, boss, p);
            throw e;
        }
        h.runAfterDelay(2, () -> {
            try {
                h.assertTrue(bolted.getHealth() < left[0], "and lightning reach a boss: " + left[0] + ", then " + bolted.getHealth());
            } finally {
                seal.discard();
                ShotTestKit.arrows(h, p).forEach(Entity::discard);
                bolted.discard();
                CoreTests.cleanUp(h, boss, p);
            }
            h.succeed();
        });
    }

    /** The armour of a boss. */
    private enum Holder {
        ARMOR(Attributes.ARMOR),
        TOUGHNESS(Attributes.ARMOR_TOUGHNESS);

        final net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute;

        Holder(net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute) {
            this.attribute = attribute;
        }
    }

    /**
     * On another player too: +35 % is +30 %, 6 % healing is 5 %. An Ascendant bolt at stage V, the hardest shot there is, takes
     * 19.1 of a player in plain netherite and 6.9 of one with Protection IV on every piece, with the build at its cap 26 and
     * 9.4 (the set's own armour pierce included): what a jump crit of the set's sword takes.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BUILD)
    public static void theCapsOnAPlayer(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h), struck = Bosses2Tests.survivalPlayer(h, STANDS);
        Bosses2Tests.hurtable(struck);
        List<String> report = new ArrayList<>();
        try {
            for (WeaponKind kind : RANGED) {
                BuildTestKit.wear(p, BuildTestKit.piece(Empire.HELMET.get(), 4, PerkId.WEAK_SPOT), BuildTestKit.piece(Empire.CHESTPLATE.get(), 5, PerkId.TITAN_HEART));
                p.setHealth(p.getMaxHealth());
                WeaponPowerTests.ready(h, struck, STANDS);
                AbstractArrow a = ShotTestKit.shoot(h, p, weapon(kind, three("first_ascendant")));
                float dealt = (float) Math.floor(plain(kind) * (kind == WeaponKind.CROSSBOW ? RangedValues.PLAYER_BOLT : 1) + 0.5);
                float[] lost = {0};
                ShotTestKit.withPvp(h, () -> lost[0] = loses(a, struck, 29));
                GearScoreTests.near(h, Math.min(29, dealt * 1.30f), lost[0], 1e-3, kind.key + ": +35 % is +30 % on a player");

                p.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
                p.setHealth(5);
                AbstractArrow heals = ShotTestKit.shoot(h, p, weapon(kind, three("void_sovereign")));
                ShotTestKit.withPvp(h, () -> lost[0] = loses(heals, struck, 100));
                GearScoreTests.near(h, 5 + Build.BOSS_LIFESTEAL_CAP * lost[0], p.getHealth(), 1e-3, kind.key + ": 5 % of what a player lost");
            }
            p.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            BuildTestKit.wear(p, BuildTestKit.piece(Empire.CHESTPLATE.get(), 5, PerkId.BATTLE_LUST, PerkId.TITAN_HEART));
            for (int protection : new int[]{0, 4}) {
                for (String piece : List.of("helmet", "chestplate", "leggings", "boots")) {
                    ItemStack worn = BenchGear.enchanted(h.getLevel(), "minecraft:netherite_" + piece, Enchantments.PROTECTION, 4);
                    if (protection == 0) worn.remove(DataComponents.ENCHANTMENTS);
                    BuildTestKit.wear(struck, worn);
                }
                BuildTestKit.apply(struck);
                float[] lost = new float[2];
                for (int i = 0; i < 2; i++) {
                    p.setHealth(p.getMaxHealth());
                    if (i == 1) kill(h, p, WeaponKind.BOW); // Battle Lust: +15 %
                    ItemStack crossbow = BuildTestKit.sockets(ShotTests.weapon(SetId.ASCENDANT, WeaponKind.CROSSBOW, 5), i == 1 ? three("first_ascendant") : new String[0]);
                    if (i == 0) p.setHealth(5); // no Titan Heart
                    AbstractArrow a = ShotTestKit.shoot(h, p, crossbow);
                    WeaponPowerTests.ready(h, struck, STANDS);
                    int at = i;
                    ShotTestKit.withPvp(h, () -> lost[at] = loses(a, struck, 100));
                    GearScoreTests.near(h, protection == 0 ? i == 0 ? 19.1 : 26 : i == 0 ? 6.9 : 9.4, lost[i], 0.05, "Protection " + protection + (i == 0 ? ", no build" : ", +30 %"));
                    ItemStack sword = BuildTestKit.sockets(ShotTests.weapon(SetId.ASCENDANT, WeaponKind.SWORD, 5), i == 1 ? three("first_ascendant") : new String[0]);
                    BuildTestKit.hold(p, sword);
                    p.setHealth(i == 0 ? 5 : p.getMaxHealth());
                    WeaponPowerTests.ready(h, struck, STANDS);
                    ShotTestKit.withPvp(h, () -> BuildTestKit.meleeHit(p, struck, CelestialWeapon.damage(sword) * 1.5f));
                    GearScoreTests.near(h, 100 - struck.getHealth(), lost[i], 0.01, "as much as a jump crit of the sword");
                }
                Build.forget(p.getUUID());
                report.add(String.format(java.util.Locale.ROOT, "Protection %d: %.2f without a build, %.2f at +30 %%", protection, lost[0], lost[1]));
            }
            com.mojang.logging.LogUtils.getLogger().info("An Ascendant V bolt on a player in netherite: {}", report);
        } finally {
            ShotTestKit.done(h, p, struck);
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ the shot itself

    /**
     * A full shot tells the shooter's build of its own arrow once it is in the world: the armour's parts and the bow's; not a
     * half draw, an extra arrow, an arrow another mod keeps out of the world or, for the weapon's parts, the off hand.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BUILD)
    public static void aFullShotTellsTheBuild(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        List<AbstractArrow> bow = new ArrayList<>(), worn = new ArrayList<>();
        SocketPower onBow = new SocketPower() {
            @Override
            public void shot(ServerPlayer by, AbstractArrow arrow, Shot shot, int n) {
                h.assertTrue(by == p && n == 2 && arrow.isAddedToLevel() && shot.equals(Shot.of(arrow)) && shot.full() && !shot.extra(), "the shot's own arrow, in the world: " + shot);
                bow.add(arrow);
            }
        }, onArmor = new SocketPower() {
            @Override
            public void shot(ServerPlayer by, AbstractArrow arrow, Shot shot, int n) {
                worn.add(arrow);
            }
        };
        try {
            BuildTestKit.wear(p, BuildTestKit.sockets(BuildTestKit.at(Empire.HELMET.get(), 5), "magma_titan"));
            BuildTestKit.withPower(PowerId.FROST_TITAN_WEAPON, onBow, () -> BuildTestKit.withPower(PowerId.MAGMA_TITAN_ARMOR, onArmor, () -> {
                for (WeaponKind kind : RANGED) {
                    ItemStack s = ShotTestKit.enchant(h, weapon(kind, "frost_titan", "frost_titan"), Enchantments.MULTISHOT, 1);
                    AbstractArrow own = ShotTestKit.shoot(h, p, s);
                    CoreTests.eq(h, List.of(own), bow, kind.key + ": the bow's part");
                    CoreTests.eq(h, List.of(own), worn, kind.key + ": the armour's part");
                    bow.clear();
                    worn.clear();
                    own = offHand(h, p, s.copy());
                    CoreTests.eq(h, List.of(), bow, kind.key + " in the off hand: none of its parts");
                    CoreTests.eq(h, List.of(own), worn, kind.key + " in the off hand: the armour's");
                    worn.clear();
                }
                ShotTestKit.shoot(h, p, weapon(WeaponKind.BOW, "frost_titan", "frost_titan"), InteractionHand.MAIN_HAND, 10, new ItemStack(Items.ARROW));
                ShotTestKit.shoot(h, p, new ItemStack(Items.BOW));
                h.assertTrue(bow.isEmpty() && worn.isEmpty(), "a half draw and a vanilla bow: nothing");
                Consumer<EntityJoinLevelEvent> refuses = e -> {
                    if (e.getEntity() instanceof AbstractArrow a && a.getOwner() == p && !Shot.of(a).extra()) e.setCanceled(true);
                };
                NeoForge.EVENT_BUS.addListener(refuses);
                try {
                    ShotTestKit.shoot(h, p, ShotTestKit.enchant(h, weapon(WeaponKind.BOW, "frost_titan", "frost_titan"), Enchantments.MULTISHOT, 1));
                } finally {
                    NeoForge.EVENT_BUS.unregister(refuses);
                }
                h.assertTrue(bow.isEmpty() && worn.isEmpty(), "its own arrow kept out of the world: nothing");
            }));
        } finally {
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ the texts

    private static List<String> keys(Component c) {
        List<String> out = new ArrayList<>();
        if (c.getContents() instanceof TranslatableContents t) {
            out.add(t.getKey());
            for (Object arg : t.getArgs()) if (arg instanceof Component in) out.addAll(keys(in));
        }
        for (Component s : c.getSiblings()) out.addAll(keys(s));
        return out;
    }

    /**
     * A bow's tooltip names its sockets: a line a power, the open ones left empty, the copies past the cap. The Ender
     * Colossus has a text of its own there, beside the reach on its splitter and a sword; every other power says the same on
     * both, and none speaks of a swing.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BUILD)
    public static void aBowsSocketsInItsTooltip(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        try {
            for (WeaponKind kind : RANGED) {
                List<Component> lines = new ArrayList<>();
                BuildTooltip.append(BuildTestKit.sockets(BuildTestKit.at(RangedItemTests.item(SetId.TITAN, kind), 5), "ender_colossus", "frost_titan"), lines);
                CoreTests.eq(h, 4, lines.size(), kind.key + ": the open picks, two powers and an empty socket: " + lines);
                h.assertTrue(keys(lines.remove(0)).contains("tooltip.celestialascent.perk.empty_many"), kind.key + ": the open picks first");
                h.assertTrue(keys(lines.get(0)).contains(PowerId.ENDER_COLOSSUS_WEAPON.rangedLineKey()) && !keys(lines.get(0)).contains(PowerId.ENDER_COLOSSUS_WEAPON.lineKey()), kind.key + ": the arrow's speed: " + lines.get(0));
                h.assertTrue(keys(lines.get(1)).contains(PowerId.FROST_TITAN_WEAPON.lineKey()), kind.key + ": the Frost Titan's: " + lines.get(1));
                h.assertTrue(keys(lines.get(2)).contains("tooltip.celestialascent.socket.empty"), kind.key + ": " + lines.get(2));
                lines.clear();
                BuildTooltip.append(BuildTestKit.at(RangedItemTests.item(SetId.TITAN, kind), 2), lines);
                CoreTests.eq(h, List.of("tooltip.celestialascent.perk.empty"), lines.stream().flatMap(l -> keys(l).stream()).toList(), kind.key + " at stage II: no socket yet, one open pick");
                ItemStack four = weapon(kind, "frost_titan", "frost_titan", "frost_titan");
                BuildTestKit.hold(p, four);
                CoreTests.eq(h, List.of(), BuildTooltip.overCap(p, four), kind.key + ": three copies are none too many");
                four.set(Sockets.SOCKETS.get(), Collections.nCopies(4, BuildTestKit.boss("frost_titan")));
                CoreTests.eq(h, List.of(3), BuildTooltip.overCap(p, four), kind.key + ": a fourth is");
            }
            List<Component> splitter = new ArrayList<>();
            BuildTooltip.splitter(com.celestialascent.boss.ascension.AscensionItems.splitter(BuildTestKit.boss("ender_colossus"), 1), splitter);
            CoreTests.eq(h, 4, splitter.size(), "the Colossus's splitter: armour, weapon, bow: " + splitter);
            CoreTests.eq(h, List.of("tooltip.celestialascent.socket.on_ranged", PowerId.ENDER_COLOSSUS_WEAPON.rangedLineKey()), keys(splitter.get(3)), "its line for a bow");
            for (PowerId id : PowerId.values()) {
                CoreTests.eq(h, id == PowerId.ENDER_COLOSSUS_WEAPON, !id.rangedLineKey().equals(id.lineKey()), id + ": a text of its own on a bow");
            }
            for (String lang : List.of("en_us", "de_de")) {
                Map<String, String> text = GuideTests.langFile(lang);
                for (PowerId id : PowerId.of(PowerId.Side.WEAPON)) {
                    String line = text.getOrDefault(id.rangedLineKey(), "");
                    h.assertFalse(line.isBlank(), lang + " has " + id.rangedLineKey() + " (run runData?)");
                    for (String melee : List.of("melee", "swing", "sweep", "nahkampf", "schwung", "hieb", "schlägst")) {
                        h.assertFalse(line.toLowerCase(java.util.Locale.ROOT).contains(melee), lang + ": true of an arrow too: " + line);
                    }
                }
            }
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }
}
