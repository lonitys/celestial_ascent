package com.celestialascent.abyss;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.ArmorAbility;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.armor.ArmorStages;
import com.celestialascent.armor.PlayerFx;
import com.celestialascent.armor.PlayerStamps;
import com.celestialascent.armor.SetId;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.OneShotCap;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.core.CAReg;
import com.celestialascent.core.Fx2;
import com.celestialascent.empire.ImperialAbilities;
import com.celestialascent.evolution.build.BuildEvents;
import com.celestialascent.stars.StellarAbilities;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.TitanAbilities;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.payload.SyncAttachmentsPayload;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Ascendant set: everything the ladder offers. Creative flight and stat bonuses are attribute
 * modifiers (see Abyss.init); this class adds immunities, sustenance and every lower-set ability:
 * all four titan elements at level II, ender blink, star glide/regeneration/night vision, void safety.
 * Its own stage IV and V abilities: the Crown (other players near the wearer deal +10 %) and the Four Seals (four hits
 * absorbed, each seal back 30 s after); the lower sets' stage IV and V abilities never reach it (they check the worn set).
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public class AscendantAbilities implements ArmorAbility {
    /** Crown (set stage IV): its reach and factor. */
    public static final double CROWN_RADIUS = 8;
    public static final float CROWN_FACTOR = 1.1f;
    /** The Crown's spark on a boosted hit: at most one per ally every this many ticks, and its colour (a deep gold). */
    public static final int SPARK_GAP = 20;
    public static final int SPARK_COLOR = 0xFFB52E;
    /** The spark's shape and life (ticks): a small crown of this many points of gold light, round a gold core ({@link #spark}). */
    public static final int SPARK_POINTS = 5;
    public static final int SPARK_TICKS = 12;
    /** The crown's points: their foot's and tip's distance from the head's middle, their height, their radius at foot and tip. */
    private static final double POINT_FOOT = 0.24, POINT_TIP = 0.3, POINT_HEIGHT = 0.36, POINT_RADIUS = 0.06, TIP_RADIUS = 0.015;
    /** Each ally's last Crown spark (its gap). */
    private static final PlayerStamps LAST_SPARK = new PlayerStamps();
    /** Four Seals (set stage V): each seal's recharge after it is spent (ticks: 30 s). */
    public static final int SEAL_RECHARGE = 600;
    private static final int SEAL_COLOR = 0xFFF2C0;
    /**
     * The ready seals of a player, a bit each (realms ELEMENTS, ENDER, STARS, VOID: bits 0 to 3), synced to the players who see
     * it (client.FourSealsLayer draws them); not saved: the server's state is {@link #SPENT}. A player holds it only while it
     * has ready seals ({@link #syncSeals} removes it at 0, {@link #onUnequip} too), and a player without the attachment
     * channel not across a change of dimension ({@link #beforeTravel}): NeoForge's initial sync (login, respawn, a change of
     * dimension) sends every synced attachment a player holds without asking {@link #seesSeals}.
     */
    public static final Supplier<AttachmentType<Integer>> FOUR_SEALS = CAReg.ATTACHMENTS.register("four_seals",
            () -> AttachmentType.builder(() -> 0).sync(AscendantAbilities::seesSeals, ByteBufCodecs.VAR_INT).build());
    /**
     * When each of a player's four seals was last spent, one stamp set per seal (bit i: SPENT[i]): a seal is ready with no
     * stamp, or {@link #SEAL_RECHARGE} ticks after its stamp. Another world's later stamp counts as none, and a logout
     * clears them (PlayerStamps).
     */
    private static final PlayerStamps[] SPENT = {new PlayerStamps(), new PlayerStamps(), new PlayerStamps(), new PlayerStamps()};
    /**
     * Vanilla's hurt cooldown (LivingEntity.hurt): for this many ticks after a hit lands, while the victim's invulnerableTime
     * is above it, a hit no bigger than that one is dropped and a bigger one lands only its excess.
     */
    public static final int HURT_COOLDOWN = 10;
    /**
     * When a seal last took a hit, per player: the seals' record ({@link #ABSORBED}) belongs to vanilla's hurt cooldown that
     * hit opened or fell in, and lasts as long as it does: it ends ({@link #forget}) with every hit that comes out of a
     * cooldown, as vanilla opens a cooldown of its own with that hit.
     */
    private static final PlayerStamps ABSORBED_AT = new PlayerStamps();
    /**
     * The seals' record, per player: D = W - L, how much more vanilla's hurt cooldown would hold than it does, where W is
     * what vanilla's lastHurt would be had the seal let its hit land and L what it is, both as vanilla compares
     * ({@link #asVanillaCompares}: after the helmet cut). A seal that takes {@code taken} of a hit A records
     * min(taken, A - held), compared as vanilla compares, held being vanilla's lastHurt in a cooldown and 0 out of one (its
     * cooldown starts anew). A later hit B in the record's cooldown loses D, so vanilla lands B - W, what it would have
     * landed against W; a landed hit raises W and L alike, so D holds for the whole cooldown. Cleared with the record
     * ({@link #forget}) and at logout ({@link #onLogout}).
     */
    private static final Map<UUID, Float> ABSORBED = new HashMap<>();
    /** Vanilla's cut of a hit that damages the helmet (an anvil, a falling block, a stalactite) while one is worn. */
    private static final float HELMET_CUT = 0.75f;
    /**
     * The Crown's last answer ({@link #crownWearer}): the hit's source (by identity), its tick and its wearer. A hit on a mod
     * boss asks for it in the boss's hurt (BossCounters.bossHit) and again once it landed ({@link #crownSpark}). The answer
     * depends only on the source's attacker (the ally) and the world, never on the victim, so a source that serves more
     * than one hit in its tick (a sweep: Player.attack reuses one source for every target) is answered right too; an answer
     * counts only within its tick. Cleared when the server stops ({@link #onServerStopped}).
     */
    private static @Nullable DamageSource askedSource;
    private static long askedAt;
    private static @Nullable ServerPlayer askedWearer;

    private final TitanAbilities titan = new TitanAbilities() {
        @Override
        public Map<Element, Integer> levels(ServerPlayer p) {
            Map<Element, Integer> all = new EnumMap<>(Element.class);
            for (Element e : Element.values()) all.put(e, 2);
            return all;
        }
    };
    private final ImperialAbilities imperial = new ImperialAbilities();
    private final StellarAbilities stellar = new StellarAbilities();
    private final VoidAbilities voidSet = new VoidAbilities();
    private final List<ArmorAbility> parts = List.of(titan, stellar, voidSet);

    /**
     * To whom the seals sync: every player whose connection has NeoForge's attachment channel (a real client). A connection
     * without it (the GameTests' players) would make NeoForge's send throw ("may not be sent to the client"), and a fake
     * player's has no channel to ask. It covers updates only: NeoForge's initial sync (login, respawn, a change of dimension)
     * sends every synced attachment a player holds without asking, so a GameTest player holds this one only while it has
     * ready seals, and drops it before a change of dimension ({@link #beforeTravel}).
     */
    private static boolean seesSeals(IAttachmentHolder holder, ServerPlayer to) {
        return !(to instanceof FakePlayer) && to.connection != null && to.connection.hasChannel(SyncAttachmentsPayload.TYPE);
    }

    /** Damage the Ascendant set ignores completely: refused before it is taken ({@link #invulnerableTo}). */
    public static boolean immune(DamageSource src) {
        return src.is(DamageTypeTags.IS_FIRE) || src.is(DamageTypeTags.IS_FALL) || src.is(DamageTypeTags.IS_DROWNING)
                || src.is(DamageTypeTags.IS_FREEZING) || src.is(DamageTypes.WITHER) || src.is(DamageTypes.IN_WALL)
                || src.is(DamageTypes.FELL_OUT_OF_WORLD) || src.is(DamageTypes.STARVE);
    }

    @Override
    public void tick(ServerPlayer p) {
        for (ArmorAbility a : parts) a.tick(p);
        syncSeals(p);
        p.getFoodData().setFoodLevel(20);
        p.getFoodData().setSaturation(Math.max(p.getFoodData().getSaturationLevel(), 10f));
        if (p.tickCount % 40 == 0) {
            p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, 1, true, false, true));
            if (ArmorStages.setStage(p) >= 3) {
                // Set stage III: allies close by regenerate too.
                for (var ally : p.level().getEntitiesOfClass(ServerPlayer.class, p.getBoundingBox().inflate(8), o -> o != p && o.isAlive())) {
                    ally.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, 0, true, true, true));
                }
            }
        }
    }

    // ------------------------------------------------------------------ Four Seals (set stage V)

    /** Whether the player's seal {@code seal} (0 to 3) is ready at {@code now}: never spent, or {@link #SEAL_RECHARGE} ticks after. */
    private static boolean ready(ServerPlayer p, int seal, long now) {
        return SPENT[seal].ready(p, now, SEAL_RECHARGE);
    }

    /**
     * The synced mask of ready seals: a bit per ready seal while a worn Ascendant set is at set stage V; no attachment at
     * all at 0 (see {@link #FOUR_SEALS}). Reads with getExistingData: getData would store the default on every wearer.
     */
    static void syncSeals(ServerPlayer p) {
        int mask = 0;
        if (ArmorSets.fullSet(p) == SetId.ASCENDANT && ArmorStages.setStage(p) >= 5) {
            long now = p.level().getGameTime();
            for (int i = 0; i < 4; i++) if (ready(p, i, now)) mask |= 1 << i;
        }
        if (p.getExistingData(FOUR_SEALS).orElse(0) == mask) return;
        if (mask == 0) p.removeData(FOUR_SEALS);
        else p.setData(FOUR_SEALS, mask);
    }

    /** How much of a hit a seal takes: a boss-side hit's at most its one-shot cap (OneShotCap.rowOf, capOf), any other whole. */
    public static float absorbs(DamageSource src, float amount) {
        BossReference.Row row = OneShotCap.rowOf(src);
        return row == null ? amount : Math.min(amount, (float) OneShotCap.capOf(row));
    }

    /**
     * Whether a hit comes from another entity than {@code p}: its attacker, else what dealt it directly (a projectile, a
     * hazard), set and not {@code p}. A boss's hazard names the boss. Fall, fire and lava, poison, wither, drowning,
     * suffocation and cactus name no one; the wearer's own explosions, arrows and pearls name the wearer.
     */
    public static boolean fromAnother(ServerPlayer p, DamageSource src) {
        Entity by = src.getEntity() != null ? src.getEntity() : src.getDirectEntity();
        return by != null && by != p;
    }

    /**
     * A hit's amount as vanilla's hurt cooldown compares it with lastHurt (LivingEntity.hurt): after its cut by a worn
     * helmet ({@link #HELMET_CUT}) for a hit that damages the helmet.
     */
    static float asVanillaCompares(ServerPlayer p, DamageSource src, float amount) {
        return src.is(DamageTypeTags.DAMAGES_HELMET) && !p.getItemBySlot(EquipmentSlot.HEAD).isEmpty() ? amount * HELMET_CUT : amount;
    }

    /**
     * Whether a hit of {@code amount} comes in the player's hurt cooldown and still lands, for what it has over the hit the
     * cooldown holds: compared as vanilla compares it, it is bigger than vanilla's lastHurt and what a seal took of a hit in
     * that cooldown ({@link #ABSORBED}, which {@link #seals} takes off it). A query (evolution.build.BuildEvents.dodgeInCooldown).
     */
    public static boolean landsInCooldown(ServerPlayer p, DamageSource src, float amount) {
        if (src.is(DamageTypeTags.BYPASSES_COOLDOWN) || p.invulnerableTime <= HURT_COOLDOWN) return false;
        float sealed = ABSORBED_AT.within(p, p.level().getGameTime(), HURT_COOLDOWN) ? ABSORBED.getOrDefault(p.getUUID(), 0f) : 0;
        return asVanillaCompares(p, src, amount) - sealed > p.lastHurt;
    }

    /** Ends the seals' record of a hit ({@link #ABSORBED_AT}, {@link #ABSORBED}): its cooldown is over. */
    private static void forget(ServerPlayer p) {
        ABSORBED_AT.clear(p);
        ABSORBED.remove(p.getUUID());
    }

    /**
     * Four Seals: a ready seal takes a hit from another entity ({@link #fromAnother}) by lowering its amount
     * ({@link #absorbs}), never cancelling it; LOW, after the one-shot cap (HIGH) and the player's defences (NORMAL). The
     * incoming-damage event fires before vanilla's shield and hurt cooldown, so a seal spends nothing vanilla would drop:
     * <ul>
     * <li>a hit a raised shield blocks is the shield's;</li>
     * <li>in the cooldown of a hit a seal took (while vanilla's invulnerableTime is above {@link #HURT_COOLDOWN}), a later
     * hit loses the seals' record ({@link #ABSORBED}) and is left to vanilla, which lands what it would have landed had the
     * seal let the first hit land;</li>
     * <li>in a cooldown a landed hit opened (a fixed cost, a hit of no one, any hit with every seal spent), a hit vanilla
     * drops (no bigger than its lastHurt, compared as vanilla compares) spends none, and a bigger one spends a seal;</li>
     * <li>a hit out of a cooldown, a 0-amount one too, ends the record ({@link #forget}): vanilla opens a cooldown of its
     * own with it.</li>
     * </ul>
     * The same exceptions as the stage ward: damage that bypasses invulnerability, and fixed costs that bypass effects (the
     * Zenith fall rescue), pass. The seal is spent and back {@link #SEAL_RECHARGE} ticks later; a spent seal flashes.
     *
     * <p>A dodge of the player's build in the cooldown comes first, as this listener's first line (BuildEvents.dodgeInCooldown):
     * it leaves an amount of 0, which spends no seal. It is asked here and nowhere earlier because only here the amount is the
     * one vanilla compares with its lastHurt: the stage ward, the build's ward and the Tide weapon's flat damage on a wet
     * target all change it at NORMAL, in no set order.
     */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void seals(LivingIncomingDamageEvent e) {
        BuildEvents.dodgeInCooldown(e);
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        DamageSource src = e.getSource();
        long now = p.level().getGameTime();
        boolean cooling = !src.is(DamageTypeTags.BYPASSES_COOLDOWN) && p.invulnerableTime > HURT_COOLDOWN;
        if (!cooling) forget(p); // vanilla's cooldown starts anew with this hit (a 0-amount one too)
        if (e.getAmount() <= 0) return;
        if (cooling && ABSORBED_AT.within(p, now, HURT_COOLDOWN)) {
            // the record is in vanilla's compare space: this hit loses it there, so before its helmet cut it loses D / cut
            e.setAmount(Math.max(0, e.getAmount() - ABSORBED.getOrDefault(p.getUUID(), 0f) / asVanillaCompares(p, src, 1f)));
            return;
        }
        if (cooling && asVanillaCompares(p, src, e.getAmount()) <= p.lastHurt) return; // vanilla's own cooldown drops it
        if (src.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || src.is(DamageTypeTags.BYPASSES_EFFECTS) || !fromAnother(p, src)) return;
        if (ArmorSets.fullSet(p) != SetId.ASCENDANT || ArmorStages.setStage(p) < 5 || p.isDamageSourceBlocked(src)) return;
        int seal = -1;
        for (int i = 0; i < 4 && seal < 0; i++) if (ready(p, i, now)) seal = i;
        if (seal < 0) return;
        float taken = absorbs(src, e.getAmount());
        float held = cooling ? p.lastHurt : 0; // what vanilla's cooldown holds before this hit (out of one it starts anew)
        SPENT[seal].stamp(p, now);
        ABSORBED_AT.stamp(p, now);
        ABSORBED.put(p.getUUID(), Math.min(asVanillaCompares(p, src, taken), asVanillaCompares(p, src, e.getAmount()) - held));
        e.setAmount(e.getAmount() - taken);
        syncSeals(p);
        PlayerFx.send(p, Fx2.dome(p.position().add(0, 1, 0), 1.1, 8).material(Fx2.Material.LIGHT).color(SEAL_COLOR).with(Fx2.FLASH));
    }

    /**
     * Before a player changes dimension: NeoForge's initial sync after the change sends every synced attachment the player
     * holds without asking {@link #seesSeals}, which throws for a connection without the attachment channel (the GameTests'
     * players). Such a player's seals come off first; its next tick's {@link #syncSeals} sets them again. A real client
     * keeps them: the sync sends them on.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void beforeTravel(EntityTravelToDimensionEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && e.getDimension() != p.level().dimension() && p.hasData(FOUR_SEALS)
                && !seesSeals(p, p)) p.removeData(FOUR_SEALS);
    }

    /** A player who logs out leaves no absorbed amount behind (its stamps go with PlayerStamps). */
    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        ABSORBED.remove(e.getEntity().getUUID());
    }

    /** The Crown's last answer holds a player and a source of the stopped server: let them go. */
    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent e) {
        askedSource = null;
        askedWearer = null;
    }

    // ------------------------------------------------------------------ Crown (set stage IV)

    /**
     * Whose Crown a hit takes: a living, not spectating player in a worn Ascendant set at set stage IV or more within
     * {@link #CROWN_RADIUS} blocks of the hit's source, the source being another player (the first such wearer: the Crown
     * counts once, however many wear it), else null. Damage that bypasses invulnerability takes none, nor a fake player's
     * (NeoForge's FakePlayer: a machine's, a block's) hit. Worked out once per hit: a second ask for the same source within
     * its tick is the first one's answer ({@link #askedSource}).
     */
    static @Nullable ServerPlayer crownWearer(DamageSource src) {
        if (src.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || !(src.getEntity() instanceof ServerPlayer ally) || ally instanceof FakePlayer) {
            return null;
        }
        long now = ally.level().getGameTime();
        if (src == askedSource && now == askedAt) return askedWearer;
        ServerPlayer found = null;
        for (ServerPlayer q : ally.serverLevel().players()) {
            if (q != ally && q.isAlive() && !q.isSpectator() && q.distanceToSqr(ally) <= CROWN_RADIUS * CROWN_RADIUS
                    && ArmorSets.fullSet(q) == SetId.ASCENDANT && ArmorStages.setStage(q) >= 4) {
                found = q;
                break;
            }
        }
        askedSource = src;
        askedAt = now;
        askedWearer = found;
        return found;
    }

    /**
     * The Crown's factor on a hit: {@link #CROWN_FACTOR} when it takes a wearer's Crown ({@link #crownWearer}), else 1.
     * weapons.BossCounters.bossHit multiplies a mod boss's hit by it before the boss's 8 % cap; {@link #crown} raises every
     * other victim's but a player's. A query: it sends nothing.
     */
    public static float crownFactor(DamageSource src) {
        return crownWearer(src) == null ? 1f : CROWN_FACTOR;
    }

    /**
     * The Crown on everything but a player: a mod boss already took the factor inside its hurt (BossCounters.bossHit, before
     * its 8 % cap), every other victim takes it here.
     */
    @SubscribeEvent
    public static void crown(LivingIncomingDamageEvent e) {
        LivingEntity victim = e.getEntity();
        if (victim instanceof Player || victim instanceof CelestialBoss || victim.level().isClientSide) return;
        if (crownWearer(e.getSource()) != null) e.setAmount(e.getAmount() * CROWN_FACTOR);
    }

    /**
     * A boosted hit's spark ({@link #spark}), once it landed: LivingDamageEvent.Post fires in actuallyHurt, past the hurt
     * cooldown and the shield, and the hit took health or absorption. On everything but a player, a mod boss too.
     */
    @SubscribeEvent
    public static void crownSpark(LivingDamageEvent.Post e) {
        LivingEntity victim = e.getEntity();
        if (victim instanceof Player || victim.level().isClientSide) return;
        if (e.getNewDamage() + e.getReduction(DamageContainer.Reduction.ABSORPTION) <= 0) return;
        ServerPlayer wearer = crownWearer(e.getSource());
        if (wearer != null && e.getSource().getEntity() instanceof ServerPlayer ally) spark(wearer, ally, victim);
    }

    /**
     * The Crown's look: a small gold spark over a boosted hit's target's head, at most once every {@link #SPARK_GAP} ticks per
     * ally: a crown of {@link #SPARK_POINTS} short points of gold light round a short gold core, {@link #SPARK_TICKS} long.
     * Its owner entity is the wearer, so the wearer and every player who sees the wearer get it; never the target, whose
     * own effects (a boss's) the client keys by that entity too, nor the ally, whom the wearer's watchers need not track.
     */
    static void spark(ServerPlayer wearer, ServerPlayer ally, LivingEntity target) {
        long now = ally.level().getGameTime();
        if (!LAST_SPARK.ready(ally, now, SPARK_GAP)) return;
        LAST_SPARK.stamp(ally, now);
        // On the target's head, where its body hides none of it: the points stand round it, a little outward, one over its
        // face, and the core in their middle. Each is a tube of light, rising over the spark's first ticks and draining over
        // its last: by day a light tube lays a band of its colour under its glow, so the gold holds against a bright sky,
        // where a beam's core and a rim of light turn white. No band at their heads (a light tube's is near white).
        Vec3 top = target.position().add(0, target.getBbHeight() + 0.02, 0);
        double face = Math.toRadians(target.getYRot());
        for (int k = 0; k < SPARK_POINTS; k++) {
            double a = face + k * 2 * Math.PI / SPARK_POINTS, x = -Math.sin(a), z = Math.cos(a);
            PlayerFx.send(wearer, Fx2.tube(top.add(x * POINT_FOOT, 0, z * POINT_FOOT), top.add(x * POINT_TIP, POINT_HEIGHT, z * POINT_TIP),
                    POINT_RADIUS, SPARK_TICKS).inner(TIP_RADIUS).material(Fx2.Material.LIGHT).color(SPARK_COLOR).with(Fx2.NO_BAND));
        }
        PlayerFx.send(wearer, Fx2.tube(top, top.add(0, 0.16, 0), 0.1, SPARK_TICKS).inner(0.06)
                .material(Fx2.Material.LIGHT).color(SPARK_COLOR).with(Fx2.NO_BAND));
    }

    /** Tests: the ally's last Crown spark, put at {@code at} (the spark's own stamp, nothing else). */
    public static void sparkedAt(ServerPlayer ally, long at) {
        LAST_SPARK.stamp(ally, at);
    }

    @Override
    public void onHurt(ServerPlayer p, LivingIncomingDamageEvent e) {
        titan.onHurt(p, e);
    }

    /**
     * Its immunities ({@link #immune}) and the Void set's dash. A cancelled incoming-damage event would leave each refused
     * hit on NeoForge's damage stack (lava hurts every tick). Only a query, as it may be asked more than once: the void
     * rescue is the Void set's own tick, once the wearer is below the world.
     */
    @Override
    public boolean invulnerableTo(ServerPlayer p, DamageSource source) {
        return immune(source) || voidSet.invulnerableTo(p, source);
    }

    @Override
    public void onAttack(ServerPlayer p, LivingEntity target, LivingIncomingDamageEvent e) {
        if (!target.fireImmune()) target.igniteForSeconds(3);
    }

    @Override
    public void onKey(ServerPlayer p, int key) {
        if (key == 0) {
            if (p.isShiftKeyDown()) voidSet.onKey(p, 0);
            else imperial.onKey(p, 0);
        } else {
            stellar.onKey(p, key);
        }
    }

    @Override
    public void onUnequip(ServerPlayer p) {
        for (ArmorAbility a : parts) a.onUnequip(p);
        if (p.hasData(FOUR_SEALS)) p.removeData(FOUR_SEALS);
    }
}
