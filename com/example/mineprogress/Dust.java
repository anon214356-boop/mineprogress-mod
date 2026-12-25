package com.example.mineprogress;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.concurrent.ThreadLocalRandom;

/** The second currency: a rare find while mining. */
public final class Dust {
    private static final int[] PER_MILLE = {5, 10, 20, 50};

    public static final AttachmentType<Integer> AMOUNT = AttachmentRegistry.create(
            ResourceLocation.fromNamespaceAndPath(MineProgressMod.MOD_ID, "dust"),
            builder -> builder.persistent(Codec.INT).copyOnDeath()
                    .syncWith(ByteBufCodecs.VAR_INT, AttachmentSyncPredicate.targetOnly()));

    public static void register() {
    }

    static void roll(ServerPlayer player) {
        int chance = PER_MILLE[Upgrades.level(player, Upgrades.Kind.DUST)] * MiniEvents.dustFactor();
        if (ThreadLocalRandom.current().nextInt(1000) < chance) {
            player.setAttached(AMOUNT, player.getAttachedOrElse(AMOUNT, 0) + 1);
            player.displayClientMessage(Component.literal("+1 пыль"), true);
        }
    }

    /** Takes dust from the player, or returns false if there is not enough. */
    static boolean spend(ServerPlayer player, int cost) {
        int have = player.getAttachedOrElse(AMOUNT, 0);
        if (have < cost) {
            player.sendSystemMessage(Component.literal("Не хватает пыли: нужно " + cost + "."));
            return false;
        }
        player.setAttached(AMOUNT, have - cost);
        return true;
    }
}
