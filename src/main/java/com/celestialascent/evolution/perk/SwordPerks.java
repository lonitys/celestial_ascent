package com.celestialascent.evolution.perk;

import com.celestialascent.armor.PlayerFx;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.core.Fx2;
import com.celestialascent.evolution.build.Hit;
import com.celestialascent.evolution.build.HitCounter;
import com.celestialascent.evolution.build.SideHits;
import com.celestialascent.weapons.CelestialWeapon;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The sword's perks (spec §3.2, decision E "Sword"). Edge, Keen Edge (on a final crit) and Execution add to a hit's
 * percentage sum, which the dispatch caps at +30 % against a boss or a player. Bleed wounds the main target ({@link BleedingEffect}).
 * Star Blade counts main-target hits on one target and every 4th sends a streak of light down a lane ahead (side hits, never
 * the target struck). Soul Harvest heals on a kill. Flow is the table's attack speed modifier alone; Scythe is the sword's
 * sweep box ({@link #sweepBox}, which CelestialSwordItem.getSweepHitBox reads), so its entry here has no hook.
 */
public final class SwordPerks {
    private SwordPerks() {}

    /**
     * Star Blade's streak: a band of deep star blue. A light tube's day band (client.fx.SheetPainter) greys a pale tint
     * toward white by day (a pale blue read as a white blob), so the band takes a saturated blue that still reads blue
     * under it (LANE-GUIDE §3.10).
     */
    public static final int STAR_BLADE_COLOR = 0x3373FF;
    /**
     * The band's radius: a slim blade of light, narrower than the lane it strikes (a band as wide as the lane read as a
     * solid pipe lying in it).
     */
    private static final double STAR_BLADE_BAND_RADIUS = 0.4;
    /** The streak's core: a bright white filament down the band's middle, a second light tube on the same path. */
    private static final int STAR_BLADE_CORE = 0xE6F2FF;
    /** The core's radius. */
    private static final double STAR_BLADE_CORE_RADIUS = 0.06;
    /** Ticks the streak takes to shoot out, hold and fade. */
    public static final int STAR_BLADE_FX_TICKS = 10;
    /** The streak's height over the player's feet: at blade height, floating clear of the ground. */
    private static final double STAR_BLADE_FX_HEIGHT = 1.1;

    /** Star Blade's main-target hits on one target (a new target starts again, a logout forgets them). */
    private static final HitCounter STAR_HITS = new HitCounter();

    /** The sword's perks that have behaviour (Flow is the table's modifier alone). */
    public static Map<PerkId, Perk> perks() {
        BleedingEffect.init();
        EnumMap<PerkId, Perk> m = new EnumMap<>(PerkId.class);
        m.put(PerkId.EDGE, EDGE);
        m.put(PerkId.KEEN_EDGE, KEEN_EDGE);
        m.put(PerkId.BLEED, BLEED);
        m.put(PerkId.EXECUTION, EXECUTION);
        m.put(PerkId.SCYTHE, new Perk() {}); // the sword item's sweep box (sweepBox)
        m.put(PerkId.STAR_BLADE, STAR_BLADE);
        m.put(PerkId.SOUL_HARVEST, SOUL_HARVEST);
        return m;
    }

    /** A sword's perks are in the build of its own melee hits only (Build.of): no side hit, arrow or magic gets it. */
    private static final Perk EDGE = new Perk() {
        @Override
        public float percent(ServerPlayer p, LivingEntity target, Hit hit, int n) {
            return PerkValues.EDGE;
        }
    };

    private static final Perk KEEN_EDGE = new Perk() {
        @Override
        public float percent(ServerPlayer p, LivingEntity target, Hit hit, int n) {
            return hit.crit() ? PerkValues.KEEN_EDGE : 0;
        }
    };

    /** A wound needs a hit that took health: one a shield or the absorption took whole leaves none. */
    private static final Perk BLEED = new Perk() {
        @Override
        public void afterHit(ServerPlayer p, LivingEntity target, LivingDamageEvent.Post e, Hit hit, int n) {
            if (e.getNewDamage() > 0 && target.isAlive()) BleedingEffect.bleed(target, p);
        }
    };

    /** Under {@link PerkValues#EXECUTION_BELOW} of its health before the hit: +20 %, a boss +10 %. */
    private static final Perk EXECUTION = new Perk() {
        @Override
        public float percent(ServerPlayer p, LivingEntity target, Hit hit, int n) {
            if (target.getHealth() >= target.getMaxHealth() * PerkValues.EXECUTION_BELOW) return 0;
            return hit.boss() ? PerkValues.EXECUTION_BOSS : PerkValues.EXECUTION;
        }
    };

    private static final Perk STAR_BLADE = new Perk() {
        @Override
        public void afterHit(ServerPlayer p, LivingEntity target, LivingDamageEvent.Post e, Hit hit, int n) {
            if (STAR_HITS.bump(p, target) % PerkValues.STAR_BLADE_EVERY == 0) starWave(p, target);
        }

        /** The sword left the main hand: its count goes, as Focus's does with the helmet. */
        @Override
        public void unequip(ServerPlayer p) {
            STAR_HITS.clear(p);
        }
    };

    private static final Perk SOUL_HARVEST = new Perk() {
        @Override
        public void kill(ServerPlayer p, LivingEntity victim, int n) {
            p.heal(PerkValues.SOUL_HARVEST);
        }
    };

    /**
     * A sword's sweep box: vanilla's (the target's box grown by 1, 0.25, 1), and with Scythe reached on the sword grown
     * about its middle to sqrt(1 + SCYTHE) its width and depth, +50 % of its area, its height as it was. Player.attack's
     * reach check still decides each victim.
     */
    public static AABB sweepBox(ItemStack sword, AABB box) {
        if (!Perks.reachedPerks(sword).contains(PerkId.SCYTHE)) return box;
        double grow = Math.sqrt(1 + PerkValues.SCYTHE) - 1;
        return box.inflate(box.getXsize() * grow / 2, 0, box.getZsize() * grow / 2);
    }

    /**
     * Star Blade's wave from {@code p}: a lane {@link PerkValues#STAR_BLADE_RANGE} long ahead along its yaw (never up or
     * down), every monster in it but the one struck takes {@link PerkValues#STAR_BLADE} of the held sword's own damage as
     * a side hit; a slim flat streak of light shoots down the lane at blade height: the blue band, its head glowing, and
     * the white filament.
     */
    static void starWave(ServerPlayer p, LivingEntity struck) {
        Vec3 dir = Vec3.directionFromRotation(0, p.getYRot());
        Vec3 from = p.position(), to = from.add(dir.scale(PerkValues.STAR_BLADE_RANGE));
        SideHits.hitAll(p, lane(p, from, to, struck), PerkValues.STAR_BLADE * CelestialWeapon.damage(p.getMainHandItem()));
        Vec3 up = new Vec3(0, STAR_BLADE_FX_HEIGHT, 0), start = from.add(up).add(dir.scale(0.6)), end = to.add(up);
        PlayerFx.send(p, Fx2.tube(start, end, STAR_BLADE_BAND_RADIUS, STAR_BLADE_FX_TICKS)
                .material(Fx2.Material.LIGHT).color(STAR_BLADE_COLOR).with(Fx2.SHALLOW));
        PlayerFx.send(p, Fx2.tube(start, end, STAR_BLADE_CORE_RADIUS, STAR_BLADE_FX_TICKS)
                .material(Fx2.Material.LIGHT).color(STAR_BLADE_CORE).with(Fx2.NO_BAND));
    }

    /**
     * The monsters whose feet stand in Star Blade's lane from {@code from} to {@code to}, {@link PerkValues#STAR_BLADE_WIDTH}
     * wide (Telegraph.line: as high as a zone reaches), without {@code except}.
     */
    public static List<LivingEntity> lane(ServerPlayer p, Vec3 from, Vec3 to, @Nullable LivingEntity except) {
        Telegraph strip = Telegraph.line(from, to, PerkValues.STAR_BLADE_WIDTH / 2);
        Vec3 mid = from.add(to).scale(0.5);
        List<LivingEntity> out = SideHits.around(p, mid, from.distanceTo(to) / 2 + PerkValues.STAR_BLADE_WIDTH, except);
        out.removeIf(e -> !strip.contains(e.position()));
        return out;
    }
}
