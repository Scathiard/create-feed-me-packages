package dev.scathiard.feedmepackages.mixin;

import dev.scathiard.feedmepackages.compat.maid.phantom.v104.Phantom104Flight;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.yision.phantom.logistics.address.PhantomAddressRules", remap = false)
public abstract class Phantom104AddressMixin {
    @Inject(method = "matchesPackage", at = @At("HEAD"), cancellable = true, remap = false)
    private static void fmp$notLocalMail(ItemStack box, String filter, CallbackInfoReturnable<Boolean> cir) {
        if (Phantom104Flight.reserved(box)) cir.setReturnValue(false);
    }
}
