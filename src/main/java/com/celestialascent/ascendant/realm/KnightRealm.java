package com.celestialascent.ascendant.realm;

import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.Hazard;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * One of the First Ascendant's four realms (spec §2.2; decisions E4b, E7, E8): its arena, its signature and its two
 * moves. The knight keeps one of each for his whole life and runs what every realm shares (FirstAscendant): the realm of
 * his phase is set up on his first AI tick outside a scene ({@link #setUp}), its signature ticks while it stands and he
 * does not hold it ({@link #tick}), and at the next TRANSITION the shared teardown ends it: the realm's epoch stops every
 * beat it scheduled, its lingering zones and warnings go, every realm tag is restored. Each realm resets its own state at
 * its setup. Its moves are registered with his attacks once ({@link #registerMoves}), each allowed in the realm's phase.
 * <p>The realms are made in the knight's {@code registerAttacks}, which the framework's constructor calls before his own
 * fields are initialised: a realm's constructor only stores {@link #host} and its {@link #key()}, and never calls the
 * host or caches anything of the host's state (his motion, his damage clock, his strikes record), which is not there yet
 * or is replaced right after.
 */
public abstract class KnightRealm {
    /** The knight whose realm it is. */
    protected final RealmHost host;
    private final String key;

    protected KnightRealm(RealmHost host, String key) {
        this.host = host;
        this.key = key;
    }

    /** The name of its own compound in the saved {@code Realm} compound ({@link #save}). */
    public final String key() {
        return key;
    }

    /** Its two moves, added to {@code attacks} in their order. */
    public abstract void registerMoves(List<BossAttack> attacks);

    /**
     * The realm set up, its clock already running: its arena, its hint. {@code saved} is its own compound of the saved
     * realm after a reload ({@link #save}), else null.
     */
    public abstract void setUp(@Nullable CompoundTag saved);

    /** One tick of its signature while it stands, on its clock ({@link RealmHost#realmTicks}). */
    public abstract void tick(@Nullable LivingEntity target);

    /** What a reload needs to raise it again ({@link #setUp}), saved under {@link #key}; null for nothing. */
    public @Nullable CompoundTag save() {
        return null;
    }

    /**
     * The life to start a lingering zone with ({@link Hazard#start}) that pulses on the one clock every
     * {@link AscendantDamage#DOT_GATE} ticks for {@code ticks}: one tick more, since a Hazard pulses only at the ticks
     * below its life, so the pulse at {@code ticks} comes too and the zone pulses ticks / 20 times, one pulse a second as
     * decision E5's table counts them: the beam's afterglow (40 ticks) twice, 60 at tier IV three times; the magma patch
     * (120) six times, 180 at tier IV nine; a void hole's edge as the patch.
     */
    static int pulsedFor(int ticks) {
        return ticks + 1;
    }
}
