package com.example.mineprogress;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Mining without long pauses raises a multiplier. */
public final class Combo {
    private static final int[] BLOCKS = {10, 20, 30, 50, 80, 130, 200};
    private static final int[] STEPS = {11, 12, 15, 20, 30, 50, 100}; // tenths
    private static final int[] SECONDS = {15, 30, 60, 120, 120};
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

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                State state = STATES.get(player.getUUID());
                if (state != null && --state.ticksLeft <= 0) {
                    STATES.remove(player.getUUID());
                    player.setAttached(MULTIPLIER, 10);
                }
            }
        });
    }

    /** Counts one block mined by hand. */
    static void hit(ServerPlayer player) {
        int level = Upgrades.level(player, Upgrades.Kind.COMBO);
        State state = STATES.computeIfAbsent(player.getUUID(), id -> new State());
        state.count++;
        state.ticksLeft = SECONDS[level] * 20;
        int multiplier = 10;
        for (int i = 0; i < BLOCKS.length && state.count >= BLOCKS[i]; i++) {
            multiplier = Math.min(STEPS[i], CAPS[level]);
        }
        if (multiplier != player.getAttachedOrElse(MULTIPLIER, 10)) {
            player.setAttached(MULTIPLIER, multiplier);
        }
    }
}
