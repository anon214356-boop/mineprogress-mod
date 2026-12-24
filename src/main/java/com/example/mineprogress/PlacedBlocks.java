package com.example.mineprogress;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;

/** Remembers which blocks were placed by players. Saved together with the chunk. */
public final class PlacedBlocks {
    private static final AttachmentType<Set<Long>> PLACED = AttachmentRegistry.create(
            ResourceLocation.fromNamespaceAndPath(MineProgressMod.MOD_ID, "placed_blocks"),
            builder -> builder.persistent(Codec.LONG.listOf().<Set<Long>>xmap(HashSet::new, ArrayList::new)));

    /** Called once so the attachment type exists before any world is loaded. */
    public static void register() {
    }

    public static void add(ServerLevel level, BlockPos pos) {
        LevelChunk chunk = level.getChunkAt(pos);
        Set<Long> copy = new HashSet<>(chunk.getAttachedOrElse(PLACED, Set.of()));
        copy.add(pos.asLong());
        chunk.setAttached(PLACED, copy);
    }

    public static boolean contains(ServerLevel level, BlockPos pos) {
        return level.getChunkAt(pos).getAttachedOrElse(PLACED, Set.of()).contains(pos.asLong());
    }

    /** Returns true if the block at this position had been placed by a player. */
    public static boolean remove(ServerLevel level, BlockPos pos) {
        LevelChunk chunk = level.getChunkAt(pos);
        Set<Long> current = chunk.getAttachedOrElse(PLACED, Set.of());
        if (!current.contains(pos.asLong())) {
            return false;
        }
        Set<Long> copy = new HashSet<>(current);
        copy.remove(pos.asLong());
        chunk.setAttached(PLACED, copy);
        return true;
    }
}
