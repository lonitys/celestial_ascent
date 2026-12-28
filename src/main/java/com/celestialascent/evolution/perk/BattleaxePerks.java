package com.celestialascent.evolution.perk;

import com.celestialascent.armor.PlayerFx;
import com.celestialascent.armor.PlayerStamps;
import com.celestialascent.core.Fx2;
import com.celestialascent.evolution.build.Build;
import com.celestialascent.evolution.build.Hit;
import com.celestialascent.evolution.build.SideHits;
import com.celestialascent.weapons.CelestialWeapon;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The battleaxe's perks (spec §3.2, decisions E "Battleaxe", B.7, B.10, B.14). Heft and Executioner's Axe (a fully charged
 * swing) add to a hit's percentage sum; Cleaver and Armorbreaker's boss stacks are pierce, which the dispatch folds into one
 * armour reduction on a monster and into the sum on a boss. Woodcutter speeds up logs and wood (both sides run it).
 * Concussion slows the main target, never a boss. Concussion and Armorbreaker act only on a hit that dealt damage (as Bleed
 * wounds). Quake (a final crit) and Whirlwind (a sneaking swing) strike the monsters
 * around as side hits, never the target struck. Armorbreaker lays Armor Broken ({@link ArmorBrokenEffect}) on a monster;
 * on a boss it changes no armour and counts the attacker's own stacks there. A battleaxe's perks are in the build of its own
 * melee hits only (Build.of).
 */
public final class BattleaxePerks {
    private BattleaxePerks() {}

    /**
     * Whirlwind's spin: the stone grey of the Titan Stride's plain ring, drawn twice, as dust (a cloud, lit by the world:
     * its sprite is mid grey, so alone it reads dark on dark ground) and as light (additive: pale on any ground).
     */
    public static final int DUST_COLOR = 0xB8B2A6;
    /**
     * Ticks Quake's shock front takes to race out to its radius at a steady speed ({@code Fx2.SPREAD}), fading over its
     * last 2: a blow travelling through the ground, quicker and heavier than a landing's held ring (Stomper's).
     */
    public static final int QUAKE_FX_TICKS = 7;
    /** Ticks Whirlwind's spin turns: it opens over its first 3 and closes over its last 3. */
    public static final int WHIRLWIND_FX_TICKS = 12;
    /**
     * Quake's earth: an ochre band behind the front, drawn as dust (a cloud: brown on the ground, by day and on dark
     * stone) and as light (a warm glow over it).
     */
    private static final int QUAKE_EARTH = 0xC8803A;
    /** The band's width behind the front. */
    private static final double QUAKE_BAND = 1.2;
    /** The front itself: a thin pale edge of light leading the band. */
    private static final int QUAKE_FRONT = 0xFFEBCC;
    /** The front's width. */
    private static final double QUAKE_FRONT_BAND = 0.3;
    /** Quake's clods: rocks of brown earth, larger than a landing's stones and thrown higher. */
    private static final int QUAKE_ROCK = 0x8A5A30;
    private static final int QUAKE_ROCKS = 13;
    private static final double QUAKE_ROCK_SIZE = 0.45;
    private static final double QUAKE_ROCK_HEIGHT = 2.4;
    /** Ticks Quake's rocks fly and bounce. */
    private static final int QUAKE_ROCK_TICKS = 16;
    /** How high Whirlwind's wall of dust stands over the player's feet. */
    private static final double WHIRLWIND_FX_HEIGHT = 1.4;
    /** How much narrower the wall is at its foot than at its top. */
    private static final double WHIRLWIND_FX_FLARE = 0.6;

    /** Each player's last Whirlwind (its 6 s; kept over a death, gone at logout). */
    private static final PlayerStamps LAST_WHIRLWIND = new PlayerStamps();

    /** Armorbreaker on a boss: the stacks a player's hits laid on one boss and when the last was laid. */
    private record Shred(int target, int stacks, long at) {}

    private static final Map<UUID, Shred> BOSS_SHRED = new HashMap<>();

    static {
        Build.onForget(BOSS_SHRED::remove);
    }

    /** The battleaxe's perks, every one with behaviour. */
    public static Map<PerkId, Perk> perks() {
        ArmorBrokenEffect.init();
        EnumMap<PerkId, Perk> m = new EnumMap<>(PerkId.class);
        m.put(PerkId.HEFT, HEFT);
        m.put(PerkId.WOODCUTTER, WOODCUTTER);
        m.put(PerkId.CLEAVER, CLEAVER);
        m.put(PerkId.CONCUSSION, CONCUSSION);
        m.put(PerkId.QUAKE, QUAKE);
        m.put(PerkId.ARMORBREAKER, ARMORBREAKER);
        m.put(PerkId.EXECUTIONERS_AXE, EXECUTIONERS_AXE);
        m.put(PerkId.WHIRLWIND, WHIRLWIND);
        return m;
    }

    private static final Perk HEFT = new Perk() {
        @Override
        public float percent(ServerPlayer p, LivingEntity target, Hit hit, int n) {
            return PerkValues.HEFT;
        }
    };

    /** Logs and wood (#minecraft:logs: every log, wood, stem and hypha, stripped too) mine half again as fast. */
    private static final Perk WOODCUTTER = new Perk() {
        @Override
        public void breakSpeed(Player p, PlayerEvent.BreakSpeed e, int n) {
            if (e.getState().is(BlockTags.LOGS)) e.setNewSpeed(e.getNewSpeed() * (1 + PerkValues.WOODCUTTER));
        }
    };

    private static final Perk CLEAVER = new Perk() {
        @Override
        public float pierce(ServerPlayer p, LivingEntity target, Hit hit, int n) {
            return PerkValues.CLEAVER;
        }
    };

