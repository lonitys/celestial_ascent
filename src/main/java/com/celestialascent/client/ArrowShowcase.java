package com.celestialascent.client;

import com.celestialascent.armor.PlayerStamps;
import com.celestialascent.armor.SetId;
import com.celestialascent.evolution.Stages;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.Weapons;
import com.mojang.authlib.GameProfile;
import com.mojang.datafixers.util.Pair;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static com.celestialascent.client.Showcase.cmd;
import static com.celestialascent.client.Showcase.step;

/**
 * Showcase steps of the bows' and crossbows' abilities (dev only, part of {@link Showcase}): the Ender Arrow's trail as its
 * shooter sees it, from the side and beside the target, by day and by night, and the ability lines of their tooltips. Every
 * step's name has {@code d1_ender_} in it, so a filter runs these and nothing else; the first-person ones keep the HUD, and with
 * it the weapon in the hand ({@code hud_}).
 */
final class ArrowShowcase {
    private ArrowShowcase() {}

    private static final int DAY = 6000, NIGHT = 18000;
    /** Where the husk stands that is shot at. */
    private static final Vec3 NEAR = new Vec3(0.5, 200, 10.5), FAR = new Vec3(0.5, 200, 43.5), RIGHT = new Vec3(-13.5, 200, 6.5);

    static void build() {
        own("fp_day", DAY, WeaponKind.BOW, NEAR);
        own("fp_night", NIGHT, WeaponKind.BOW, NEAR);
        own("crossbow_night", NIGHT, WeaponKind.CROSSBOW, NEAR);
        own("far_day", DAY, WeaponKind.BOW, FAR);
        watched("side_day", DAY, "0.5 201 -8.5 facing 0.5 201 6.5");
        watched("side_night", NIGHT, "0.5 201 -8.5 facing 0.5 201 6.5");
        watched("target_night", NIGHT, "-15.5 200 2.5 facing 0.5 201 6.5");
        step(15, "d1_ender_tooltips", 0, 0, CameraType.FIRST_PERSON, p -> Showcase.client(() -> Minecraft.getInstance().setScreen(new WeaponShowcase.TooltipBoard(List.of(
                weapon(SetId.IMPERIAL, WeaponKind.BOW, 1), weapon(SetId.STELLAR, WeaponKind.CROSSBOW, 1), weapon(SetId.VOID, WeaponKind.BOW, 1),
                weapon(SetId.ASCENDANT, WeaponKind.BOW, 1))))));
        step(5, "d1_ender_done", 0, 0, CameraType.FIRST_PERSON, p -> {
            Showcase.client(() -> Minecraft.getInstance().setScreen(null));
            gone(p);
            cmd(p, "clear @s");
            cmd(p, "time set 6000");
        });
    }

    /** The player's own shot at a husk at {@code at}: 2 ticks after it, and 3 later. */
    private static void own(String name, int time, WeaponKind kind, Vec3 at) {
        ItemStack s = weapon(SetId.IMPERIAL, kind, 5);
        String shot = "hud_d1_ender_" + name;
        step(50, shot + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            stage(p, time, at);
            cmd(p, "tp @s 0.5 200 -10.5 facing " + at.x + " " + (at.y + 1 - p.getEyeHeight()) + " " + at.z); // it turns the feet there
            p.setItemInHand(InteractionHand.MAIN_HAND, s.copy());
        });
        step(2, shot, 0, 0, CameraType.FIRST_PERSON, p -> shoot(p, p.getMainHandItem()));
        step(3, shot + "_late", 0, 0, CameraType.FIRST_PERSON, p -> {});
    }

    /** Another player's shot across the picture, watched from {@code view} ({@code tp}'s place and facing). */
    private static void watched(String name, int time, String view) {
        ItemStack s = weapon(SetId.IMPERIAL, WeaponKind.BOW, 5);
        ServerPlayer[] archer = {null};
        step(50, "d1_ender_" + name + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            stage(p, time, RIGHT);
            cmd(p, "tp @s " + view);
            archer[0] = archer(p, s.copy());
        });
        step(3, "d1_ender_" + name, 0, 0, CameraType.FIRST_PERSON, p -> shoot(archer[0], archer[0].getMainHandItem()));
        step(3, "d1_ender_" + name + "_late", 0, 0, CameraType.FIRST_PERSON, p -> {});
    }

    private static void stage(ServerPlayer p, int time, Vec3 husk) {
        gone(p);
        for (String c : new String[]{"tick unfreeze", "gamemode creative", "effect clear @s", "clear @s", "kill @e[type=!minecraft:player]", "weather clear", "time set " + time,
                "fill -24 200 -14 24 206 46 minecraft:air", "fill -24 199 -14 24 199 46 minecraft:grass_block",
                "fill -24 200 14 -8 203 14 minecraft:oak_planks", "fill 8 200 14 24 203 14 minecraft:oak_planks",
                "summon husk " + husk.x + " " + husk.y + " " + husk.z + " {NoAI:1b,PersistenceRequired:1b,Rotation:[" + (husk == RIGHT ? -90 : 180) + "f,0f]}"}) {
            cmd(p, c);
        }
    }

    private static ItemStack weapon(SetId set, WeaponKind kind, int stage) {
        ItemStack s = new ItemStack(Weapons.get(set, kind).get());
        s.set(Stages.STAGE.get(), stage);
        return s;
    }

    /** One full shot as the server runs it, with the Ender Arrow's timer run out. */
    private static void shoot(ServerPlayer p, ItemStack s) {
        PlayerStamps.stampEverywhere(p, p.level().getGameTime() - 1000);
        s.use(p.serverLevel(), p, InteractionHand.MAIN_HAND);
        s.releaseUsing(p.serverLevel(), p, s.getUseDuration(p) - 40);
        p.stopUsingItem();
        if (CrossbowItem.isCharged(s)) s.use(p.serverLevel(), p, InteractionHand.MAIN_HAND);
    }

    private static @Nullable ServerPlayer second;

    /** A second player at the picture's left, looking across it at the husk: on a connection to nowhere, as the GameTests' are. */
    private static ServerPlayer archer(ServerPlayer p, ItemStack s) {
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.nameUUIDFromBytes("d1_archer".getBytes(StandardCharsets.UTF_8)), "d1_archer"), false);
        ServerPlayer a = new ServerPlayer(p.server, p.serverLevel(), cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        p.server.getPlayerList().placeNewPlayer(connection, a, cookie);
        a.setGameMode(GameType.SURVIVAL);
        a.moveTo(14.5, 200, 6.5, 90, 0);
        a.lookAt(EntityAnchorArgument.Anchor.EYES, RIGHT.add(0, 1, 0));
        a.setYHeadRot(a.getYRot());
        a.setYBodyRot(a.getYRot());
        a.getInventory().setItem(9, new ItemStack(Items.ARROW, 64));
        a.setItemInHand(InteractionHand.MAIN_HAND, s);
        // it never ticks its own equipment, so the watcher is told here, once it knows the entity
        com.celestialascent.core.Scheduler.later(p.serverLevel(), 20, () -> p.connection.send(new ClientboundSetEquipmentPacket(a.getId(), List.of(Pair.of(EquipmentSlot.MAINHAND, s.copy())))));
        second = a;
        return a;
    }

    private static void gone(ServerPlayer p) {
        if (second != null && p.server.getPlayerList().getPlayer(second.getUUID()) == second) p.server.getPlayerList().remove(second);
        second = null;
    }
}
