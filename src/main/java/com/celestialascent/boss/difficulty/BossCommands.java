package com.celestialascent.boss.difficulty;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * {@code /celestialascent boss info} (operators, also in production): for the nearest boss within {@link #RANGE} blocks
 * (a main boss before a minor one), the preset and values, its Ascension tier (B2a), each participant's scores and ratios,
 * the multipliers and the safety net's window. Server side.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class BossCommands {
    private BossCommands() {}

    /** How far the command looks for a boss (blocks). */
    public static final double RANGE = 128;

    @SubscribeEvent
    public static void register(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("celestialascent").requires(s -> s.hasPermission(2))
                .then(Commands.literal("boss").requires(s -> s.hasPermission(2)).then(Commands.literal("info").executes(ctx -> info(ctx.getSource())))));
    }

    public static int info(CommandSourceStack src) {
        CelestialBoss boss = nearest(src.getLevel(), src.getPosition());
        if (boss == null) {
            Vec3 at = src.getPosition();
            src.sendFailure(Component.literal(String.format(java.util.Locale.ROOT, "No Celestial Ascent boss within %d blocks of %d %d %d in %s",
                    (int) RANGE, (int) Math.floor(at.x), (int) Math.floor(at.y), (int) Math.floor(at.z), src.getLevel().dimension().location())));
            return 0;
        }
        for (Component line : BossInfo.lines(boss)) src.sendSuccess(() -> line, false);
        return 1;
    }

    /** The nearest boss that is not a minor one (a Colossus's guard); only if there is none, the nearest minor boss. */
    static CelestialBoss nearest(ServerLevel level, Vec3 at) {
        CelestialBoss best = null;
        double bestDistance = Double.MAX_VALUE;
        for (CelestialBoss b : level.getEntitiesOfClass(CelestialBoss.class, new AABB(at, at).inflate(RANGE), CelestialBoss::isAlive)) {
            double d = b.distanceToSqr(at);
            if (best == null || (best.minorBoss() && !b.minorBoss()) || (best.minorBoss() == b.minorBoss() && d < bestDistance)) {
                bestDistance = d;
                best = b;
            }
        }
        return best;
    }
}
