package com.example.mineprogress.client;

import com.example.mineprogress.Combo;
import com.example.mineprogress.MineCoins;
import com.example.mineprogress.MineProgressMod;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

import java.util.Locale;

public class MineProgressClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        HudElementRegistry.addLast(
                ResourceLocation.fromNamespaceAndPath(MineProgressMod.MOD_ID, "balance"),
                (graphics, tickCounter) -> {
                    Minecraft client = Minecraft.getInstance();
                    if (client.player == null) {
                        return;
                    }
                    long balance = client.player.getAttachedOrElse(MineCoins.BALANCE, 0L);
                    String text = String.format(Locale.ROOT, "Монеты: %d.%02d MC", balance / 100, balance % 100);
                    int x = graphics.guiWidth() - client.font.width(text) - 6;
                    graphics.drawString(client.font, text, x, 6, 0xFFFFD700, true);
                    int combo = client.player.getAttachedOrElse(Combo.MULTIPLIER, 10);
                    if (combo > 10) {
                        graphics.drawString(client.font, "Комбо x" + combo / 10.0, 6, 6, 0xFFFF8800, true);
                    }
                });
    }
}
