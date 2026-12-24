package com.example.mineprogress;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.component.ItemLore;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Unit;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

/** Pickaxe shop. Tier 0 is the bare hand. */
public final class Pickaxes {
    private static final String TAG = "mineprogress_tier";

    /** price is in whole coins; multiplier is in tenths (12 means x1.2). */
    private record Tier(Item item, String name, long price, int multiplier) {
    }

    private static final Tier[] TIERS = {
            new Tier(Items.AIR, "Рука", 0, 10),
            new Tier(Items.WOODEN_PICKAXE, "Деревянная кирка", 50, 12),
            new Tier(Items.STONE_PICKAXE, "Каменная кирка", 200, 15),
            new Tier(Items.IRON_PICKAXE, "Железная кирка", 800, 20),
            new Tier(Items.GOLDEN_PICKAXE, "Золотая кирка", 1500, 25),
            new Tier(Items.DIAMOND_PICKAXE, "Алмазная кирка", 4000, 35),
            new Tier(Items.NETHERITE_PICKAXE, "Незеритовая кирка", 12000, 50)
    };

    /** Highest tier the player has bought. */
    private static final AttachmentType<Integer> OWNED = AttachmentRegistry.create(
            ResourceLocation.fromNamespaceAndPath(MineProgressMod.MOD_ID, "pickaxe_tier"),
            builder -> builder.persistent(Codec.INT).copyOnDeath());

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(Commands.literal("pickaxe")
                        .executes(context -> show(context.getSource().getPlayerOrException()))
                        .then(Commands.literal("buy")
                                .executes(context -> buy(context.getSource().getPlayerOrException())))
                        .then(Commands.literal("get")
                                .executes(context -> get(context.getSource().getPlayerOrException())))));
    }

    /** A pickaxe only counts up to the tier its holder has bought. */
    public static int multiplier(ServerPlayer player) {
        int held = tierOf(player.getMainHandItem());
        return TIERS[Math.min(held, owned(player))].multiplier();
    }

    private static int owned(ServerPlayer player) {
        return player.getAttachedOrElse(OWNED, 0);
    }

    public static int tierOf(ItemStack stack) {
        int tier = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getIntOr(TAG, 0);
        return tier >= 0 && tier < TIERS.length ? tier : 0;
    }

    static void openShop(ServerPlayer player) {
        SimpleContainer icons = new SimpleContainer(27);
        fill(player, icons);
        player.openMenu(new SimpleMenuProvider(
                (id, inventory, opener) -> new ShopMenu(id, inventory, icons),
                Component.literal("Магазин Шахтёра")));
    }

    private static void fill(ServerPlayer player, SimpleContainer icons) {
        int owned = owned(player);
        for (int tier = 1; tier < TIERS.length; tier++) {
            ItemStack icon = new ItemStack(TIERS[tier].item());
            icon.set(DataComponents.ITEM_NAME, Component.literal(TIERS[tier].name()));
            String status = tier <= owned ? "Уже куплено"
                    : tier == owned + 1 ? "Нажмите, чтобы купить" : "Сначала купите предыдущую";
            icon.set(DataComponents.LORE, new ItemLore(List.of(
                    Component.literal("Цена: " + TIERS[tier].price() + " MC"),
                    Component.literal("Доход: x" + TIERS[tier].multiplier() / 10.0),
                    Component.literal(status))));
            icons.setItem(9 + tier, icon);
        }
        Upgrades.fill(player, icons);
    }

    /** A chest window used as a menu: items can never be taken out of it. */
    private static final class ShopMenu extends ChestMenu {
        private final SimpleContainer icons;

        ShopMenu(int id, Inventory inventory, SimpleContainer icons) {
            super(MenuType.GENERIC_9x3, id, inventory, icons, 3);
            this.icons = icons;
        }

        @Override
        public void clicked(int slot, int button, ClickType type, Player player) {
            if (player instanceof ServerPlayer serverPlayer) {
                if (type == ClickType.PICKUP && slot == 10 + owned(serverPlayer)
                        && slot < 9 + TIERS.length) {
                    buy(serverPlayer);
                    fill(serverPlayer, icons);
                }
                if (type == ClickType.PICKUP && Upgrades.click(serverPlayer, slot)) {
                    fill(serverPlayer, icons);
                }
                // Undo whatever the client thinks it moved.
                sendAllDataToRemote();
            }
        }

        @Override
        public ItemStack quickMoveStack(Player player, int slot) {
            return ItemStack.EMPTY;
        }
    }

    private static int show(ServerPlayer player) {
        int owned = owned(player);
        player.sendSystemMessage(Component.literal("Ваш уровень: " + TIERS[owned].name()));
        if (owned + 1 >= TIERS.length) {
            player.sendSystemMessage(Component.literal("Все кирки этого этапа куплены."));
        } else {
            Tier next = TIERS[owned + 1];
            player.sendSystemMessage(Component.literal("[Купить: " + next.name() + " за " + next.price()
                            + " MC, доход x" + next.multiplier() / 10.0 + "]")
                    .withStyle(style -> style.withColor(0x55FF55)
                            .withClickEvent(new ClickEvent.RunCommand("/pickaxe buy"))));
        }
        return 1;
    }

    private static int buy(ServerPlayer player) {
        if (player.level().dimension() != Bazaar.LEVEL) {
            player.sendSystemMessage(Component.literal("Покупать можно только на Базаре: /bazaar"));
            return 0;
        }
        int next = owned(player) + 1;
        if (next >= TIERS.length) {
            return show(player);
        }
        long price = TIERS[next].price() * 100;
        long balance = player.getAttachedOrElse(MineCoins.BALANCE, 0L);
        if (balance < price) {
            player.sendSystemMessage(Component.literal("Не хватает монет: нужно " + TIERS[next].price() + " MC."));
            return 0;
        }
        player.setAttached(MineCoins.BALANCE, balance - price);
        player.setAttached(OWNED, next);
        give(player, next);
        player.sendSystemMessage(Component.literal("Куплено: " + TIERS[next].name()));
        return 1;
    }

    private static int get(ServerPlayer player) {
        int owned = owned(player);
        if (owned == 0) {
            return show(player);
        }
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (tierOf(player.getInventory().getItem(i)) == owned) {
                player.sendSystemMessage(Component.literal("Эта кирка уже у вас в инвентаре."));
                return 0;
            }
        }
        give(player, owned);
        return 1;
    }

    private static void give(ServerPlayer player, int tier) {
        ItemStack stack = new ItemStack(TIERS[tier].item());
        CompoundTag tag = new CompoundTag();
        tag.putInt(TAG, tier);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        stack.set(DataComponents.ITEM_NAME, Component.literal(TIERS[tier].name()));
        stack.set(DataComponents.UNBREAKABLE, Unit.INSTANCE);
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }
}
