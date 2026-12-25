package com.example.mineprogress.mixin;

import com.example.mineprogress.Guide;
import com.example.mineprogress.Pickaxes;
import com.example.mineprogress.Portal;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A dropped shop pickaxe disappears, so /pickaxe get cannot leave a second copy on the ground. */
@Mixin(ItemEntity.class)
public class ItemEntityMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void mineprogress$removeDroppedPickaxe(CallbackInfo ci) {
        ItemEntity self = (ItemEntity) (Object) this;
        if (self.level() instanceof ServerLevel && (Pickaxes.tierOf(self.getItem()) > 0 || Portal.isPortal(self.getItem()) || Guide.isGuide(self.getItem()))) {
            self.discard();
            ci.cancel();
        }
    }
}
