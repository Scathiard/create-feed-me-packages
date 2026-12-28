package dev.scathiard.feedmepackages.mixin;

import dev.scathiard.feedmepackages.compat.maid.phantom.v104.Phantom104Shape;
import dev.scathiard.feedmepackages.logistics.ReceiveService;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Phantom now preflights vanilla inventory space before Inventory.add can see a parcel. */
@Pseudo
@Mixin(targets = "com.yision.phantom.logistics.courier.AirCourierDeliveryService", remap = false)
public abstract class Phantom104ReceiveMixin {
    @Inject(method = Phantom104Shape.GIVE, at = @At("HEAD"), cancellable = true, remap = false)
    private static void fmp$receive(ServerPlayer player, ItemStack box, CallbackInfoReturnable<Boolean> cir) {
        if (ReceiveService.receive(player, box.copy())) cir.setReturnValue(true);
    }
}
