package com.celestialascent.ascendant;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.effects.GroundedEffect;
import com.celestialascent.trial.ArenaKind;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialRuns;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForgeMod;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The bound sky (B3a decision G): one idempotent server check per player and tick. Bound = active in a run whose arena
 * is a Zenith one (his own fight, or the Great Rush's last act) and in it, neither creative nor spectator, his sky not
 * free yet (the break's beat at tick 100, {@code FirstAscendant.skyFree}; or he has not come yet), the fight not over
 * (his death and the return free the sky: spec §2.5, "the fight's end").
 * Bound: a transient {@code -1 ADD_MULTIPLIED_TOTAL} on CREATIVE_FLIGHT (it overrides every set's flight without touching
 * their modifiers), and any flight or glide stopped (GroundedEffect.stopFlight); not bound: the modifier goes. So every way
 * out (death, the return, a logout, the run's end) releases at once, and a login never carries it (transient).
 */
public final class SkyBinding {
    private SkyBinding() {}

    public static final ResourceLocation MODIFIER = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "zenith_bound_sky");
    /** At most one sky line per player in this many ticks. */
    public static final int MESSAGE_GAP = 40;
    private static final Set<UUID> BOUND = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, Long> TOLD = new ConcurrentHashMap<>();
    /**
     * Players the GameTests bind as a run in the Zenith binds them (the air perks' checks without a real run): bound after
     * the creative and spectator check, as every bound player is. Empty outside the tests, which add their player and take
     * it out again in a finally; read in development only, so a production server never consults it.
     */
    public static final Set<UUID> BOUND_FOR_TESTS = ConcurrentHashMap.newKeySet();

    public static void tick(ServerPlayer p) {
        AttributeInstance flight = p.getAttribute(NeoForgeMod.CREATIVE_FLIGHT);
        if (flight == null) return;
        if (!bound(p)) {
            if (flight.getModifier(MODIFIER) != null) flight.removeModifier(MODIFIER);
            BOUND.remove(p.getUUID());
            return;
        }
        if (flight.getModifier(MODIFIER) == null) {
            flight.addTransientModifier(new AttributeModifier(MODIFIER, -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        boolean stopped = GroundedEffect.stopFlight(p);
        boolean fresh = BOUND.add(p.getUUID());
        if (fresh || stopped) tell(p);
    }

    public static boolean bound(ServerPlayer p) {
        if (p.isCreative() || p.isSpectator()) return false;
        if (!FMLEnvironment.production && BOUND_FOR_TESTS.contains(p.getUUID())) return true;
        TrialRun run = TrialRuns.get(p.server).runOf(p.getUUID()); // only a run the player is active in
        if (run == null || run.arena().kind() != ArenaKind.ZENITH) return false; // his fight, or a rush's last act in the Zenith
        // The fight's end frees the sky (spec §2.5): his death noted (also in the tick between his removal and the
        // return), or the return; before he has come (the arrival) the sky stays bound.
        if (run.phase() == TrialRun.Phase.RETURNING || run.deathTick() >= 0) return false;
        if (!p.level().dimension().equals(run.arena().level()) || !run.arena().inside(p.position())) return false;
        ServerLevel level = p.server.getLevel(run.arena().level());
        CelestialBoss boss = level == null ? null : run.currentBoss(level);
        return boss == null || (!boss.isDeadOrDying() && !(boss instanceof FirstAscendant k && k.skyFree()));
    }

    private static void tell(ServerPlayer p) {
        long now = p.serverLevel().getGameTime();
        Long last = TOLD.get(p.getUUID());
        if (last != null && now - last < MESSAGE_GAP && now >= last) return;
        TOLD.put(p.getUUID(), now);
        p.displayClientMessage(Component.translatable("message.celestialascent.zenith.sky_bound")
                .withColor(CelestialBoss.accentColor("first_ascendant")), true);
    }

    /** Forgets a player (logout). */
    public static void forget(UUID id) {
        BOUND.remove(id);
        TOLD.remove(id);
    }
}
