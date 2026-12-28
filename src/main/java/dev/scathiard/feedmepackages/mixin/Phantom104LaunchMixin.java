package dev.scathiard.feedmepackages.mixin;

import dev.scathiard.feedmepackages.compat.maid.phantom.v104.Phantom104Flight;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.yision.phantom.logistics.courier.AirCourierDispatchService", remap = false)
public abstract class Phantom104LaunchMixin {
    @Inject(method = "resolvePackageTarget", at = @At("HEAD"), cancellable = true, remap = false)
    private static void fmp$target(ServerLevel level, ItemStack box, Vec3 origin, ResourceKey<Level> dimension,
                                   BlockPos port, CallbackInfoReturnable<Object> cir) {
        if (Phantom104Flight.reserved(box)) cir.setReturnValue(Phantom104Flight.packageTarget(level, box));
    }
}
