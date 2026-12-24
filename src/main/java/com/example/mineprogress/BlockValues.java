package com.example.mineprogress;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** Prices from data/mineprogress/block_values.json. Keys starting with # are block tags. */
public final class BlockValues {
    private static final Map<String, Long> BLOCKS = new HashMap<>();
    private static final Map<TagKey<Block>, Long> TAGS = new LinkedHashMap<>();
    private static long fallback = 5;

    public static void load() {
        try (Reader reader = new InputStreamReader(
                BlockValues.class.getResourceAsStream("/data/mineprogress/block_values.json"),
                StandardCharsets.UTF_8)) {
            JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
            for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
                String key = entry.getKey();
                long value = Math.round(entry.getValue().getAsDouble() * 100);
                if (key.equals("default")) {
                    fallback = value;
                } else if (key.startsWith("#")) {
                    TAGS.put(TagKey.create(Registries.BLOCK, ResourceLocation.parse(key.substring(1))), value);
                } else {
                    BLOCKS.put(key, value);
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read block_values.json", e);
        }
    }

    public static long of(BlockState state) {
        Long exact = BLOCKS.get(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
        if (exact != null) {
            return exact;
        }
        for (Map.Entry<TagKey<Block>, Long> entry : TAGS.entrySet()) {
            if (state.is(entry.getKey())) {
                return entry.getValue();
            }
        }
        return fallback;
    }
}
