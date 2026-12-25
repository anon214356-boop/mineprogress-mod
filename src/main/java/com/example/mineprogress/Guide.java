package com.example.mineprogress;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.Commands;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.WrittenBookContent;

import java.util.Arrays;
import java.util.List;

/** The handbook: given once on the first join, and again with /guide. */
public final class Guide {
    private static final String TAG = "mineprogress_guide";

    private static final AttachmentType<Boolean> GIVEN = AttachmentRegistry.create(
            ResourceLocation.fromNamespaceAndPath(MineProgressMod.MOD_ID, "guide_given"),
            builder -> builder.persistent(Codec.BOOL).copyOnDeath());

    private static final String[] PAGES = {
            "СПРАВОЧНИК\n\nЛомайте блоки и получайте монеты (MC). Блоки, поставленные игроком, не платят.\n\nБаланс справа вверху.",
            "БАЗАР\n\nПравый клик Порталом или /bazaar.\n\nИзумруд: кирки и улучшения.\nЛазурит: зачарования.\nЗолото: колесо и пыль.",
            "КОМБО\n\nКопайте без пауз, и доход растёт. Отсчёт слева вверху.\n\nShift выключает копание по радиусу.",
            "СОБЫТИЯ\n\nРаз в 10-20 минут. Камень, глубинный сланец, золото и железо, алмазы, Незер, пыль или x2 на всё.",
            "КОЛЕСО\n\nСтавка: блоки в руке. 65% пусто, иначе от x2 до x50.\n\nРаз в 3 минуты, не во время событий.",
            "КОМАНДЫ\n\n/portal - вернуть портал\n/guide - эта книга\n/pickaxe - кирка\n/pickaxe get - вернуть кирку"
    };

    public static void register() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (!handler.player.getAttachedOrElse(GIVEN, false)) {
                give(handler.player);
            }
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(Commands.literal("guide").executes(context -> {
                    give(context.getSource().getPlayerOrException());
                    return 1;
                })));
    }

    public static boolean isGuide(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag()
                .getBooleanOr(TAG, false);
    }

    private static void give(ServerPlayer player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (isGuide(player.getInventory().getItem(i))) {
                return;
            }
        }
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        List<Filterable<Component>> pages = Arrays.stream(PAGES)
                .map(text -> Filterable.<Component>passThrough(Component.literal(text)))
                .toList();
        // Generation 2 cannot be copied on a crafting table.
        book.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(
                Filterable.passThrough("Справочник Шахтёра"), "MineProgress", 2, pages, true));
        CompoundTag tag = new CompoundTag();
        tag.putBoolean(TAG, true);
        book.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        if (player.getInventory().add(book)) {
            player.setAttached(GIVEN, true);
        }
    }
}
