package com.example.mineprogress;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.Map;

/** Remembers what each player has mined and hands out the mod's advancements. */
public final class Journal {
    /** Block id to number mined. The handbook will show this list later. */
    public static final AttachmentType<Map<String, Integer>> MINED = AttachmentRegistry.create(
            ResourceLocation.fromNamespaceAndPath(MineProgressMod.MOD_ID, "mined"),
            builder -> builder.persistent(Codec.unboundedMap(Codec.STRING, Codec.INT)).copyOnDeath()
                    .syncWith(mapCodec(), AttachmentSyncPredicate.targetOnly()));

    private static StreamCodec<ByteBuf, Map<String, Integer>> mapCodec() {
        return ByteBufCodecs.map(HashMap::new, ByteBufCodecs.STRING_UTF8, ByteBufCodecs.VAR_INT);
    }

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
        give(server, player, "fivehundred", total >= 500);
        give(server, player, "five_thousand", total >= 5000);
        give(server, player, "twentyfive_thousand", total >= 25000);
        give(server, player, "logs", count(mined, "oak_log") + count(mined, "spruce_log") + count(mined, "birch_log") >= 64);
        give(server, player, "leaves", count(mined, "oak_leaves") + count(mined, "spruce_leaves") + count(mined, "birch_leaves") >= 64);
        give(server, player, "dirt", count(mined, "dirt") + count(mined, "grass_block") >= 128);
        give(server, player, "sand", count(mined, "sand") >= 64);
        give(server, player, "stone_master", count(mined, "stone") >= 1000);
        give(server, player, "deep", count(mined, "deepslate") >= 256);
        give(server, player, "coal", count(mined, "coal_ore") + count(mined, "deepslate_coal_ore") >= 32);
        give(server, player, "copper", count(mined, "copper_ore") + count(mined, "deepslate_copper_ore") >= 32);
        give(server, player, "iron_ore", count(mined, "iron_ore") + count(mined, "deepslate_iron_ore") >= 32);
        give(server, player, "gold_ore", count(mined, "gold_ore") + count(mined, "deepslate_gold_ore") >= 16);
        give(server, player, "lapis", count(mined, "lapis_ore") + count(mined, "deepslate_lapis_ore") >= 16);
        give(server, player, "redstone", count(mined, "redstone_ore") + count(mined, "deepslate_redstone_ore") >= 32);
        give(server, player, "emerald_ore", count(mined, "emerald_ore") + count(mined, "deepslate_emerald_ore") >= 1);
        give(server, player, "obsidian", count(mined, "obsidian") >= 1);
        give(server, player, "nether", count(mined, "netherrack") >= 128);
        give(server, player, "stone_pick", tier >= 2);
        give(server, player, "gold_pick", tier >= 4);
        give(server, player, "diamond_pick", tier >= 5);
        give(server, player, "starfall", tier >= 9);
        give(server, player, "void", tier >= 12);
        give(server, player, "divine", tier >= 14);
        give(server, player, "wealth", Upgrades.level(player, Upgrades.Kind.WEALTH) > 0);
        give(server, player, "speed", Upgrades.level(player, Upgrades.Kind.SPEED) > 0);
        give(server, player, "radius_max", Upgrades.level(player, Upgrades.Kind.RADIUS) >= 4);
        give(server, player, "combo", player.getAttachedOrElse(Combo.MULTIPLIER, 10) >= 30);
        give(server, player, "enchant", Enchants.level(player, Enchants.Kind.EFFICIENCY) > 0 || Enchants.level(player, Enchants.Kind.FORTUNE) > 0);
        give(server, player, "efficiency_max", Enchants.level(player, Enchants.Kind.EFFICIENCY) >= 10);
        give(server, player, "dust_ten", player.getAttachedOrElse(Dust.AMOUNT, 0) >= 10);
        give(server, player, "rich", player.getAttachedOrElse(MineCoins.BALANCE, 0L) >= 10_000_000L);
    }

    private static int count(Map<String, Integer> mined, String block) {
        return mined.getOrDefault("minecraft:" + block, 0);
    }

    /** For things that happen once and cannot be checked later, such as a wheel result. */
    static void award(ServerPlayer player, String name) {
        give(((ServerLevel) player.level()).getServer(), player, name, true);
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
