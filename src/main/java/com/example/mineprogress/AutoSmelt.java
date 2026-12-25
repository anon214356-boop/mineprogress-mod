package com.example.mineprogress;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public final class AutoSmelt {
    public static List<ItemStack> convert(Entity entity, List<ItemStack> drops) {
        if (!(entity instanceof ServerPlayer player)) {
            return drops;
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
