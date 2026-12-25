package com.example.mineprogress;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Mining without long pauses raises a multiplier. */
public final class Combo {
    private static final int[] SECONDS = {15, 20, 25, 30, 30};
    private static final int[] CAPS = {15, 20, 30, 50, 100};

    private static final class State {
        int count;
        int ticksLeft;
    }

    private static final Map<UUID, State> STATES = new HashMap<>();

    /** Current multiplier in tenths, sent to the owner for the screen. Not saved. */
    public static final AttachmentType<Integer> MULTIPLIER = AttachmentRegistry.create(
            ResourceLocation.fromNamespaceAndPath(MineProgressMod.MOD_ID, "combo"),
            builder -> builder.syncWith(ByteBufCodecs.VAR_INT, AttachmentSyncPredicate.targetOnly()));

    /** Seconds until the combo is lost, for the screen. */
    public static final AttachmentType<Integer> SECONDS_LEFT = AttachmentRegistry.create(
            ResourceLocation.fromNamespaceAndPath(MineProgressMod.MOD_ID, "combo_seconds"),
            builder -> builder.syncWith(ByteBufCodecs.VAR_INT, AttachmentSyncPredicate.targetOnly()));

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTING.register(server -> STATES.clear());
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                State state = STATES.get(player.getUUID());
                if (state != null && --state.ticksLeft <= 0) {
                    STATES.remove(player.getUUID());
                    player.setAttached(MULTIPLIER, 10);
                    player.setAttached(SECONDS_LEFT, 0);
                } else if (state != null) {
                    int seconds = (state.ticksLeft + 19) / 20;
                    if (seconds != player.getAttachedOrElse(SECONDS_LEFT, 0)) {
                        player.setAttached(SECONDS_LEFT, seconds);
                    }
                }
            }
        });
    }

    /** Multiplier in tenths: +0.1 every 4 blocks up to x3, then every 2 blocks. */
    private static int steps(int count) {
        if (count < 10) {
            return 10;
        }
        return count < 86 ? 11 + (count - 10) / 4 : 30 + (count - 86) / 2;
    }

    /** Counts one block mined by hand. */
    static void hit(ServerPlayer player) {
        int level = Upgrades.level(player, Upgrades.Kind.COMBO);
        State state = STATES.computeIfAbsent(player.getUUID(), id -> new State());
        // Counted in half blocks, so that Momentum can add one and a half.
        state.count += Enchants.active(player, Enchants.Kind.MOMENTUM) > 0 ? 3 : 2;
        state.ticksLeft = SECONDS[level] * 20;
        int multiplier = Math.min(steps(state.count / 2), CAPS[level]);
        if (multiplier != player.getAttachedOrElse(MULTIPLIER, 10)) {
            player.setAttached(MULTIPLIER, multiplier);
        }
    }
}
