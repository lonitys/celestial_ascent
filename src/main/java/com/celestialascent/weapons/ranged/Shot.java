package com.celestialascent.weapons.ranged;

import com.celestialascent.core.CAReg;
import com.celestialascent.evolution.build.Build;
import com.celestialascent.evolution.build.BuildEvents;
import com.celestialascent.weapons.CelestialWeapon;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * What an arrow or bolt a player shot from a Celestial bow or crossbow remembers, besides vanilla's own copy of its weapon
 * ({@link #weapon}). It is saved with the arrow. An arrow is a shot until it sticks in a block, bounces off, is turned back
 * or gets an owner who is no player ({@link #forget}); from then on it is vanilla's. A mob's arrow never is one: it keeps the
 * damage vanilla gives mobs, whatever they hold.
 *
 * @param power    the share of a full shot's damage it deals: how far the bow was drawn, half of that for a Volley arrow
 * @param full     from a fully drawn bow, or a bolt
 * @param extra    not the shot's own arrow: Multishot's outer ones and Volley's
 * @param mainHand shot from the main hand: only then do the weapon's perks and sockets act
 * @param sneaking whether the shooter sneaked
 * @param from     where it left the weapon
 * @param struck   the creature the shot's own arrow hit first, or hits now for the first time
 * @param landed   whether that hit has hurt it ({@link ShotDamage#landed}): until then the next creature may be the first
 */
public record Shot(float power, boolean full, boolean extra, boolean mainHand, boolean sneaking, Vec3 from, Optional<UUID> struck, boolean landed) {
    public static final Codec<Shot> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.FLOAT.fieldOf("power").forGetter(Shot::power),
            Codec.BOOL.fieldOf("full").forGetter(Shot::full),
            Codec.BOOL.fieldOf("extra").forGetter(Shot::extra),
            Codec.BOOL.fieldOf("main_hand").forGetter(Shot::mainHand),
            Codec.BOOL.fieldOf("sneaking").forGetter(Shot::sneaking),
            Vec3.CODEC.fieldOf("from").forGetter(Shot::from),
            UUIDUtil.CODEC.optionalFieldOf("struck").forGetter(Shot::struck),
            Codec.BOOL.fieldOf("landed").forGetter(Shot::landed)).apply(i, Shot::new));

    private static final Shot NONE = new Shot(1, false, true, false, false, Vec3.ZERO);
    private static final Supplier<AttachmentType<Shot>> TYPE = CAReg.ATTACHMENTS.register("shot",
            () -> AttachmentType.builder(() -> NONE).serialize(CODEC).build());
    /** The very stack in the shooter's hand the arrow left ({@link #stack}); it goes with the running game. */
    private static final Supplier<AttachmentType<ItemStack>> STACK = CAReg.ATTACHMENTS.register("shot_stack",
            () -> AttachmentType.builder(() -> ItemStack.EMPTY).build());
    /** Vanilla's base damage of an arrow (AbstractArrow.baseDamage), and the speed of its fastest, a crossbow's (CrossbowItem.getShootingPower). */
    static final double VANILLA_BASE = 2, VANILLA_FASTEST = 3.15;

    /** A shot that has hit nobody yet. */
    public Shot(float power, boolean full, boolean extra, boolean mainHand, boolean sneaking, Vec3 from) {
        this(power, full, extra, mainHand, sneaking, from, Optional.empty(), false);
    }

    /** Loads the class, so its registrations are queued before the registers fire. */
    public static void init() {}

    /** The projectile's shot; null for everything that is no arrow of ours (or none any more, {@link #forget}). */
    public static @Nullable Shot of(@Nullable Entity projectile) {
        if (!(projectile instanceof AbstractArrow arrow)) return null;
        CelestialWeapon w = CelestialWeapon.of(weapon(arrow));
        return w != null && w.kind().ranged() ? arrow.getExistingDataOrNull(TYPE) : null;
    }

    /**
     * The weapon that shot the arrow, as it was then (a copy); empty for an arrow without one. The one place that asks:
     * before 1.20.5 an arrow does not remember its weapon, so a port to those keeps the stack in the shot and answers it here.
     */
    public static ItemStack weapon(AbstractArrow arrow) {
        ItemStack weapon = arrow.getWeaponItem();
        return weapon == null ? ItemStack.EMPTY : weapon;
    }

    /**
     * Whether a crossbow of ours shot the arrow. Vanilla asks for its own item there (AbstractArrow.shotFromCrossbow), and only
     * for its advancements: a kill with ours counts for them as well (CrossbowShotMixin).
     */
    public static boolean fromCrossbow(AbstractArrow arrow) {
        return weapon(arrow).getItem() instanceof CelestialCrossbowItem;
    }

    /**
     * The shooter's own stack the arrow left, not the copy: the same object as long as nobody moved it in the inventory. Empty
     * after a reload.
     */
    public static ItemStack stack(AbstractArrow arrow) {
        return arrow.getExistingData(STACK).orElse(ItemStack.EMPTY);
    }

    /** The shot whose arrow deals this damage, or null. */
    public static @Nullable Shot of(DamageSource src) {
        return src.is(DamageTypes.ARROW) ? of(src.getDirectEntity()) : null;
    }

    /** The arrow of ours that deals this damage, or null. */
    public static @Nullable AbstractArrow arrow(DamageSource src) {
        return of(src) == null ? null : (AbstractArrow) src.getDirectEntity();
    }

    /** Makes {@code arrow} this shot's, in place of what it was. */
    public void put(AbstractArrow arrow) {
        arrow.setData(TYPE, this);
    }

    /**
     * The arrow is no shot of ours any more: it goes on as vanilla's own, with vanilla's base damage and no crit, whatever
     * its last hit left on it. Nothing happens to an arrow that was none.
     */
    public static void forget(AbstractArrow arrow) {
        if (!arrow.hasData(TYPE)) return;
        arrow.removeData(TYPE);
        arrow.setBaseDamage(VANILLA_BASE);
        arrow.setCritArrow(false);
    }

    /**
     * A boss's ward has turned the arrow round: it is vanilla's now ({@link #forget}), and if it was a shot it comes back no
     * faster than vanilla's fastest, so that vanilla's packets tell the archer how it flies.
     */
    public static void sentBack(AbstractArrow arrow) {
        double speed = arrow.getDeltaMovement().length();
        if (of(arrow) != null && speed > VANILLA_FASTEST) arrow.setDeltaMovement(arrow.getDeltaMovement().scale(VANILLA_FASTEST / speed));
        forget(arrow);
    }

    /**
     * Marks an arrow that is being made ({@code ProjectileWeaponItem.createProjectile}) as a full shot of {@code weapon};
     * only a player's. {@link #loose} says how far the bow was drawn.
     */
    static void mark(Projectile projectile, LivingEntity shooter, ItemStack weapon) {
        if (!(shooter instanceof Player) || !(projectile instanceof AbstractArrow arrow)) return;
        new Shot(1, true, false, weapon == shooter.getMainHandItem(), shooter.isShiftKeyDown(), arrow.position()).put(arrow);
        arrow.setData(STACK, weapon);
    }

    /** The shot's own arrow of the weapon that shoots right now ({@link #shooting}), once it has left it; or null. */
    private static @Nullable AbstractArrow first;

    /**
     * A weapon of ours shoots ({@code ProjectileWeaponItem.shoot}, {@code all} its arrows): when they are in the world the
     * shooter's build hears of a full shot (BuildEvents.shot). An arrow another mod kept out of the world is none.
     */
    static void shooting(LivingEntity shooter, Runnable all) {
        AbstractArrow outer = first;
        first = null;
        try {
            all.run();
            Shot shot = of(first);
            if (shot != null && shot.full && first.isAddedToLevel()) BuildEvents.shot(shooter, first, shot);
        } finally {
            first = outer;
        }
    }

    /** The {@code index}th arrow of a shot leaves the weapon (every one after the first is an extra one) at this share of a full draw. */
    static void loose(Projectile projectile, int index, float drawn) {
        if (!(projectile instanceof AbstractArrow arrow) || !arrow.hasData(TYPE)) return;
        if (index == 0) first = arrow;
        Shot s = arrow.getData(TYPE);
        float power = Math.min(1, drawn);
        new Shot(power, power >= 1, index > 0, s.mainHand, s.sneaking, s.from).put(arrow);
    }

    /** An extra arrow Volley shoots beside this one: half its damage, no main target of its own. */
    public Shot volley() {
        return new Shot(power * RangedValues.VOLLEY, full, true, mainHand, sneaking, from);
    }

    /** Makes {@code arrow}, made with the weapon of {@code own}, one that Volley shoots beside it: {@link #volley}, from the same stack. */
    void beside(AbstractArrow own, AbstractArrow arrow) {
        volley().put(arrow);
        arrow.setData(STACK, stack(own));
    }

    /**
     * This shot as its own arrow hits {@code target}: the first creature it hurts stays its struck one. Where it hurt nobody (an
     * Enderman was gone, the Ender Dragon's body was in the cooldown of another hit) and flies on, the next one is the first
     * again. It has one main hit: where a bolt goes on into another part of the same creature, it is an extra one from then on.
     */
    Shot hitting(Entity target) {
        if (extra || !(Build.whole(target) instanceof LivingEntity whole)) return this;
        if (landed) return main(target) ? new Shot(power, full, true, mainHand, sneaking, from, struck, true) : this;
        return new Shot(power, full, false, mainHand, sneaking, from, Optional.of(whole.getUUID()), false);
    }

    /** This shot once its main hit has hurt whom it struck. */
    Shot hurt() {
        return new Shot(power, full, extra, mainHand, sneaking, from, struck, true);
    }

    /** Whether {@code target} is the shot's one main target: what its own arrow hit first, whichever hand held the weapon. */
    public boolean main(Entity target) {
        return !extra && struck.filter(Build.whole(target).getUUID()::equals).isPresent();
    }

    /**
     * True unless a shot of ours deals the damage: the condition of an enchantment's effect that {@link ShotDamage} counts
     * itself and vanilla's formula must not add again (Celestial Bane).
     */
    public static final class NotAShot implements LootItemCondition {
        public static final NotAShot INSTANCE = new NotAShot();
        public static final MapCodec<NotAShot> CODEC = MapCodec.unit(INSTANCE);

        private NotAShot() {}

        @Override
        public LootItemConditionType getType() {
            return NOT_A_SHOT.get();
        }

        @Override
        public boolean test(LootContext context) {
            return of(context.getParamOrNull(LootContextParams.DIRECT_ATTACKING_ENTITY)) == null;
        }
    }

    public static final DeferredHolder<LootItemConditionType, LootItemConditionType> NOT_A_SHOT =
            CAReg.LOOT_CONDITIONS.register("not_a_shot", () -> new LootItemConditionType(NotAShot.CODEC));
}
