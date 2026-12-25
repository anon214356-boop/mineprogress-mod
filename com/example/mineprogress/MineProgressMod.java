package com.example.mineprogress;

import net.fabricmc.api.ModInitializer;

public class MineProgressMod implements ModInitializer {
    public static final String MOD_ID = "mineprogress";

    @Override
    public void onInitialize() {
        MineCoins.register();
        Pickaxes.register();
        Bazaar.register();
        Portal.register();
        Upgrades.register();
        Combo.register();
        MiniEvents.register();
        Enchants.register();
        Dust.register();
        Wheel.register();
        Guide.register();
        Journal.register();
    }
}
