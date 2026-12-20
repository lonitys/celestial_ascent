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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * The Imperial set's Afterimage (set stage IV, spec §2.2): an Ender image a blink leaves where it started, for
 * {@link #LIFE} ticks. Each tick, every monster within {@link #LURE_RADIUS} blocks that targets its owner targets the image
 * instead, a boss's minions too (it is a decoy, {@link #decoy}: boss.BossMinion takes it); bosses keep their target
 * ({@link AbilityTargets#boss}), and the Wither, which picks any living thing, never picks it ({@link #attackable}).
 * Nothing hurts it, not even /kill (a kill is a hurt), and nothing can pick it: it ends only with its life or its owner.
 * It is never saved. Its look is a violet nebula pillar ({@link PlayerFx}); its renderer draws nothing else.
 */
public class Afterimage extends LivingEntity implements PlayerAlly {
    /** Its life in ticks: 3 s. */
    public static final int LIFE = 60;
    /** How far from it a monster is lured. */
    public static final double LURE_RADIUS = 16;
    public static final int COLOR = 0xB57CFF;

    private @Nullable UUID owner;
    private int life = LIFE;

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
        PlayerFx.send(owner, Fx2.volume(owner.position(), 0.45, 1.9, LIFE).material(Fx2.Material.NEBULA).color(COLOR));
        return image;
    }

    /** Its owner and its spot: where the owner stands, facing as it does. */
    public void setUp(ServerPlayer owner) {
        this.owner = owner.getUUID();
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
        if (o == null || --life <= 0) {
            discard();
            return;
        }
        List<Mob> lured = sl.getEntitiesOfClass(Mob.class, getBoundingBox().inflate(LURE_RADIUS),
                m -> m.isAlive() && m.getTarget() == o && !AbilityTargets.boss(m));
        for (Mob m : lured) m.setTarget(this);
    }

    /** Tests: its life shortened. */
    public void setLifeLeft(int ticks) {
        life = ticks;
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

    @Override
    public boolean isPushable() {
        return false;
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
