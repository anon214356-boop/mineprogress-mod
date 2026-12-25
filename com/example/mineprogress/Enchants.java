package com.example.mineprogress;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Enchantments belong to the player and work with any shop pickaxe. */
public final class Enchants {
    public enum Kind {
        EFFICIENCY("Эффективность", "Быстрее копает", 10, 300, 2),
        FORTUNE("Удача", "Больше предметов из руды", 5, 2000, 3),
        SILK("Шёлковое касание", "Нажмите ещё раз, чтобы выключить или включить", 1, 10000, 1),
        AUTOSMELT("Автоплавка", "Слитки из руды: I 50%, II 100%, III ещё x2 самородки", 3, 5000, 4),
        VEIN("Жила", "10/20/30% сломать соседнюю такую же руду", 3, 8000, 4),
        ECHO("Эхо", "5/10% получить ещё полцены через 2 с", 2, 20000, 5),
        GEOLOGIST("Геолог", "5% получить ещё полцены", 1, 50000, 1),
        JACKPOT("Джекпот", "0.5% получить x10 монет", 1, 100000, 1),
        PROSPECTOR("Старатель", "+5% монет за уровень", 5, 3000, 3),
        MOMENTUM("Импульс", "Комбо растёт в 1.5 раза быстрее", 1, 40000, 1);

        private final String title;
        private final String about;
        private final int max;
        private final long basePrice;
        private final int growth;

        Kind(String title, String about, int max, long basePrice, int growth) {
            this.title = title;
            this.about = about;
            this.max = max;
            this.basePrice = basePrice;
            this.growth = growth;
        }

        private long price(int level) {
            long price = basePrice;
            for (int i = 0; i < level; i++) {
                price *= growth;
            }
            return price;
        }
    }

    private static final String SILK_OFF = "silk_off";

    private static final AttachmentType<Map<String, Integer>> SAVED = AttachmentRegistry.create(
            ResourceLocation.fromNamespaceAndPath(MineProgressMod.MOD_ID, "enchants"),
            builder -> builder.persistent(Codec.unboundedMap(Codec.STRING, Codec.INT)).copyOnDeath());

    private static final class Echo {
        final UUID player;
        final long amount;
        final ServerLevel level;
        final BlockPos pos;
        final BlockState state;
        int ticks = 40;

        Echo(UUID player, long amount, ServerLevel level, BlockPos pos, BlockState state) {
            this.player = player;
            this.amount = amount;
            this.level = level;
            this.pos = pos;
            this.state = state;
        }
    }

