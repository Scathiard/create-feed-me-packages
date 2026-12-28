package dev.scathiard.feedmepackages.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.scathiard.feedmepackages.compat.PhantomTaskSubmission;
import dev.scathiard.feedmepackages.compat.maid.phantom.v104.Phantom104Flight;
import dev.scathiard.feedmepackages.compat.maid.phantom.v104.Phantom104Shape;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

/** The locked MiniPhantomDispatch, launch geometry and both port references stay native. */
@Pseudo
@Mixin(targets = "com.yision.phantom.logistics.courier.AirCourierBeltHooks", remap = false)
public abstract class Phantom104BeltMixin {
    @WrapOperation(method = {"launchPackageCourier", "launchReturningCarrier"},
            at = @At(value = "INVOKE", target = Phantom104Shape.WRAP_ADD), remap = false)
    private static boolean fmp$admit(MinecraftServer server, @Coerce Object task, Operation<Boolean> original) {
        if (!Phantom104Flight.canSubmit(task, server)) return false;
        return PhantomTaskSubmission.submitBelt(server, task, () -> original.call(server, task));
    }

    @WrapOperation(method = "launchPackageCourier", at = @At(value = "INVOKE", target = Phantom104Shape.WRAP_HUD), remap = false)
    private static void fmp$notify(MinecraftServer server, @Coerce Object task, Operation<Void> original) {
        PhantomTaskSubmission.notifyBeltHud(() -> original.call(server, task));
    }
}
