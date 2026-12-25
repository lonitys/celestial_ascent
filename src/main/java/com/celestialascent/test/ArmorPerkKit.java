package com.celestialascent.test;

import com.celestialascent.empire.Empire;
import com.celestialascent.empire.SentinelConstruct;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;

/** The armour perks' tests (helmet, chestplate, leggings, boots): targets that hold still, the health a hit takes. */
final class ArmorPerkKit {
    private ArmorPerkKit() {}

    /** A zombie that stands still, without its natural armour, so the damage a hit deals reads plainly. */
    static Zombie zombie(GameTestHelper h, BlockPos rel) {
        Zombie z = h.spawn(EntityType.ZOMBIE, rel);
        z.setNoAi(true);
        z.getAttribute(Attributes.ARMOR).setBaseValue(0);
        return z;
    }

    /** A Sentinel Construct that stands still, its intro over: a boss for the limits (AbilityTargets.boss) and for bossHit. */
    static SentinelConstruct boss(GameTestHelper h, BlockPos rel) {
        SentinelConstruct b = h.spawn(Empire.SENTINEL.get(), rel);
        b.setNoAi(true);
        b.skipIntro();
        return b;
    }

    /** The health {@code p} loses to one hit of {@code src}, from full health, its hurt cooldown cleared first. */
    static float lost(ServerPlayer p, DamageSource src, float amount) {
        return lost(p, p.getMaxHealth(), src, amount);
    }

    /** The health {@code p} loses to one hit of {@code src}, from {@code health}, its hurt cooldown cleared first. */
    static float lost(ServerPlayer p, float health, DamageSource src, float amount) {
        p.setHealth(health);
        p.invulnerableTime = 0;
        float before = p.getHealth();
        p.hurt(src, amount);
        return before - p.getHealth();
    }

    /** The health {@code target} loses to one melee hit of {@code p} (BuildTestKit.meleeHit), its hurt cooldown cleared first. */
    static float struck(ServerPlayer p, LivingEntity target, float amount) {
        target.invulnerableTime = 0;
        float before = target.getHealth();
        BuildTestKit.meleeHit(p, target, amount);
        return before - target.getHealth();
    }
}
