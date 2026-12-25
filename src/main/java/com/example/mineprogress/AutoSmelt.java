package com.example.mineprogress;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public final class AutoSmelt {
    private static final int[] DOUBLE_CHANCE = {0, 5, 10, 20, 30};

    public static List<ItemStack> convert(Entity entity, BlockState state, List<ItemStack> drops) {
        if (!(entity instanceof ServerPlayer player)) {
            return drops;
        }
        // Only ores, and never the ore block itself, so placed blocks cannot be duplicated.
        if (BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().endsWith("_ore")
                && Pickaxes.tierOf(player.getMainHandItem()) > 0
                && ThreadLocalRandom.current().nextInt(100)
                        < DOUBLE_CHANCE[Upgrades.level(player, Upgrades.Kind.FORTUNE)]) {
            List<ItemStack> doubled = new ArrayList<>(drops);
            for (ItemStack drop : drops) {
                if (!drop.is(state.getBlock().asItem())) {
                    doubled.add(drop.copy());
                }
            }
            drops = doubled;
        }
        int level = Enchants.active(player, Enchants.Kind.AUTOSMELT);
        if (level == 0 || level == 1 && ThreadLocalRandom.current().nextBoolean()) {
            return drops;
        }
        List<ItemStack> result = new ArrayList<>();
        for (ItemStack drop : drops) {
            if (drop.is(Items.RAW_IRON)) {
                result.add(new ItemStack(Items.IRON_INGOT, drop.getCount()));
            } else if (drop.is(Items.RAW_GOLD)) {
                result.add(new ItemStack(Items.GOLD_INGOT, drop.getCount()));
            } else if (drop.is(Items.RAW_COPPER)) {
                result.add(new ItemStack(Items.COPPER_INGOT, drop.getCount()));
            } else if (level == 3 && drop.is(Items.GOLD_NUGGET)) {
                result.add(drop.copyWithCount(Math.min(64, drop.getCount() * 2)));
            } else {
                result.add(drop);
            }
        }
        return result;
    }
}
