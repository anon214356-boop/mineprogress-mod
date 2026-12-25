package com.example.mineprogress.client;

import com.example.mineprogress.Combo;
import com.example.mineprogress.Dust;
import com.example.mineprogress.Guide;
import com.example.mineprogress.MineCoins;
import com.example.mineprogress.MineProgressMod;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.InteractionResult;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.ResourceLocation;

import java.util.Locale;

public class MineProgressClient implements ClientModInitializer {
    private static final ResourceLocation PANEL = texture("panel");
    private static final ResourceLocation COIN = texture("coin");
    private static final ResourceLocation DUST = texture("dust");
    private static final int WIDTH = 118;
    private static final int HEIGHT = 36;

    private double shown;

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(MineProgressMod.MOD_ID, "textures/gui/" + name + ".png");
    }

    private static void image(GuiGraphics graphics, ResourceLocation id, int x, int y, int width, int height) {
        graphics.blit(RenderPipelines.GUI_TEXTURED, id, x, y, 0, 0, width, height, width, height);
    }

    @Override
    public void onInitializeClient() {
        // Right click with the handbook opens the bestiary instead of the plain book.
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (level instanceof ClientLevel && Guide.isGuide(player.getItemInHand(hand))) {
                Minecraft.getInstance().setScreen(new BestiaryScreen());
                return InteractionResult.FAIL; // do not tell the server to open the vanilla book
            }
            return InteractionResult.PASS;
        });

        HudElementRegistry.addLast(
                ResourceLocation.fromNamespaceAndPath(MineProgressMod.MOD_ID, "balance"),
                (graphics, tickCounter) -> {
                    Minecraft client = Minecraft.getInstance();
                    if (client.player == null) {
                        return;
                    }
                    long balance = client.player.getAttachedOrElse(MineCoins.BALANCE, 0L);
                    // The counter runs towards the real balance instead of jumping.
                    double step = (balance - shown) * Math.min(1.0, tickCounter.getGameTimeDeltaTicks() * 0.25);
                    shown = Math.abs(balance - shown) < 1 ? balance : shown + step;
                    long value = Math.round(shown);

                    int left = graphics.guiWidth() - WIDTH - 4;
                    image(graphics, PANEL, left, 4, WIDTH, HEIGHT);
                    image(graphics, COIN, left + 8, 10, 9, 9);
                    image(graphics, DUST, left + 8, 24, 9, 9);
                    String coins = String.format(Locale.ROOT, "%,d.%02d", value / 100, value % 100);
                    String dust = String.valueOf(client.player.getAttachedOrElse(Dust.AMOUNT, 0));
                    graphics.drawString(client.font, coins,
                            left + WIDTH - 8 - client.font.width(coins), 11, 0xFFFFD75E, true);
                    graphics.drawString(client.font, dust,
                            left + WIDTH - 8 - client.font.width(dust), 25, 0xFFD9B3FF, true);

                    int combo = client.player.getAttachedOrElse(Combo.MULTIPLIER, 10);
                    if (combo > 10) {
                        graphics.drawString(client.font, "Комбо x" + combo / 10.0 + " ("
                                        + client.player.getAttachedOrElse(Combo.SECONDS_LEFT, 0) + " с)",
                                6, 6, 0xFFFF8800, true);
                    }
                });
    }
}
