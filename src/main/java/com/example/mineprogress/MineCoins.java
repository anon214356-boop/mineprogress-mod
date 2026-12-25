package com.example.mineprogress;

import com.mojang.serialization.Codec;
import com.mojang.brigadier.arguments.LongArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import java.util.concurrent.ThreadLocalRandom;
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

        // Test command, only for worlds with cheats enabled.
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(Commands.literal("coins")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("amount", LongArgumentType.longArg(1, 1_000_000_000L))
                                .executes(context -> {
                                    add(context.getSource().getPlayerOrException(),
                                            LongArgumentType.getLong(context, "amount") * 100);
                                    return 1;
                                }))));
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
            if (level instanceof ServerLevel serverLevel) {
                onBreak(serverLevel, player, pos, state);
            }
        });
    }

    /** Full price of one block with the pickaxe and wealth bonuses, in hundredths. */
    static long reward(ServerPlayer player, BlockState state) {
        long value = BlockValues.of(state) * Pickaxes.multiplier(player) / 10;
        value = value * (100 + 5 * Upgrades.level(player, Upgrades.Kind.WEALTH)
                + 5 * Enchants.active(player, Enchants.Kind.PROSPECTOR)) / 100;
        // The combo does not multiply the event bonus. One block gives at most 100 000 MC.
        long total = value * player.getAttachedOrElse(Combo.MULTIPLIER, 10) / 10
                + value * MiniEvents.bonus(state) / 100;
        return Math.min(total, 10_000_000L);
    }

    static void add(ServerPlayer player, long amount) {
        long balance = player.getAttachedOrElse(BALANCE, 0L);
        player.setAttached(BALANCE, balance + Math.min(amount, MAX - balance));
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
        if (player instanceof ServerPlayer serverPlayer) {
            Combo.hit(serverPlayer);
            long reward = reward(serverPlayer, state);
            if (Enchants.active(serverPlayer, Enchants.Kind.JACKPOT) > 0 && !MiniEvents.isDoubleStrike()
                    && ThreadLocalRandom.current().nextInt(200) == 0) {
                reward = Math.min(reward * 10, 10_000_000L);
                serverPlayer.displayClientMessage(Component.literal("Джекпот! x10"), true);
            }
            add(serverPlayer, reward);
            Dust.roll(serverPlayer);
            Journal.record(serverPlayer, state);
            Enchants.extras(level, serverPlayer, pos, state);
            Upgrades.mineArea(level, serverPlayer, pos);
        }
    }
}
