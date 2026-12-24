package com.example.mineprogress;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.Commands;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

/** The item that takes the player to the Bazaar and back. */
public final class Portal {
    private static final String TAG = "mineprogress_portal";
    private static final long COOLDOWN = 30 * 20; // 30 seconds in ticks

    /** World time when the portal can be used again. Survives relog. */
    private static final AttachmentType<Long> READY_AT = AttachmentRegistry.create(
            ResourceLocation.fromNamespaceAndPath(MineProgressMod.MOD_ID, "portal_ready_at"),
            builder -> builder.persistent(Codec.LONG).copyOnDeath());

    public static void register() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> give(handler.player));
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> give(newPlayer));

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(Commands.literal("portal").executes(context -> {
                    give(context.getSource().getPlayerOrException());
                    return 1;
                })));

        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (level instanceof ServerLevel serverLevel && player instanceof ServerPlayer serverPlayer
                    && isPortal(player.getItemInHand(hand))) {
                use(serverLevel.getServer(), serverPlayer);
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        });
    }

    public static boolean isPortal(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag()
                .getBooleanOr(TAG, false);
    }

    private static void use(MinecraftServer server, ServerPlayer player) {
        long now = server.overworld().getGameTime();
        long wait = player.getAttachedOrElse(READY_AT, 0L) - now;
        if (wait > 0) {
            player.displayClientMessage(
                    Component.literal("Портал перезаряжается: " + (wait + 19) / 20 + " с"), true);
            return;
        }
        player.setAttached(READY_AT, now + COOLDOWN);
        Bazaar.toggle(server, player);
    }

    private static void give(ServerPlayer player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (isPortal(player.getInventory().getItem(i))) {
                return;
            }
        }
        ItemStack stack = new ItemStack(Items.RECOVERY_COMPASS);
        CompoundTag tag = new CompoundTag();
        tag.putBoolean(TAG, true);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        stack.set(DataComponents.ITEM_NAME, Component.literal("Портал Шахтёра"));
        stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        if (!player.getInventory().add(stack)) {
            player.sendSystemMessage(Component.literal("Освободите слот и напишите /portal"));
        }
    }
}
