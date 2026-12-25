package com.example.mineprogress;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/** One global bonus at a time, every 10-20 minutes. */
public final class MiniEvents {
    /** bonus is in percent; an empty set of blocks means every block. */
    private record Type(String name, String about, int bonus, int seconds, Set<Block> blocks) {
    }

    private static final Type[] TYPES = {
            new Type("Каменная лихорадка", "Камень и булыжник: +50% монет", 50, 120, Set.of(Blocks.STONE, Blocks.COBBLESTONE,
                    Blocks.ANDESITE, Blocks.DIORITE, Blocks.GRANITE)),
            new Type("Глубинный резонанс", "Глубинный сланец и туф: +75% монет", 75, 120, Set.of(Blocks.DEEPSLATE, Blocks.TUFF, Blocks.CALCITE,
                    Blocks.BASALT, Blocks.BLACKSTONE, Blocks.MOSS_BLOCK)),
            new Type("Золотая лихорадка", "Железная и золотая руда: +100% монет", 100, 120, Set.of(Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE,
                    Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE)),
            new Type("Алмазный шторм", "Алмазы, изумруды, лазурит: +150% монет", 150, 90, Set.of(Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE,
                    Blocks.EMERALD_ORE, Blocks.DEEPSLATE_EMERALD_ORE,
                    Blocks.LAPIS_ORE, Blocks.DEEPSLATE_LAPIS_ORE)),
            new Type("Незерская буря", "Блоки и руды Незера: +75% монет", 75, 120, Set.of(Blocks.NETHERRACK, Blocks.NETHER_QUARTZ_ORE,
                    Blocks.NETHER_GOLD_ORE, Blocks.ANCIENT_DEBRIS)),
            new Type("Пылевая буря", "Шанс найти пыль x3", 0, 120, Set.of()),
            new Type("Двойной удар", "Все блоки: монеты x2", 100, 90, Set.of())
    };

    private static final ServerBossEvent BAR = new ServerBossEvent(Component.empty(),
            BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.PROGRESS);
    private static Type active;
    private static int ticksLeft;

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            active = null;
            BAR.removeAllPlayers();
            ticksLeft = pause();
        });
        ServerTickEvents.END_SERVER_TICK.register(MiniEvents::tick);
        // Test command: /mpevent 1..6, only with cheats enabled.
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(Commands.literal("mpevent")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("number", IntegerArgumentType.integer(1, TYPES.length))
                                .executes(context -> {
                                    start(context.getSource().getServer(),
                                            TYPES[IntegerArgumentType.getInteger(context, "number") - 1]);
                                    return 1;
                                }))));
    }

    /** Extra percent the running event gives for this block. */
    static int bonus(BlockState state) {
        if (active == null || !(active.blocks().isEmpty() || active.blocks().contains(state.getBlock()))) {
            return 0;
        }
        return active.bonus();
    }

    static boolean isDoubleStrike() {
        return active != null && active.blocks().isEmpty() && active.bonus() > 0;
    }

    static boolean isActive() {
        return active != null;
    }

    static int dustFactor() {
        return active != null && active.name().equals("Пылевая буря") ? 3 : 1;
    }

    private static int pause() {
        return ThreadLocalRandom.current().nextInt(10 * 60 * 20, 20 * 60 * 20 + 1);
    }

    private static void start(MinecraftServer server, Type type) {
        active = type;
        ticksLeft = type.seconds() * 20;
        announce(server, type.name(), type.about());
    }

    /** Large text in the middle of the screen for every player. */
    private static void announce(MinecraftServer server, String title, String subtitle) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 70, 20));
            Sounds.play(player, net.minecraft.sounds.SoundEvents.NOTE_BLOCK_BELL.value());
            player.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(subtitle)));
            player.connection.send(new ClientboundSetTitleTextPacket(
                    Component.literal(title).withStyle(style -> style.withColor(0xFFD700))));
        }
    }

    private static void tick(MinecraftServer server) {
        ticksLeft--;
        if (active == null) {
            if (ticksLeft <= 0) {
                start(server, TYPES[ThreadLocalRandom.current().nextInt(TYPES.length)]);
            }
            return;
        }
        if (ticksLeft <= 0) {
            announce(server, "Событие закончилось", active.name());
            active = null;
            BAR.removeAllPlayers();
            ticksLeft = pause();
            return;
        }
        if (ticksLeft % 20 == 0) {
            BAR.setName(Component.literal(active.about() + " (" + ticksLeft / 20 + " с)"));
            BAR.setProgress(ticksLeft / (active.seconds() * 20.0f));
            // Re-add everyone so that players who joined or respawned see the bar.
            BAR.removeAllPlayers();
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                BAR.addPlayer(player);
            }
        }
    }
}
