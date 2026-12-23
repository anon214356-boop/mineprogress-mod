package com.example.mineprogress;

import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class MineProgressMod implements ModInitializer {
    public static final String MOD_ID = "mineprogress";
    private static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        LOGGER.info("MineProgress loaded");
    }
}
