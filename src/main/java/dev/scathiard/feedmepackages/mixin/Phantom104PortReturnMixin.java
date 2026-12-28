package dev.scathiard.feedmepackages.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.scathiard.feedmepackages.compat.maid.phantom.v104.Phantom104Flight;
import dev.scathiard.feedmepackages.compat.maid.phantom.v104.Phantom104Shape;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

/** Bypass only the online-player test. Queue materialization still sees a player-shaped return address. */
@Pseudo
@Mixin(targets = "com.yision.phantom.block.phantomport.PhantomPortReturnQueue", remap = false)
public abstract class Phantom104PortReturnMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = Phantom104Shape.WRAP_PENDING), remap = false)
    private boolean fmp$needsOnlinePlayer(@Coerce Object pending, Operation<Boolean> original) {
        return original.call(pending) && !Phantom104Flight.pendingMaid(pending, ServerLifecycleHooks.getCurrentServer());
    }
}
