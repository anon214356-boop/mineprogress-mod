package com.example.mineprogress;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.InteractionResult;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;

import java.util.Set;

/** A floating island where players buy upgrades. */
public final class Bazaar {
    public static final ResourceKey<Level> LEVEL = ResourceKey.create(Registries.DIMENSION,
            ResourceLocation.fromNamespaceAndPath(MineProgressMod.MOD_ID, "bazaar"));
    private static final int FLOOR = 64;
    private static final int RADIUS = 10;

    private static final BlockPos SHOP = new BlockPos(0, FLOOR + 1, -5);

    private static final BlockPos ENCHANTS = new BlockPos(0, FLOOR + 1, 5);

    private static final BlockPos WHEEL = new BlockPos(-5, FLOOR + 1, 0);

    /** Where to send the player back to. */
    private static final AttachmentType<GlobalPos> RETURN = AttachmentRegistry.create(
            ResourceLocation.fromNamespaceAndPath(MineProgressMod.MOD_ID, "return_pos"),
            builder -> builder.persistent(GlobalPos.CODEC).copyOnDeath());

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(Commands.literal("bazaar")
                        .executes(context -> toggle(context.getSource().getServer(),
                                context.getSource().getPlayerOrException()))));

        // The island cannot be broken, but blocks placed by players can.
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) ->
                level.dimension() != LEVEL || player.isCreative()
                        || level instanceof ServerLevel server && (PlacedBlocks.contains(server, pos)
                        || state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                        && PlacedBlocks.contains(server, pos.below())));

        // The emerald block on the island opens the shop.
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.dimension() == LEVEL && hit.getBlockPos().equals(SHOP)
                    && player instanceof ServerPlayer serverPlayer) {
                Pickaxes.openShop(serverPlayer);
                return InteractionResult.SUCCESS;
            }
            if (level.dimension() == LEVEL && hit.getBlockPos().equals(ENCHANTS)
                    && player instanceof ServerPlayer serverPlayer) {
                Enchants.openShop(serverPlayer);
                return InteractionResult.SUCCESS;
            }
            if (level.dimension() == LEVEL && hit.getBlockPos().equals(WHEEL)
                    && player instanceof ServerPlayer serverPlayer) {
                Wheel.open(serverPlayer);
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        });

        // Falling off the island brings the player back.
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (player.level().dimension() == LEVEL && player.getY() < FLOOR - 20) {
                    player.resetFallDistance();
                    move(player, (ServerLevel) player.level(), 0.5, FLOOR + 1, 0.5);
                }
            }
        });
    }

    static int toggle(MinecraftServer server, ServerPlayer player) {
        if (player.level().dimension() == LEVEL) {
            GlobalPos back = player.getAttached(RETURN);
            ServerLevel target = back == null ? null : server.getLevel(back.dimension());
            BlockPos pos = target == null ? null : back.pos();
            if (target == null) {
                target = server.overworld();
                pos = target.getSharedSpawnPos();
            }
            move(player, target, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
            return 1;
        }
        ServerLevel bazaar = server.getLevel(LEVEL);
        if (bazaar == null) {
            player.sendSystemMessage(Component.literal("Базар не загрузился. Перезайдите в мир."));
            return 0;
        }
        build(bazaar);
        bazaar.setBlockAndUpdate(SHOP, Blocks.EMERALD_BLOCK.defaultBlockState());
        player.setAttached(RETURN, GlobalPos.of(player.level().dimension(), player.blockPosition()));
        bazaar.setBlockAndUpdate(ENCHANTS, Blocks.LAPIS_BLOCK.defaultBlockState());
        bazaar.setBlockAndUpdate(WHEEL, Blocks.GOLD_BLOCK.defaultBlockState());
        move(player, bazaar, 0.5, FLOOR + 1, 0.5);
        player.sendSystemMessage(Component.literal("Базар Шахтёра. Магазин: нажмите правой кнопкой на изумрудный блок."));
        return 1;
    }

    private static void move(ServerPlayer player, ServerLevel level, double x, double y, double z) {
        player.teleportTo(level, x, y, z, Set.of(), player.getYRot(), player.getXRot(), true);
        Sounds.play(player, net.minecraft.sounds.SoundEvents.ENDERMAN_TELEPORT);
    }

    /** Builds the island on the first visit. */
    private static void build(ServerLevel level) {
        if (!level.getBlockState(new BlockPos(0, FLOOR, 0)).isAir()) {
            return;
        }
        for (int depth = 0; depth < 5; depth++) {
            int radius = RADIUS - depth * 2;
            for (int x = -radius; x <= radius; x++) {
                for (int z = -radius; z <= radius; z++) {
                    if (x * x + z * z > radius * radius) {
                        continue;
                    }
                    boolean lamp = depth == 0 && x % 4 == 0 && z % 4 == 0;
                    level.setBlockAndUpdate(new BlockPos(x, FLOOR - depth, z),
                            (lamp ? Blocks.SEA_LANTERN : depth == 0 ? Blocks.STONE_BRICKS : Blocks.STONE)
                                    .defaultBlockState());
                }
            }
        }
    }
}
