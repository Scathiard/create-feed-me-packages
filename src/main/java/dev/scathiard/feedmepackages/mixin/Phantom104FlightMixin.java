package dev.scathiard.feedmepackages.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.scathiard.feedmepackages.compat.maid.MaidAccess;
import dev.scathiard.feedmepackages.compat.maid.phantom.v102.MaidPhantomTasks;
import dev.scathiard.feedmepackages.compat.maid.phantom.v102.PhantomMaidTaskAccess;
import dev.scathiard.feedmepackages.compat.maid.phantom.v102.PhantomMaidTaskState;
import dev.scathiard.feedmepackages.compat.maid.phantom.v104.Phantom104Flight;
import dev.scathiard.feedmepackages.compat.maid.phantom.v104.Phantom104Shape;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.yision.phantom.logistics.courier.AirCourierTask", remap = false)
public abstract class Phantom104FlightMixin implements PhantomMaidTaskAccess {
    @Unique private final PhantomMaidTaskState fmp$state = new PhantomMaidTaskState();

    @Override public PhantomMaidTaskState fmp$maidState() { return fmp$state; }

    @Inject(method = "save", at = @At("RETURN"), remap = false)
    private void fmp$save(HolderLookup.Provider registry, CompoundTag tag, CallbackInfoReturnable<CompoundTag> cir) {
        fmp$state.write(cir.getReturnValue());
    }

    @Inject(method = "load", at = @At("RETURN"), remap = false)
    private static void fmp$load(HolderLookup.Provider registry, CompoundTag tag, CallbackInfoReturnable<Object> cir) {
        if (cir.getReturnValue() instanceof PhantomMaidTaskAccess task)
            Phantom104Flight.loadMarker(task.fmp$maidState(), tag);
    }

    @Inject(method = "forPackageToPlayer", at = @At("RETURN"), remap = false)
    private static void fmp$markRecipient(UUID id, ItemStack box, ServerLevel level, UUID recipient,
            ResourceKey<Level> dimension, Vec3 position, Vec3 direction, Vec3 motion, ResourceKey<Level> sourceDimension,
            BlockPos sourcePort, UUID hudPlayer, UUID hudEntry, UUID source, CallbackInfoReturnable<Object> cir) {
        if (!Phantom104Flight.reserved(box)) return;
        var maid = MaidAccess.find(level.getServer(), com.simibubi.create.content.logistics.box.PackageItem.getAddress(box));
        if (maid != null && maid.getUUID().equals(recipient)) MaidPhantomTasks.remember(cir.getReturnValue(), maid);
    }

    @Inject(method = "forCarrierReturnToPlayer", at = @At("RETURN"), remap = false)
    private static void fmp$markCarrier(UUID id, ServerLevel level, UUID recipient, ResourceKey<Level> dimension,
            Vec3 position, Vec3 direction, Vec3 motion, CallbackInfoReturnable<Object> cir) {
        var maid = MaidPhantomTasks.maidByEntity(level.getServer(), recipient);
        if (maid != null) MaidPhantomTasks.rememberReturn(cir.getReturnValue(), maid);
    }

    @Inject(method = "resolveFlightTarget", at = @At("HEAD"), cancellable = true, remap = false)
    private void fmp$follow(MinecraftServer server, CallbackInfoReturnable<Object> cir) {
        Object target = Phantom104Flight.resolve(this, server);
        if (target != Phantom104Flight.NATIVE) cir.setReturnValue(target);
    }

    @WrapOperation(method = "doFinishDelivery", at = @At(value = "INVOKE", target = Phantom104Shape.WRAP_FINISH), remap = false)
    private boolean fmp$deliver(MinecraftServer server, ItemStack box, @Coerce Object mission,
            ResourceKey<Level> sourceDimension, BlockPos sourcePos, @Coerce Object sourcePort, UUID source,
            @Coerce Object targetPort, UUID target, UUID hudPlayer, UUID hudEntry, Operation<Boolean> original) {
        Boolean result = Phantom104Flight.deliver(this, server, box);
        return result != null ? result : original.call(server, box, mission, sourceDimension, sourcePos,
                sourcePort, source, targetPort, target, hudPlayer, hudEntry);
    }

    @Inject(method = "startCarrierReturn", at = @At("HEAD"), remap = false)
    private void fmp$return(MinecraftServer server, CallbackInfo ci) { Phantom104Flight.prepareReturn(this); }
}
