package com.example.mineprogress;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/** Balances are stored in hundredths of a coin: 5 means 0.05 MC. */
public final class MineCoins {
    private static final long MAX = Long.MAX_VALUE / 2;

    /** Saved with the player, kept after death, sent only to its owner. */
    public static final AttachmentType<Long> BALANCE = AttachmentRegistry.create(
            ResourceLocation.fromNamespaceAndPath(MineProgressMod.MOD_ID, "balance"),
            builder -> builder
                    .initializer(() -> 0L)
                    .persistent(Codec.LONG)
                    .copyOnDeath()
                    .syncWith(ByteBufCodecs.VAR_LONG, AttachmentSyncPredicate.targetOnly()));

    public static void register() {
        BlockValues.load();
        PlacedBlocks.register();
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
            if (level instanceof ServerLevel serverLevel) {
                onBreak(serverLevel, player, pos, state);
            }
        });
    }

    private static void onBreak(ServerLevel level, Player player, BlockPos pos, BlockState state) {
        // Always forget the mark, even in creative mode.
        boolean placed = PlacedBlocks.remove(level, pos);
        // Tall plants and doors are marked only at their lower half.
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) {
            placed |= PlacedBlocks.remove(level, pos.below());
        }
        if (placed || player.isCreative()) {
            return;
        }
        // Beds take two blocks side by side; they pay nothing.
        if (state.hasProperty(BlockStateProperties.BED_PART)) {
            return;
        }
        long reward = BlockValues.of(state);
        if (player instanceof ServerPlayer serverPlayer) {
            reward = reward * Pickaxes.multiplier(serverPlayer) / 10;
        }
        long balance = player.getAttachedOrElse(BALANCE, 0L);
        player.setAttached(BALANCE, Math.min(MAX, balance + reward));
    }
}
