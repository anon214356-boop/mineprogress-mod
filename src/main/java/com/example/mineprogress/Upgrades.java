package com.example.mineprogress;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/** Permanent player upgrades: wealth, mining speed and mining area. */
public final class Upgrades {
    private static final long[] RADIUS_PRICES = {50_000, 500_000, 5_000_000, 50_000_000};
    private static final ResourceLocation SPEED_ID =
            ResourceLocation.fromNamespaceAndPath(MineProgressMod.MOD_ID, "speed");

    public enum Kind {
        WEALTH("Богатство", "+5% монет за уровень", Items.GOLD_INGOT, 20, 28),
        SPEED("Скорость", "+5% скорости копания за уровень", Items.SUGAR, 20, 30),
        RADIUS("Радиус", "2x2, 3x3, 4x4, 5x5. Боковые блоки за полцены", Items.TNT, 4, 32),
        COMBO("Комбо", "Дольше держится и растёт до x2, x3, x5, x10", Items.BLAZE_POWDER, 4, 34),
        DUST("Пыль", "Шанс найти пыль: 1%, 2%, 5%", Items.GLOWSTONE_DUST, 3, 27),
        FORTUNE("Двойная добыча", "5/10/20/30% удвоить добычу из руды", Items.EMERALD, 4, 35);

        private final String title;
        private final String about;
        private final Item icon;
        private final int max;
        private final int slot;
        private AttachmentType<Integer> saved;

        Kind(String title, String about, Item icon, int max, int slot) {
            this.title = title;
            this.about = about;
            this.icon = icon;
            this.max = max;
            this.slot = slot;
        }

        /** Price of the next level in whole coins. */
        private long price(int level) {
            if (this == DUST) {
                return 1000L << level;
            }
            if (this == FORTUNE) {
                return 5000L << level;
            }
            if (this == COMBO) {
                return 2000L << level;
            }
            return this == RADIUS ? RADIUS_PRICES[level] : Math.round(500 * Math.pow(1.6, level));
        }
    }

    public static void register() {
        for (Kind kind : Kind.values()) {
            kind.saved = AttachmentRegistry.create(
                    ResourceLocation.fromNamespaceAndPath(MineProgressMod.MOD_ID,
                            "upgrade_" + kind.name().toLowerCase(java.util.Locale.ROOT)),
                    builder -> builder.persistent(Codec.INT).copyOnDeath());
        }
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> applySpeed(handler.player));
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> applySpeed(newPlayer));
    }

    static int level(ServerPlayer player, Kind kind) {
        return player.getAttachedOrElse(kind.saved, 0);
    }

    static void fill(ServerPlayer player, SimpleContainer icons) {
        for (Kind kind : Kind.values()) {
            int level = level(player, kind);
            ItemStack icon = new ItemStack(kind.icon);
            icon.set(DataComponents.ITEM_NAME,
                    Component.literal(kind.title + " " + level + "/" + kind.max));
            icon.set(DataComponents.LORE, new ItemLore(List.of(
                    Component.literal(kind.about),
                    Component.literal(level >= kind.max ? "Максимум"
                            : "Цена: " + kind.price(level) + " MC"))));
            icons.setItem(kind.slot, icon);
        }
    }

    /** Buys the upgrade shown in the clicked slot. Returns false for other slots. */
    static boolean click(ServerPlayer player, int slot) {
        for (Kind kind : Kind.values()) {
            if (kind.slot != slot) {
                continue;
            }
            int level = level(player, kind);
            if (player.level().dimension() != Bazaar.LEVEL || level >= kind.max) {
                return true;
            }
            long price = kind.price(level) * 100;
            long balance = player.getAttachedOrElse(MineCoins.BALANCE, 0L);
            if (balance < price) {
                player.sendSystemMessage(
                        Component.literal("Не хватает монет: нужно " + kind.price(level) + " MC."));
                return true;
            }
            player.setAttached(MineCoins.BALANCE, balance - price);
            player.setAttached(kind.saved, level + 1);
            applySpeed(player);
            player.sendSystemMessage(Component.literal("Улучшено: " + kind.title));
            Sounds.play(player, net.minecraft.sounds.SoundEvents.PLAYER_LEVELUP);
            return true;
        }
        return false;
    }

    /** Removes all upgrades and returns half of the coins spent on them. */
    static void reset(ServerPlayer player) {
        long spent = 0;
        for (Kind kind : Kind.values()) {
            for (int level = 0; level < level(player, kind); level++) {
                spent += kind.price(level);
            }
        }
        if (spent == 0 || !Dust.spend(player, 5)) {
            return;
        }
        for (Kind kind : Kind.values()) {
            player.setAttached(kind.saved, 0);
        }
        applySpeed(player);
        MineCoins.add(player, spent * 50);
        player.sendSystemMessage(Component.literal("Улучшения сброшены, возвращено " + spent / 2 + " MC."));
    }

    private static void applySpeed(ServerPlayer player) {
        AttributeInstance speed = player.getAttribute(Attributes.BLOCK_BREAK_SPEED);
        if (speed != null) {
            speed.addOrReplacePermanentModifier(new AttributeModifier(SPEED_ID,
                    0.05 * level(player, Kind.SPEED), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    /** Breaks the blocks around the one the player has just mined. Sneaking turns this off. */
    static void mineArea(ServerLevel level, ServerPlayer player, BlockPos center) {
        int size = 1 + level(player, Kind.RADIUS);
        ItemStack tool = player.getMainHandItem();
        if (size == 1 || player.isShiftKeyDown() || level.dimension() == Bazaar.LEVEL
                || Pickaxes.tierOf(tool) == 0) {
            return;
        }
        // Looking up or down digs a flat floor, otherwise a wall facing the player.
        boolean flat = Math.abs(player.getXRot()) > 50;
        Direction facing = player.getDirection();
        Direction right = facing.getClockWise();
        Direction up = flat ? facing : Direction.UP;
        for (int a = -(size - 1) / 2; a <= size / 2; a++) {
            for (int b = -(size - 1) / 2; b <= size / 2; b++) {
                BlockPos pos = center.relative(right, a).relative(up, b);
                BlockState state = level.getBlockState(pos);
                if (!pos.equals(center)) {
                    breakExtra(level, player, pos, state);
                }
            }
        }
    }

    /** Breaks one more block for half price, giving its drops to the player. */
    static boolean breakExtra(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state) {
        ItemStack tool = player.getMainHandItem();
        if (level.dimension() == Bazaar.LEVEL || !canBreak(level, pos, state, tool)) {
            return false;
        }
        List<ItemStack> drops = Block.getDrops(state, level, pos, null, player, tool);
        if (!level.destroyBlock(pos, false)) {
            return false;
        }
        for (ItemStack drop : drops) {
            if (!player.getInventory().add(drop)) {
                player.drop(drop, false);
            }
        }
        MineCoins.add(player, MineCoins.reward(player, state) / 2);
        Journal.record(player, state);
        return true;
    }

    /** Never chests or other blocks with contents, bedrock, or anything a player built. */
    private static boolean canBreak(ServerLevel level, BlockPos pos, BlockState state, ItemStack tool) {
        return !state.isAir()
                && !state.hasBlockEntity()
                && state.getDestroySpeed(level, pos) >= 0
                && (state.is(BlockTags.MINEABLE_WITH_PICKAXE) || state.is(BlockTags.MINEABLE_WITH_SHOVEL))
                && (!state.requiresCorrectToolForDrops() || tool.isCorrectToolForDrops(state))
                && !PlacedBlocks.contains(level, pos);
    }
}