    private static final List<Echo> ECHOES = new ArrayList<>();

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (Iterator<Echo> it = ECHOES.iterator(); it.hasNext(); ) {
                Echo echo = it.next();
                if (--echo.ticks > 0) {
                    continue;
                }
                it.remove();
                ServerPlayer player = server.getPlayerList().getPlayer(echo.player);
                if (player != null) {
                    MineCoins.add(player, echo.amount);
                    effect(echo.level, echo.pos, echo.state);
                }
            }
        });
    }

    static int level(ServerPlayer player, Kind kind) {
        return player.getAttachedOrElse(SAVED, Map.of()).getOrDefault(kind.name(), 0);
    }

    /** Level that works right now: only while a shop pickaxe is in hand. */
    static int active(ServerPlayer player, Kind kind) {
        return Pickaxes.tierOf(player.getMainHandItem()) > 0 ? level(player, kind) : 0;
    }

    /** Block break sound and particles. */
    private static void effect(ServerLevel level, BlockPos pos, BlockState state) {
        level.levelEvent(2001, pos, Block.getId(state));
    }

    /** At most one extra reward per mined block: Vein, then Echo, then Geologist. */
    static void extras(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        int vein = active(player, Kind.VEIN);
        String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        if ((id.endsWith("_ore") || id.equals("ancient_debris")) && random.nextInt(100) < 10 * vein) {
            for (BlockPos near : BlockPos.betweenClosed(pos.offset(-2, -2, -2), pos.offset(2, 2, 2))) {
                BlockState other = level.getBlockState(near);
                if (!near.equals(pos) && other.is(state.getBlock())
                        && Upgrades.breakExtra(level, player, near.immutable(), other)) {
                    return;
                }
            }
        }
        if (random.nextInt(100) < 5 * active(player, Kind.ECHO)) {
            ECHOES.add(new Echo(player.getUUID(), MineCoins.reward(player, state) / 2,
                    level, pos.immutable(), state));
        } else if (random.nextInt(100) < 5 * active(player, Kind.GEOLOGIST)) {
            MineCoins.add(player, MineCoins.reward(player, state) / 2);
            effect(level, pos, state);
        }
    }

    /** Puts the vanilla enchantments the player owns onto a shop pickaxe. */
    static void apply(ServerPlayer player, ItemStack stack) {
        boolean silk = level(player, Kind.SILK) > 0
                && player.getAttachedOrElse(SAVED, Map.of()).getOrDefault(SILK_OFF, 0) == 0;
        set(player, stack, Enchantments.EFFICIENCY, level(player, Kind.EFFICIENCY));
        set(player, stack, Enchantments.FORTUNE, silk ? 0 : level(player, Kind.FORTUNE));
        set(player, stack, Enchantments.SILK_TOUCH, silk ? 1 : 0);
    }

    private static void set(ServerPlayer player, ItemStack stack, ResourceKey<Enchantment> key, int level) {
        var holder = player.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key);
        EnchantmentHelper.updateEnchantments(stack, enchantments -> enchantments.set(holder, level));
    }

    static void openShop(ServerPlayer player) {
        SimpleContainer icons = new SimpleContainer(27);
        fill(player, icons);
        player.openMenu(new SimpleMenuProvider(
                (id, inventory, opener) -> new Menu(id, inventory, icons),
                Component.literal("Зачарования")));
    }

    private static void fill(ServerPlayer player, SimpleContainer icons) {
        for (Kind kind : Kind.values()) {
            int level = level(player, kind);
            ItemStack icon = new ItemStack(net.minecraft.world.item.Items.ENCHANTED_BOOK);
            icon.set(DataComponents.ITEM_NAME,
                    Component.literal(kind.title + " " + level + "/" + kind.max));
            icon.set(DataComponents.LORE, new ItemLore(List.of(
                    Component.literal(kind.about),
                    Component.literal(level >= kind.max ? "Куплено полностью"
                            : "Цена: " + kind.price(level) + " MC"))));
            icons.setItem(kind.ordinal(), icon);
        }
    }

    private static void buy(ServerPlayer player, Kind kind) {
        if (player.level().dimension() != Bazaar.LEVEL) {
            return;
        }
        Map<String, Integer> copy = new HashMap<>(player.getAttachedOrElse(SAVED, Map.of()));
        int level = level(player, kind);
        if (level < kind.max) {
            long price = kind.price(level) * 100;
            long balance = player.getAttachedOrElse(MineCoins.BALANCE, 0L);
            if (balance < price) {
                player.sendSystemMessage(
                        Component.literal("Не хватает монет: нужно " + kind.price(level) + " MC."));
                return;
            }
            player.setAttached(MineCoins.BALANCE, balance - price);
            copy.put(kind.name(), level + 1);
            Sounds.play(player, net.minecraft.sounds.SoundEvents.PLAYER_LEVELUP);
        } else if (kind == Kind.SILK) {
            boolean off = copy.getOrDefault(SILK_OFF, 0) == 0;
            copy.put(SILK_OFF, off ? 1 : 0);
            player.sendSystemMessage(Component.literal("Шёлковое касание " + (off ? "выключено" : "включено")));
        } else {
            return;
        }
        save(player, copy);
    }

    /** For 10 dust: one free level of a random enchantment that is not maxed yet. */
    static void random(ServerPlayer player) {
        List<Kind> open = new ArrayList<>();
        for (Kind kind : Kind.values()) {
            if (level(player, kind) < kind.max) {
                open.add(kind);
            }
        }
        if (open.isEmpty() || !Dust.spend(player, 10)) {
            return;
        }
        Kind kind = open.get(ThreadLocalRandom.current().nextInt(open.size()));
        Map<String, Integer> copy = new HashMap<>(player.getAttachedOrElse(SAVED, Map.of()));
        copy.put(kind.name(), level(player, kind) + 1);
        save(player, copy);
        player.sendSystemMessage(Component.literal("Получено: " + kind.title));
    }

    private static void save(ServerPlayer player, Map<String, Integer> copy) {
        player.setAttached(SAVED, copy);
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (Pickaxes.tierOf(stack) > 0) {
                apply(player, stack);
            }
        }
    }

    /** A chest window used as a menu: items can never be taken out of it. */
    private static final class Menu extends ChestMenu {
        private final SimpleContainer icons;

        Menu(int id, Inventory inventory, SimpleContainer icons) {
            super(MenuType.GENERIC_9x3, id, inventory, icons, 3);
            this.icons = icons;
        }

        @Override
        public void clicked(int slot, int button, ClickType type, Player player) {
            if (player instanceof ServerPlayer serverPlayer) {
                if (type == ClickType.PICKUP && slot >= 0 && slot < Kind.values().length) {
                    buy(serverPlayer, Kind.values()[slot]);
                    fill(serverPlayer, icons);
                }
                sendAllDataToRemote();
            }
        }

        @Override
        public ItemStack quickMoveStack(Player player, int slot) {
            return ItemStack.EMPTY;
        }
    }
}
