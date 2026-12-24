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

import java.util.Set;

/** A floating island where players buy upgrades. */
public final class Bazaar {
    public static final ResourceKey<Level> LEVEL = ResourceKey.create(Registries.DIMENSION,
            ResourceLocation.fromNamespaceAndPath(MineProgressMod.MOD_ID, "bazaar"));
    private static final int FLOOR = 64;
    private static final int RADIUS = 10;

    /** Where to send the player back to. */
    private static final AttachmentType<GlobalPos> RETURN = AttachmentRegistry.create(
            ResourceLocation.fromNamespaceAndPath(MineProgressMod.MOD_ID, "return_pos"),
            builder -> builder.persistent(GlobalPos.CODEC).copyOnDeath());

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(Commands.literal("bazaar")
                        .executes(context -> toggle(context.getSource().getServer(),
                                context.getSource().getPlayerOrException()))));

        // Nobody can break the island, except in creative mode.
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) ->
                level.dimension() != LEVEL || player.isCreative());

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

    private static int toggle(MinecraftServer server, ServerPlayer player) {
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
        player.setAttached(RETURN, GlobalPos.of(player.level().dimension(), player.blockPosition()));
        move(player, bazaar, 0.5, FLOOR + 1, 0.5);
        player.sendSystemMessage(Component.literal("Базар Шахтёра. Магазин: /pickaxe, назад: /bazaar"));
        return 1;
    }

    private static void move(ServerPlayer player, ServerLevel level, double x, double y, double z) {
        player.teleportTo(level, x, y, z, Set.of(), player.getYRot(), player.getXRot(), true);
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
