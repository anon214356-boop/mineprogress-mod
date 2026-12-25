package com.example.mineprogress.mixin;

import com.example.mineprogress.Guide;
import com.example.mineprogress.Pickaxes;
import com.example.mineprogress.Portal;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Mod items stay in the player's inventory: no chests, so no stored copies. */
@Mixin(Slot.class)
public class SlotMixin {
    @Shadow
    @Final
    public Container container;

    @Inject(method = "mayPlace", at = @At("HEAD"), cancellable = true)
    private void mineprogress$keepInInventory(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (!(container instanceof Inventory)
                && (Pickaxes.tierOf(stack) > 0 || Portal.isPortal(stack) || Guide.isGuide(stack))) {
            cir.setReturnValue(false);
        }
    }
}
