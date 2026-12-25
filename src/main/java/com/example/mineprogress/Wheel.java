package com.example.mineprogress;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Wheel of fortune (stake: the blocks in your hand) and the dust exchange. */
public final class Wheel {
    private static final int[] MULTIPLIERS = {0, 2, 3, 5, 10, 20, 50};
    private static final int[] WEIGHTS = {650, 180, 90, 45, 20, 10, 5}; // out of 1000
    private static final long COOLDOWN = 3 * 60 * 20;
    private static final long MAX_WIN = 10_000_000L; // 100 000 MC
    private static final int SPIN_TICKS = 60;

    /** {multiplier, win}. Saved at once, so leaving the game cannot cancel a result. */
    private static final AttachmentType<List<Long>> PENDING = AttachmentRegistry.create(
            ResourceLocation.fromNamespaceAndPath(MineProgressMod.MOD_ID, "wheel_pending"),
            builder -> builder.persistent(Codec.LONG.listOf()).copyOnDeath());

    private static final AttachmentType<Long> READY_AT = AttachmentRegistry.create(
            ResourceLocation.fromNamespaceAndPath(MineProgressMod.MOD_ID, "wheel_ready_at"),
            builder -> builder.persistent(Codec.LONG).copyOnDeath());

    private static final Map<UUID, Integer> SPINNING = new HashMap<>();

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTING.register(server -> SPINNING.clear());
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                List<Long> pending = player.getAttached(PENDING);
                if (pending == null) {
                    continue;
                }
                // After a relog there is no animation left, so the result is paid at once.
                int ticks = SPINNING.getOrDefault(player.getUUID(), 1) - 1;
                if (ticks > 0) {
                    SPINNING.put(player.getUUID(), ticks);
                    if (ticks % 5 == 0) {
                        show(player, "x" + MULTIPLIERS[1 + ticks / 5 % 6], "Колесо крутится...");
                        player.playNotifySound(SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.PLAYERS, 1, 1);
                    }
                    continue;
                }
                SPINNING.remove(player.getUUID());
                player.removeAttached(PENDING);
                long multiplier = pending.get(0);
                long win = pending.get(1);
                if (multiplier == 0) {
                    show(player, "Пустота", "Ставка сгорела");
                    Journal.award(player, "spin_lose");
                } else {
                    MineCoins.add(player, win);
                    Journal.award(player, "spin_win");
                    if (multiplier == 50) {
                        Journal.award(player, "jackpot");
                    }
                    show(player, "x" + multiplier, "Выигрыш: " + win / 100.0 + " MC");
                    player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1, 1);
                }
            }
        });
    }

    private static void show(ServerPlayer player, String title, String subtitle) {
        player.connection.send(new ClientboundSetTitlesAnimationPacket(0, 40, 10));
        player.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(subtitle)));
        player.connection.send(new ClientboundSetTitleTextPacket(Component.literal(title)));
    }

    private static void spin(ServerPlayer player) {
        ItemStack stake = player.getMainHandItem();
        long now = ((ServerLevel) player.level()).getServer().overworld().getGameTime();
        long wait = player.getAttachedOrElse(READY_AT, 0L) - now;
        String problem = null;
        if (MiniEvents.isActive()) {
            problem = "Во время события колесо не работает.";
        } else if (player.getAttached(PENDING) != null) {
            problem = "Колесо уже крутится.";
        } else if (wait > 0) {
            problem = "Колесо отдыхает ещё " + (wait + 19) / 20 + " с.";
        } else if (!(stake.getItem() instanceof BlockItem) || !stake.getComponentsPatch().isEmpty()) {
            problem = "Возьмите в руку обычные блоки, они станут ставкой.";
        }
        if (problem != null) {
            player.sendSystemMessage(Component.literal(problem));
            return;
        }
        long value = BlockValues.of(((BlockItem) stake.getItem()).getBlock().defaultBlockState())
                * stake.getCount();
        int roll = ThreadLocalRandom.current().nextInt(1000);
        int sector = 0;
        while (roll >= WEIGHTS[sector]) {
            roll -= WEIGHTS[sector++];
        }
        long multiplier = MULTIPLIERS[sector];
        stake.setCount(0);
        player.setAttached(PENDING, List.of(multiplier, Math.min(value * multiplier, MAX_WIN)));
        player.setAttached(READY_AT, now + COOLDOWN);
        SPINNING.put(player.getUUID(), SPIN_TICKS);
        player.closeContainer();
    }

    static void open(ServerPlayer player) {
        SimpleContainer icons = new SimpleContainer(27);
        icons.setItem(11, icon(Items.GOLD_INGOT, "Крутить колесо",
                "Ставка: все блоки в руке", "65% пусто, иначе x2, x3, x5, x10, x20, x50", "Раз в 3 минуты"));
        icons.setItem(14, icon(Items.EXPERIENCE_BOTTLE, "Случайное зачарование",
                "+1 уровень случайного зачарования", "Цена: 10 пыли"));
        icons.setItem(16, icon(Items.BARRIER, "Сбросить улучшения",
                "Вернёт половину потраченных монет", "Цена: 5 пыли"));
        player.openMenu(new SimpleMenuProvider(
                (id, inventory, opener) -> new Menu(id, inventory, icons),
                Component.literal("Колесо и пыль")));
    }

    private static ItemStack icon(Item item, String name, String... lines) {
        ItemStack stack = new ItemStack(item);
        stack.set(DataComponents.ITEM_NAME, Component.literal(name));
        stack.set(DataComponents.LORE, new ItemLore(
                java.util.Arrays.stream(lines).<Component>map(Component::literal).toList()));
        return stack;
    }

    /** A chest window used as a menu: items can never be taken out of it. */
    private static final class Menu extends ChestMenu {
        Menu(int id, Inventory inventory, SimpleContainer icons) {
            super(MenuType.GENERIC_9x3, id, inventory, icons, 3);
        }

        @Override
        public void clicked(int slot, int button, ClickType type, Player player) {
            if (player instanceof ServerPlayer serverPlayer) {
                if (type == ClickType.PICKUP && serverPlayer.level().dimension() == Bazaar.LEVEL) {
                    if (slot == 11) {
                        spin(serverPlayer);
                    } else if (slot == 14) {
                        Enchants.random(serverPlayer);
                    } else if (slot == 16) {
                        Upgrades.reset(serverPlayer);
                    }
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
