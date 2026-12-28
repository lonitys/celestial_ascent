package com.celestialascent.evolution.build;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.AscendantAbilities;
import com.celestialascent.boss.BossKnockback;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.evolution.Resonance;
import com.celestialascent.evolution.perk.BowPerks;
import com.celestialascent.evolution.perk.CrossbowPerks;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.perk.PerkKind;
import com.celestialascent.evolution.perk.Perks;
import com.celestialascent.evolution.socket.ArmorPowers;
import com.celestialascent.evolution.socket.PowerId;
import com.celestialascent.evolution.socket.Sockets;
import com.celestialascent.evolution.socket.WeaponPowers;
import com.celestialascent.weapons.CelestialWeapon;
import com.celestialascent.weapons.ranged.Shot;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.ItemAttributeModifierEvent;
import net.neoforged.neoforge.event.enchanting.GetEnchantmentLevelEvent;
import net.neoforged.neoforge.event.entity.EntityInvulnerabilityCheckEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.CriticalHitEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The build's one dispatch (decision C.2): every event a perk or a socket power reacts to, read once per event from the
 * player's build ({@link Build#of}) and handed to its parts' {@link Hooks}. No part has a listener of its own. A FakePlayer
 * has no build.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class BuildEvents {
    private BuildEvents() {}

    /** Every part's tick, after ArmorSets' tick (which syncs the build's player modifiers before it restores a relogged health). */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onTick(PlayerTickEvent.Post e) {
        ServerPlayer p = Build.player(e.getEntity());
        if (p == null) return;
        BowPerks.landed(p);
        Build.tick(p);
    }

    /**
     * The table's unconditional item modifiers (PerkId.itemModifier, PowerId.itemModifier) on the piece, in its kind's slot
     * group, under the build's ids: a perk's once, a weapon power's once, its copies summed (so the item's attribute lines
     * name it once, with the whole amount); a power's never on a bow or crossbow, where the one that has any is an arrow's
     * speed ({@link #arrowSpeed}). Both sides: the tooltip and the client's own attributes read them.
     */
    @SubscribeEvent
    public static void itemAttributes(ItemAttributeModifierEvent e) {
        ItemStack s = e.getItemStack();
        if (!Perks.has(s) && !Sockets.has(s)) return;
        PerkKind kind = PerkKind.of(s);
        if (kind == null) return;
        EquipmentSlotGroup group = EquipmentSlotGroup.bySlot(kind.slot());
        for (PerkId id : Perks.reachedPerks(s)) {
            Attr a = id.itemModifier();
            if (a != null) e.addModifier(a.attribute(), new AttributeModifier(Build.modifierId(id.key() + "_" + a.name()), a.amount(), a.operation()), group);
        }
        if (kind.worn() || CelestialWeapon.ranged(s)) return;
        List<ResourceLocation> sockets = Sockets.of(s);
        for (int i = 0; i < sockets.size(); i++) {
            if (sockets.indexOf(sockets.get(i)) < i) continue; // counted with its first copy
            PowerId power = PowerId.of(sockets.get(i), PowerId.Side.WEAPON);
            Attr a = power == null ? null : power.itemModifier();
            if (a != null) {
                int copies = Collections.frequency(sockets, sockets.get(i));
                e.addModifier(a.attribute(), new AttributeModifier(Build.modifierId(power.key() + "_" + a.name()), a.amount() * copies, a.operation()), group);
            }
        }
    }

    /** The end of a server tick: the hits of it are over, and so are the answers a dodge gave for them (ArmorPowers). */
    @SubscribeEvent
    public static void tickEnd(ServerTickEvent.Post e) {
        ArmorPowers.forgetRolls();
    }

    /** A part that left the build (a piece taken off or swapped, the main hand changed): its unequip. */
    @SubscribeEvent
    public static void equipment(LivingEquipmentChangeEvent e) {
        ServerPlayer p = Build.player(e.getEntity());
        if (p == null || ItemStack.isSameItemSameComponents(e.getFrom(), e.getTo())) return;
        Build was = Build.ofStack(e.getFrom(), e.getSlot());
        if (was.isEmpty()) return;
        Build now = Build.of(p);
        for (PerkId id : was.perks()) if (!now.has(id)) Parts.perk(id).unequip(p);
        for (PowerId id : was.powers().keySet()) if (now.copies(id) == 0) Parts.power(id).unequip(p);
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        Build.forget(e.getEntity().getUUID());
    }

    /** A respawn makes a new player entity: every part's per-player state goes, as at a logout (decision C.3). */
    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent e) {
        Build.forget(e.getEntity().getUUID());
    }

    /**
     * A landing, at LOW: the mod's own readers of the fall (Titan Stride's landing, TitanAbilities.onLand, NORMAL) have
     * seen the real distance before a part shortens it (Featherfall, Soft Landing).
     */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void fall(LivingFallEvent e) {
        ServerPlayer p = Build.player(e.getEntity());
        if (p == null) return;
        Build b = Build.of(p);
        if (!b.isEmpty()) b.forEach((h, n) -> h.fall(p, e, n));
    }

    /** A jump from the ground: first what Nail Bolt holds down (CrossbowPerks.jump), then a player's own parts. */
    @SubscribeEvent
    public static void jump(LivingEvent.LivingJumpEvent e) {
        CrossbowPerks.jump(e);
        ServerPlayer p = Build.player(e.getEntity());
        if (p == null) return;
        Build b = Build.of(p);
        if (!b.isEmpty()) b.forEach((h, n) -> h.jump(p, n));
    }

    /**
     * A kill by the holder (a death another listener cancelled, the Void Shroud's, never reaches this): an arrow's is told to
     * the weapon it was shot from ({@link Build#of(Player, DamageSource)}), any other to the held one. What the parts kill in
     * turn is the same weapon's: the arrow's, or the player's own, whatever set off this kill (Resonance.byArrow). Nobody
     * hears of an arrow's kill in a world its shooter has left.
     */
    @SubscribeEvent
    public static void kill(LivingDeathEvent e) {
        ServerPlayer p = Build.player(e.getSource().getEntity());
        if (p == null || p == e.getEntity() || p.level() != e.getEntity().level()) return;
        Build b = Build.of(p, e.getSource());
        if (!b.isEmpty()) Resonance.byArrow(Shot.arrow(e.getSource()), () -> b.forEach((h, n) -> h.kill(p, e.getEntity(), n)));
    }

    @SubscribeEvent
    public static void effectAdded(MobEffectEvent.Added e) {
        ServerPlayer p = Build.player(e.getEntity());
        if (p == null) return;
        Build b = Build.of(p);
        if (!b.isEmpty()) b.forEach((h, n) -> h.effectAdded(p, e, n));
    }

    /**
     * Whether an effect may be added to a player, at LOWEST: after every other listener, so a part that refuses an effect
     * to add its own copy (Clear Head) reads the final answer and adds none for an effect refused anyway (an immunity).
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void effectApplicable(MobEffectEvent.Applicable e) {
        ServerPlayer p = Build.player(e.getEntity());
        if (p == null) return;
        Build b = Build.of(p);
        if (!b.isEmpty()) b.forEach((h, n) -> h.effectApplicable(p, e, n));
    }

    /** A broken block's drops, before the multitool's direct drops (HIGH: WeaponAbilities.drops is NORMAL). */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void drops(BlockDropsEvent e) {
        ServerPlayer p = Build.player(e.getBreaker());
        if (p == null) return;
        Build b = Build.of(p);
        if (!b.isEmpty()) b.forEach((h, n) -> h.drops(p, e, n));
    }

    /** The mining speed, on the client and the server alike (both must agree, or the server refuses the break). */
    @SubscribeEvent
    public static void breakSpeed(PlayerEvent.BreakSpeed e) {
        Player p = e.getEntity();
        if (p instanceof FakePlayer) return;
        Build b = Build.of(p);
        if (!b.isEmpty()) b.forEach((h, n) -> h.breakSpeed(p, e, n));
    }

    /** An enchantment level asked of a stack: its own reached perks (no player: decision fact, GetEnchantmentLevelEvent). */
    @SubscribeEvent
    public static void enchantments(GetEnchantmentLevelEvent e) {
        ItemStack s = e.getStack();
        if (!Perks.has(s)) return;
        for (PerkId id : Perks.reachedPerks(s)) Parts.perk(id).enchantments(s, e);
    }

    // ---- hits

    /**
     * A full shot of the holder's Celestial bow or crossbow, its own arrow in the world (Shot.shooting): told to the worn
     * armour and, shot from the main hand, to the weapon.
     */
    public static void shot(LivingEntity shooter, AbstractArrow arrow, Shot shot) {
        ServerPlayer p = Build.player(shooter);
        if (p == null) return;
        Build b = Build.of(p, p.damageSources().arrow(arrow, p));
        if (!b.isEmpty()) b.forEach((h, n) -> h.shot(p, arrow, shot, n));
    }

    /**
     * An arrow or bolt of ours has the velocity it leaves the weapon with: the parts' factors on it. Both items ask here, for
     * every arrow of a shot, before the Ender Arrow. Its damage does not ask how fast it flies (ShotDamage).
     */
    public static void arrowSpeed(LivingEntity shooter, Projectile projectile) {
        ServerPlayer p = Build.player(shooter);
        if (p == null || !(projectile instanceof AbstractArrow arrow) || Shot.of(arrow) == null) return;
        double[] f = {1};
        Build.of(p, p.damageSources().arrow(arrow, p)).forEach((h, n) -> f[0] *= h.arrowSpeed(p, n));
        if (f[0] != 1) arrow.setDeltaMovement(arrow.getDeltaMovement().scale(f[0]));
    }

    /**
     * A real swing (Player.attack, before its hit): this tick's main target; the parts that react to a swing (Whirlwind).
     * At LOWEST, after every other listener: an attack another mod cancels (a claim's protection) leaves no mark and no spin.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void swing(AttackEntityEvent e) {
        ServerPlayer p = Build.player(e.getEntity());
        if (p == null) return;
        Build.markSwing(p, e.getTarget());
        if (!(Build.whole(e.getTarget()) instanceof LivingEntity target)) return;
        Build b = Build.of(p);
        if (!b.isEmpty()) b.forEach((h, n) -> h.swing(p, target, n));
    }

    /** A crit as it is final (LOWEST, after every other listener): its target, for the crit perks and Quake. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void crit(CriticalHitEvent e) {
        ServerPlayer p = Build.player(e.getEntity());
        if (p != null && e.isCriticalHit()) Build.markCrit(p, e.getTarget());
    }

    /**
     * The build's percentage bonuses on a hit of a player's own weapon, melee or an arrow, on anything but a CelestialBoss
     * (whose finalDamage applies them after its armour): capped at +30 % on a tagged boss (the Wither, the Dragon, other
     * mods'), on a realm seal and on another player (Build.capsNumbers), as they are on anything else, at HIGH beside
     * BossCounters.otherBosses (never NORMAL, where the Tide weapon's flat +2 sits). On a non-boss the build's pierce takes one
     * share off the armour's reduction, at most PIERCE_CAP.
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void attackerBonus(LivingIncomingDamageEvent e) {
        LivingEntity target = e.getEntity();
        if (target instanceof CelestialBoss) return;
        DamageSource src = e.getSource();
        ServerPlayer p = Build.player(src.getEntity());
        if (p == null || p == target || src.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        if (!Build.own(p, src)) return; // a side hit, another projectile, magic: no sum, no pierce (decision C.4)
        Build b = Build.of(p, src);
        if (b.isEmpty()) return;
        Hit hit = Build.hitOf(p, target, src);
        float factor = Build.capped(Build.percent(b, p, target, hit), hit.capped());
        if (factor != 1) e.setAmount(e.getAmount() * factor);
        if (hit.boss()) return;
        float pierce = Math.min(Build.PIERCE_CAP, (float) b.sum((h, n) -> h.pierce(p, target, hit, n)));
        if (pierce > 0) {
            float keep = 1 - pierce;
            e.addReductionModifier(DamageContainer.Reduction.ARMOR, (container, reduction) -> reduction * keep);
        }
    }

    /** A player's wards (decision B.6), summed and taken off once at NORMAL; the fixed costs and what bypasses invulnerability pass. */
    @SubscribeEvent
    public static void victimWard(LivingIncomingDamageEvent e) {
        ServerPlayer p = Build.player(e.getEntity());
        if (p == null) return;
        DamageSource src = e.getSource();
        if (src.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || src.is(DamageTypeTags.BYPASSES_EFFECTS)) return;
        Build b = Build.of(p);
        if (b.isEmpty()) return;
        float ward = (float) b.sum((h, n) -> h.ward(p, src, n));
        if (ward > 0) e.setAmount(e.getAmount() * Math.max(0, 1 - ward));
    }

    /**
     * A dodge: the hit does not land (refused here, never by cancelling the incoming event, ArmorAbility's rule). Never for
     * the fixed costs or damage that bypasses invulnerability (R22; decision B.15). At LOW, after the worn set's own
     * immunity (ArmorSets.onInvulnerabilityCheck, NORMAL): a hit that never lands anyway rolls no dodge, shows no mist and
     * moves nobody.
     */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void invulnerable(EntityInvulnerabilityCheckEvent e) {
        if (e.isInvulnerable()) return;
        if (e.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY) || e.getSource().is(DamageTypeTags.BYPASSES_EFFECTS)) return;
        ServerPlayer p = Build.player(e.getEntity());
        if (p == null) return;
        Build b = Build.of(p);
        if (!b.isEmpty() && b.any((h, n) -> h.invulnerableTo(p, e.getSource(), n))) e.setInvulnerable(true);
    }

    /**
     * A dodge of a hit in the player's hurt cooldown (ruling B.28): one that still lands there, for what it has over the hit the
     * cooldown holds (AscendantAbilities.landsInCooldown), and that a part dodges ({@link Hooks#dodgesInCooldown}). Its amount
     * goes to 0, so vanilla drops it in its own cooldown: no health, no knockback, and the cooldown holds what it held; never
     * by cancelling the event (NeoForge would keep the hit on its damage stack, ArmorAbility's rule). The same exceptions as
     * {@link #invulnerable}.
     *
     * <p>No listener of its own: AscendantAbilities.seals calls it first, at LOW, so the order of the two is structural and a
     * dodged hit spends no seal. Not beside {@link #victimWard}: other cuts of a player's hit (the pieces' stage ward,
     * Starward, the Steadfast potion) and the Tide weapon's flat damage sit at NORMAL too, and before all of them have run a
     * hit no stronger than the last one may look stronger.
     */
    public static void dodgeInCooldown(LivingIncomingDamageEvent e) {
        ServerPlayer p = Build.player(e.getEntity());
        if (p == null) return;
        DamageSource src = e.getSource();
        if (src.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || src.is(DamageTypeTags.BYPASSES_EFFECTS)) return;
        if (!AscendantAbilities.landsInCooldown(p, src, e.getAmount())) return;
        Build b = Build.of(p);
        if (!b.isEmpty() && b.any((h, n) -> h.dodgesInCooldown(p, src, n))) e.setAmount(0);
    }

    /**
     * The health each target had when a hit of a player's own weapon reached it (LivingDamageEvent.Pre), by entity id, for that hit's
     * lifesteal at Post: Pre and Post of one hit come from one actuallyHurt, its health unchanged between them until the
     * hit is taken, so lifesteal never counts the overkill past a kill. Post takes the entry out again, and an entity that
     * leaves its level takes its own (another mod's entity whose hurt posts Pre without Post leaves none behind).
     */
    private static final Map<Integer, Float> HEALTH_BEFORE = new HashMap<>();

    /** An entity gone from a server level (removed, unloaded, changing dimension): its health entry goes too. */
    @SubscribeEvent
    public static void left(EntityLeaveLevelEvent e) {
        if (!e.getLevel().isClientSide() && !HEALTH_BEFORE.isEmpty()) HEALTH_BEFORE.remove(e.getEntity().getId());
    }

    @SubscribeEvent
    public static void pre(LivingDamageEvent.Pre e) {
        ServerPlayer attacker = Build.player(e.getSource().getEntity());
        if (attacker != null && attacker != e.getEntity() && Build.own(attacker, e.getSource())) {
            HEALTH_BEFORE.put(e.getEntity().getId(), e.getEntity().getHealth());
        }
        ServerPlayer p = Build.player(e.getEntity());
        if (p == null) return;
        Build b = Build.of(p);
        if (!b.isEmpty()) b.forEach((h, n) -> h.preDamage(p, e, n));
    }

    /**
     * A hit taken: the victim's parts; then, if it was one of the attacker's own weapon, their lifesteal (of every melee hit,
     * of a shot's main one; of the health the hit took, never the overkill; at most 5 % of it on a boss or another player,
     * decision G.2, ruling B.30) and, on a main-target hit, their on-hit parts (while they run, no side hit may strike the
     * target: SideHits.during). What those kill because of an arrow is the arrow's kill (Resonance.byArrow). An arrow that
     * lands in a world its shooter has left has no one here to heal or to act for.
     */
    @SubscribeEvent
    public static void post(LivingDamageEvent.Post e) {
        LivingEntity target = e.getEntity();
        ServerPlayer victim = Build.player(target);
        if (victim != null) {
            Build v = Build.of(victim);
            if (!v.isEmpty()) v.forEach((h, n) -> h.postDamage(victim, e, n));
        }
        ServerPlayer p = Build.player(e.getSource().getEntity());
        if (p == null || p == target) return;
        if (!Build.own(p, e.getSource())) return;
        Float before = HEALTH_BEFORE.remove(target.getId());
        if (p.level() != target.level()) return;
        Build b = Build.of(p, e.getSource());
        if (b.isEmpty()) return;
        Hit hit = Build.hitOf(p, target, e.getSource());
        if (hit.melee() || hit.main()) {
            float dealt = before == null ? e.getNewDamage() : Math.min(e.getNewDamage(), before);
            float heal = Build.lifestealHeal((float) b.sum((h, n) -> h.lifesteal(p, target, hit, n)), dealt, hit.capped());
            if (heal > 0) p.heal(heal);
        }
        if (hit.main()) Resonance.byArrow(Shot.arrow(e.getSource()), () -> SideHits.during(target, () -> b.forEach((h, n) -> h.afterHit(p, target, e, hit, n))));
    }

    /**
     * A knockback: none from a Nail Bolt that nails its target (CrossbowPerks.knockback). A player's, before BossKnockback
     * (LOWEST) reads the strength the others left: first what a Tide hit adds to it (WeaponPowers.tideKnockback), then the
     * player's own parts, which cut the whole.
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void knockback(LivingKnockBackEvent e) {
        CrossbowPerks.knockback(e);
        if (e.isCanceled()) return;
        WeaponPowers.tideKnockback(e);
        ServerPlayer p = Build.player(e.getEntity());
        if (p == null) return;
        Build b = Build.of(p);
        if (b.isEmpty()) return;
        boolean byBoss = BossKnockback.byBoss(p);
        b.forEach((h, n) -> h.knockback(p, e, byBoss, n));
    }

    /**
     * A projectile hitting a player, before the projectiles' own handlers (the Colossus's bullets are NORMAL). Once a part
     * cancels the impact (a dodge), no later part is asked.
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void projectile(ProjectileImpactEvent e) {
        if (!(e.getRayTraceResult() instanceof EntityHitResult hit)) return;
        ServerPlayer p = Build.player(hit.getEntity());
        if (p == null) return;
        Build b = Build.of(p);
        if (!b.isEmpty()) b.any((h, n) -> {
            h.projectileImpact(p, e, n);
            return e.isCanceled();
        });
    }
}
