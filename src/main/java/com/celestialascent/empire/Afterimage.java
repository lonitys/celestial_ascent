package com.celestialascent.empire;

import com.celestialascent.armor.AbilityTargets;
import com.celestialascent.armor.PlayerAlly;
import com.celestialascent.armor.PlayerFx;
import com.celestialascent.core.Fx2;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * The Imperial set's Afterimage (set stage IV, spec §2.2): an Ender image a blink leaves where it started, at most once
 * every {@link ImperialAbilities#IMAGE_GAP} ticks, for {@link #LIFE} ticks of game time (a chunk that stops ticking keeps
 * none for later). Each tick, every monster within {@link #LURE_RADIUS} blocks that targets its owner targets the image
 * instead, a boss's minions too (it is a decoy, {@link #decoy}: boss.BossMinion takes it). A mob that keeps its target in
 * its brain (a hoglin, zoglin, piglin or breeze) has that memory replaced for the image's life, again whenever its brain
 * picks the owner anew. A piglin's brain keeps only its nearest valid target and drops the image every other tick (so a
 * piglin never turns on the owner while the image lasts, but does not go after the image either), a breeze's now and
 * then. Never the Warden's memory: its anger picks its target. Bosses keep their target ({@link AbilityTargets#boss}),
 * and the Wither, which picks any living thing, never picks it ({@link #attackable}).
 * Nothing hurts it, not even /kill (a kill is a hurt), nothing pushes it, it pushes nothing, an explosion leaves it where it
 * is, and nothing can pick it: it ends only with its life or its owner (logged out, dead, or gone to another level). It is
 * never saved. Its look is a violet pillar of light in nebula dust over a ring glowing lavender ({@link PlayerFx}, see
 * {@link #leave}); its renderer draws nothing else.
 */
public class Afterimage extends LivingEntity implements PlayerAlly {
    /** Its life in ticks: 3 s. */
    public static final int LIFE = 60;
    /** How far from it a monster is lured. */
    public static final double LURE_RADIUS = 16;
    public static final int COLOR = 0xB57CFF;
    /** The Imperial set's ender lavender (its stage V trim): the image's ground ring. */
    private static final int LAVENDER = 0xBF7FF0;
    /** The image's height: a player's, a little over. */
    private static final double HEIGHT = 1.9;

    private @Nullable UUID owner;
    /** The game time it ends at. */
    private long expires;

    public Afterimage(EntityType<? extends Afterimage> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    public static AttributeSupplier.Builder attributes() {
        return LivingEntity.createLivingAttributes().add(Attributes.MAX_HEALTH, 20);
    }

    /** Leaves an image of {@code owner} where it stands now, with its look; returns it. */
    public static Afterimage leave(ServerPlayer owner) {
        Afterimage image = Empire.AFTERIMAGE.get().create(owner.serverLevel());
        image.setUp(owner);
        owner.serverLevel().addFreshEntity(image);
        // Its look, for its whole life and readable by day: a pulsing violet pillar of light at the image's height (a
        // beam: its glow reads against the sky and the ground alike), dense nebula dust around it, and a ring on the
        // ground under it glowing in lavender (a ring of void: it keeps its colour by day, where a ring of light turns pale).
        Vec3 at = owner.position();
        PlayerFx.send(owner, Fx2.beam(at.add(0, 0.05, 0), at.add(0, HEIGHT, 0), 0.55, LIFE).color(COLOR).with(Fx2.PULSE));
        PlayerFx.send(owner, Fx2.stardust(at, 0.55, HEIGHT, LIFE).color(COLOR).density(3));
        PlayerFx.send(owner, Fx2.pool(at, 1.0, LIFE).inner(0.55).material(Fx2.Material.VOID).color(LAVENDER).with(Fx2.RING));
        return image;
    }

    /** Its owner, its spot (where the owner stands, facing as it does) and its life from now. */
    public void setUp(ServerPlayer owner) {
        this.owner = owner.getUUID();
        this.expires = owner.level().getGameTime() + LIFE;
        moveTo(owner.getX(), owner.getY(), owner.getZ(), owner.getYRot(), 0);
    }

    @Override
    public @Nullable UUID allyOwner() {
        return owner;
    }

    /** Monsters take it as a target in its owner's place: a decoy. */
    @Override
    public boolean decoy() {
        return true;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel sl)) return;
        ServerPlayer o = owner == null ? null : (ServerPlayer) sl.getPlayerByUUID(owner);
        long now = sl.getGameTime();
        if (o == null || !o.isAlive() || now >= expires) {
            discard();
            return;
        }
        List<Mob> lured = sl.getEntitiesOfClass(Mob.class, getBoundingBox().inflate(LURE_RADIUS),
                m -> m.isAlive() && m.getTarget() == o && !AbilityTargets.boss(m) && !(m instanceof Warden));
        // A mob that keeps its target in its brain has that memory replaced for the image's life (AbilityTargets.setTarget).
        for (Mob m : lured) AbilityTargets.setTarget(m, this, expires - now);
    }

    /** Tests: its life shortened, to {@code ticks} from now. */
    public void setLifeLeft(int ticks) {
        expires = level().getGameTime() + ticks;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    /** No boss picks it of its own accord either: the Wither's target selector asks this (bosses are never fooled). */
    @Override
    public boolean attackable() {
        return false;
    }

    /** A pure decoy: nothing pushes it ({@link #push}), it pushes nothing (the monsters crowding it, a player walking through). */
    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void pushEntities() {}

    @Override
    public void push(double x, double y, double z) {}

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    /** An explosion leaves it where it is (a lured creeper's blast too). */
    @Override
    public boolean ignoreExplosion(Explosion explosion) {
        return true;
    }

    @Override
    public void knockback(double strength, double x, double z) {}

    @Override
    public boolean canBeAffected(MobEffectInstance effect) {
        return false;
    }

    @Override
    public boolean shouldDropExperience() {
        return false;
    }

    @Override
    protected boolean shouldDropLoot() {
        return false;
    }

    @Override
    public Iterable<ItemStack> getArmorSlots() {
        return List.of();
    }

    @Override
    public ItemStack getItemBySlot(EquipmentSlot slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public void setItemSlot(EquipmentSlot slot, ItemStack stack) {}

    @Override
    public HumanoidArm getMainArm() {
        return HumanoidArm.RIGHT;
    }
}