    private static final Perk CONCUSSION = new Perk() {
        @Override
        public void afterHit(ServerPlayer p, LivingEntity target, LivingDamageEvent.Post e, Hit hit, int n) {
            if (hit.boss() || e.getNewDamage() <= 0) return; // decision B.12: no slow on a boss; a hit that took nothing, none
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, PerkValues.CONCUSSION_TICKS, 0), p);
        }
    };

    /**
     * A final crit's shockwave from the struck target's feet: its neighbours within QUAKE_RADIUS take a share of the axe's
     * own damage as side hits; a shock front races out over the ground from those feet (a pale edge of light, a band of
     * ochre earth behind it) and clods of earth are thrown up high.
     */
    private static final Perk QUAKE = new Perk() {
        @Override
        public void afterHit(ServerPlayer p, LivingEntity target, LivingDamageEvent.Post e, Hit hit, int n) {
            if (!hit.crit()) return;
            Vec3 c = target.position();
            SideHits.hitAll(p, SideHits.around(p, c, PerkValues.QUAKE_RADIUS, target), PerkValues.QUAKE * CelestialWeapon.damage(p.getMainHandItem()));
            Fx2.Spec band = Fx2.pool(c, PerkValues.QUAKE_RADIUS, QUAKE_FX_TICKS).inner(PerkValues.QUAKE_RADIUS - QUAKE_BAND)
                    .color(QUAKE_EARTH).with(Fx2.SPREAD).with(Fx2.RING);
            PlayerFx.send(p, band.material(Fx2.Material.CLOUD));
            PlayerFx.send(p, band.material(Fx2.Material.LIGHT));
            PlayerFx.send(p, Fx2.pool(c, PerkValues.QUAKE_RADIUS, QUAKE_FX_TICKS).inner(PerkValues.QUAKE_RADIUS - QUAKE_FRONT_BAND)
                    .color(QUAKE_FRONT).with(Fx2.SPREAD).with(Fx2.RING).material(Fx2.Material.LIGHT));
            PlayerFx.send(p, Fx2.debris(c.add(0, 0.4, 0), c, PerkValues.QUAKE_RADIUS, Fx2.Piece.ROCK, QUAKE_ROCK_TICKS)
                    .count(QUAKE_ROCKS).height(QUAKE_ROCK_HEIGHT).inner(QUAKE_ROCK_SIZE).color(QUAKE_ROCK));
        }
    };

    /** On a monster Armor Broken; on a boss (B.14) the attacker's own stacks there, +2 % each from the next hit on. */
    private static final Perk ARMORBREAKER = new Perk() {
        @Override
        public float pierce(ServerPlayer p, LivingEntity target, Hit hit, int n) {
            return hit.boss() ? PerkValues.ARMORBREAKER_BOSS * bossStacks(p, target) : 0;
        }

        @Override
        public void afterHit(ServerPlayer p, LivingEntity target, LivingDamageEvent.Post e, Hit hit, int n) {
            if (e.getNewDamage() <= 0) return; // a hit a shield, the absorption or a boss's own cut took whole shreds nothing
            if (!hit.boss()) {
                ArmorBrokenEffect.shred(target, p);
                return;
            }
            int stacks = Math.min(PerkValues.ARMORBREAKER_MAX, bossStacks(p, target) + 1);
            BOSS_SHRED.put(p.getUUID(), new Shred(Build.whole(target).getId(), stacks, p.level().getGameTime()));
        }
    };

    private static final Perk EXECUTIONERS_AXE = new Perk() {
        @Override
        public float percent(ServerPlayer p, LivingEntity target, Hit hit, int n) {
            return hit.charged() ? PerkValues.EXECUTIONERS_AXE : 0;
        }
    };

    /**
     * A sneaking swing at a target (decision B.10): the spin around the player, every WHIRLWIND_COOLDOWN ticks; a wall of
     * dust and light turns round the player's feet.
     */
    private static final Perk WHIRLWIND = new Perk() {
        @Override
        public void swing(ServerPlayer p, LivingEntity target, int n) {
            if (!Build.sneakSwing(p, target)) return;
            long now = p.level().getGameTime();
            if (!LAST_WHIRLWIND.ready(p, now, PerkValues.WHIRLWIND_COOLDOWN)) return;
            LAST_WHIRLWIND.stamp(p, now);
            SideHits.hitAll(p, SideHits.around(p, p.position(), PerkValues.WHIRLWIND_RADIUS, target),
                    PerkValues.WHIRLWIND * CelestialWeapon.damage(p.getMainHandItem()));
            Fx2.Spec spin = Fx2.funnel(p.position(), PerkValues.WHIRLWIND_RADIUS, WHIRLWIND_FX_HEIGHT, WHIRLWIND_FX_TICKS)
                    .inner(PerkValues.WHIRLWIND_RADIUS - WHIRLWIND_FX_FLARE).color(DUST_COLOR);
            PlayerFx.send(p, spin.material(Fx2.Material.CLOUD));
            PlayerFx.send(p, spin.material(Fx2.Material.LIGHT));
        }
    };

    /**
     * The stacks {@code p}'s hits laid on {@code boss}: none for another boss (compared as a whole, Build.whole: a
     * multipart boss's parts are the boss), and none once ARMORBREAKER_TICKS have passed since the last (a stamp later than
     * now, another world's, counts as none).
     */
    private static int bossStacks(ServerPlayer p, LivingEntity boss) {
        Shred s = BOSS_SHRED.get(p.getUUID());
        long now = p.level().getGameTime();
        return s != null && s.target() == Build.whole(boss).getId() && now >= s.at() && now - s.at() < PerkValues.ARMORBREAKER_TICKS ? s.stacks() : 0;
    }
}
