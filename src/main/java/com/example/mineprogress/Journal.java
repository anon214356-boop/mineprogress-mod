package com.example.mineprogress;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.Map;

/** Remembers what each player has mined and hands out the mod's advancements. */
public final class Journal {
    /** Block id to number mined. The handbook will show this list later. */
    private static final AttachmentType<Map<String, Integer>> MINED = AttachmentRegistry.create(
            ResourceLocation.fromNamespaceAndPath(MineProgressMod.MOD_ID, "mined"),
            builder -> builder.persistent(Codec.unboundedMap(Codec.STRING, Codec.INT)).copyOnDeath());

    private static int ticks;

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (++ticks % 20 != 0) {
                return;
            }
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                check(server, player);
            }
        });
    }

    static void record(ServerPlayer player, BlockState state) {
        Map<String, Integer> copy = new HashMap<>(player.getAttachedOrElse(MINED, Map.of()));
        copy.merge(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(), 1, Integer::sum);
        player.setAttached(MINED, copy);
    }

    private static void check(MinecraftServer server, ServerPlayer player) {
        Map<String, Integer> mined = player.getAttachedOrElse(MINED, Map.of());
        long total = mined.values().stream().mapToLong(Integer::longValue).sum();
        int tier = Pickaxes.owned(player);

        give(server, player, "root", true);
        give(server, player, "first_block", total >= 1);
        give(server, player, "hundred", total >= 100);
        give(server, player, "thousand", total >= 1000);
        give(server, player, "ten_thousand", total >= 10000);
        give(server, player, "wood", tier >= 1);
        give(server, player, "iron", tier >= 3);
        give(server, player, "netherite", tier >= 6);
        give(server, player, "amethyst", tier >= 7);
        give(server, player, "omnipotent", tier >= 16);
        give(server, player, "diamond", mined.containsKey("minecraft:diamond_ore")
                || mined.containsKey("minecraft:deepslate_diamond_ore"));
        give(server, player, "debris", mined.containsKey("minecraft:ancient_debris"));
        give(server, player, "bazaar", player.level().dimension() == Bazaar.LEVEL);
        give(server, player, "dust", player.getAttachedOrElse(Dust.AMOUNT, 0) > 0);
        give(server, player, "radius", Upgrades.level(player, Upgrades.Kind.RADIUS) > 0);
    }

    private static void give(MinecraftServer server, ServerPlayer player, String name, boolean earned) {
        if (!earned) {
            return;
        }
        AdvancementHolder advancement = server.getAdvancements()
                .get(ResourceLocation.fromNamespaceAndPath(MineProgressMod.MOD_ID, name));
        if (advancement != null) {
            player.getAdvancements().award(advancement, "done");
        }
    }
}
