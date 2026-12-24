package com.celestialascent.boss.ascension;

import com.celestialascent.boss.CelestialBoss;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** The start of a tier V boss's rage (B2a spec §1): a roar and a ring of red at its feet, once. */
public final class Rage {
    private Rage() {}

    /** The rage's red (0xRRGGBB): the custom bar's fill (BossBarOverlay) and the burst. */
    public static final int RED = 0xE0302A;

    public static void start(CelestialBoss boss, ServerLevel sl) {
        boss.playSound(SoundEvents.RAVAGER_ROAR, 3f, 0.6f);
        Vec3 c = boss.position();
        double r = boss.getBbWidth() / 2 + 1.0;
        DustParticleOptions red = new DustParticleOptions(new Vector3f(((RED >> 16) & 255) / 255f, ((RED >> 8) & 255) / 255f,
                (RED & 255) / 255f), 2.0f);
        int n = 24 + (int) (r * 6);
        for (int k = 0; k < n; k++) {
            double a = Math.PI * 2 * k / n;
            sl.sendParticles(red, c.x + Math.cos(a) * r, c.y + 0.3, c.z + Math.sin(a) * r, 1, 0.05, 0.3, 0.05, 0);
        }
        sl.sendParticles(ParticleTypes.ANGRY_VILLAGER, c.x, c.y + boss.getBbHeight() + 0.5, c.z, 3, 0.6, 0.2, 0.6, 0);
    }
}
