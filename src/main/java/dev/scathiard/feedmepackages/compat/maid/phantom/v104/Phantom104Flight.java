package dev.scathiard.feedmepackages.compat.maid.phantom.v104;

import com.simibubi.create.content.logistics.box.PackageItem;
import dev.scathiard.feedmepackages.FeedMePackages;
import dev.scathiard.feedmepackages.compat.maid.MaidAccess;
import dev.scathiard.feedmepackages.compat.maid.MaidCompatibility;
import dev.scathiard.feedmepackages.compat.maid.phantom.PhantomMaidCompat;
import dev.scathiard.feedmepackages.compat.maid.phantom.v102.MaidPhantomTasks;
import dev.scathiard.feedmepackages.compat.maid.phantom.v102.PhantomMaidTaskAccess;
import dev.scathiard.feedmepackages.compat.maid.phantom.v102.PhantomMaidTaskMarker;
import dev.scathiard.feedmepackages.compat.maid.phantom.v102.PhantomMaidTaskState;
import dev.scathiard.feedmepackages.logistics.ReceiveService;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Only recipient lookup and the final handoff belong to FMP. Phantom owns the task and its port references. */
public final class Phantom104Flight {
    private Phantom104Flight() {}
    public static final Object NATIVE = new Object();
    private static final String ROOT = "com.yision.phantom.logistics.courier.";
    private record Api(Field id, Field targetId, Field targetPort, Field sourceId, Field sourcePort,
                       Field dimension, Field mission, Field box, Constructor<?> playerTarget,
                       Constructor<?> flightTarget, Method canTarget, Method pendingPlayer) {}
    private static final class Holder {
        private static final Api API = bind();
    }
    public static boolean available() { return Holder.API != null; }

    private static Field field(Class<?> type, String name) throws NoSuchFieldException {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static Api bind() {
        try {
            var task = Class.forName(ROOT + "AirCourierTask");
            if (!PhantomMaidTaskAccess.class.isAssignableFrom(task))
                throw new IllegalStateException("Phantom task ownership hook missing");
            var player = Class.forName(ROOT + "AirCourierTarget$PlayerTarget")
                    .getDeclaredConstructor(UUID.class, ResourceKey.class);
            var flight = Class.forName(ROOT + "AirCourierTask$FlightTarget")
                    .getDeclaredConstructor(ServerLevel.class, ServerPlayer.class, Vec3.class, Vec3.class, double.class);
            var pending = Class.forName("com.yision.phantom.block.phantomport.PhantomPortReturnQueue$PendingReturnCarrier")
                    .getDeclaredMethod("playerId");
            player.setAccessible(true);
            flight.setAccessible(true);
            pending.setAccessible(true);
            return new Api(field(task, "id"), field(task, "targetPlayerId"), field(task, "targetPhantomPortPos"),
                    field(task, "sourcePlayerId"), field(task, "sourcePhantomPortPos"), field(task, "currentDimension"),
                    field(task, "mission"), field(task, "box"), player, flight,
                    Class.forName(ROOT + "AirCourierDimensionRules").getMethod("canTarget", ServerLevel.class, ResourceKey.class),
                    pending);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            FeedMePackages.LOGGER.warn("FMP Phantom 1.0.4 maid interfaces unavailable", unavailable);
            return null;
        }
    }

    public static boolean reserved(ItemStack box) {
        return PackageItem.isPackage(box) && PackageItem.getAddress(box).startsWith(MaidAccess.ADDRESS_PREFIX);
    }

    public static boolean canTarget(ServerLevel origin, LivingEntity maid) {
        if (origin == null || !available() || maid == null || !maid.isAlive() || maid.isRemoved()) return false;
        try {
            return (boolean) Holder.API.canTarget.invoke(null, origin, maid.level().dimension());
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Phantom dimension check failed", error);
        }
    }

    public static Object packageTarget(ServerLevel level, ItemStack box) {
        if (!PhantomMaidCompat.ready() || !MaidCompatibility.enabled()) return null;
        var maid = MaidAccess.find(level.getServer(), PackageItem.getAddress(box));
        if (!canTarget(level, maid) || !MaidCompatibility.canReceive(maid, box)) return null;
        try {
            return Holder.API.playerTarget.newInstance(maid.getUUID(), maid.level().dimension());
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Cannot build Phantom maid destination", error);
        }
    }

    public static boolean pendingMaid(Object pending, MinecraftServer server) {
        if (!PhantomMaidCompat.ready() || server == null) return false;
        try {
            var id = (UUID) Holder.API.pendingPlayer.invoke(pending);
            return MaidPhantomTasks.maidByEntity(server, id) != null;
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Phantom return queue lookup failed", error);
        }
    }

    private static Object get(Field field, Object task) {
        try { return field.get(task); }
        catch (IllegalAccessException error) { throw new IllegalStateException("Phantom task field inaccessible", error); }
    }

    /** An absent marker means native mail. A present but empty marker must survive reload as corrupt. */
    public static void loadMarker(PhantomMaidTaskState state, CompoundTag saved) {
        String key = PhantomMaidTaskState.KEY;
        if (saved.contains(key, Tag.TAG_COMPOUND)
                && saved.getCompound(key).getString(PhantomMaidTaskMarker.KEY_TASK).isBlank()) {
            var damaged = saved.getCompound(key).copy();
            damaged.putBoolean("malformed", true);
            saved = new CompoundTag();
            saved.put(key, damaged);
        }
        state.read(saved);
    }

    private static PhantomMaidTaskMarker.Decoded marker(Object task) {
        return ((PhantomMaidTaskAccess) task).fmp$maidState().marker((UUID) get(Holder.API.id, task));
    }

    private static Phantom104Route route(Object task) {
        var api = Holder.API;
        var box = (ItemStack) get(api.box, task);
        boolean reserved = reserved(box);
        return Phantom104Route.select(marker(task), ((Enum<?>) get(api.mission, task)).name(),
                (UUID) get(api.targetId, task), get(api.targetPort, task) != null, reserved,
                reserved ? MaidAccess.recipient(PackageItem.getAddress(box)) : null);
    }

    public static boolean canSubmit(Object task, MinecraftServer server) {
        if (task == null) return false;
        if (!available()) return true;
        var route = route(task);
        if (route == Phantom104Route.BLOCKED) return false;
        if (route != Phantom104Route.NATIVE) return PhantomMaidCompat.ready();
        // A failed carrier marker must leave the item on the belt, not create an orphaned "player" task.
        return !((Enum<?>) get(Holder.API.mission, task)).name().equals("CARRIER_RETURN_TO_PLAYER")
                || MaidPhantomTasks.maidByEntity(server, (UUID) get(Holder.API.targetId, task)) == null;
    }

    @SuppressWarnings("unchecked")
    private static LivingEntity recipient(Object task, MinecraftServer server, Phantom104Route route) {
        if (!PhantomMaidCompat.flightReady()) return null;
        var api = Holder.API;
        var maid = MaidPhantomTasks.maidByEntity(server, (UUID) get(api.targetId, task));
        var origin = server.getLevel((ResourceKey<Level>) get(api.dimension, task));
        if (!canTarget(origin, maid)) return null;
        if (route == Phantom104Route.PARCEL && (!MaidAccess.resolve(maid).active()
                || !MaidCompatibility.canReceive(maid, (ItemStack) get(api.box, task)))) return null;
        return maid;
    }

    /** NATIVE delegates. Null deliberately tells Phantom to pause an unreachable or unsafe route. */
    public static Object resolve(Object task, MinecraftServer server) {
        if (!available()) return NATIVE;
        var route = route(task);
        if (route == Phantom104Route.NATIVE) return NATIVE;
        if (route == Phantom104Route.BLOCKED) return null;
        var maid = recipient(task, server, route);
        if (maid == null) return null;
        var landing = maid.position().add(0, maid.getBbHeight() * .55, 0);
        try {
            return Holder.API.flightTarget.newInstance(maid.level(), null, landing.add(0, 4, 0), landing, .8);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Phantom flight target unavailable", error);
        }
    }

    /** Null delegates to Phantom. It still inspects the original box to decide whether to start a return. */
    public static Boolean deliver(Object task, MinecraftServer server, ItemStack box) {
        if (!available()) return null;
        var route = route(task);
        if (route == Phantom104Route.NATIVE) return null;
        if (route == Phantom104Route.BLOCKED) return false;
        var maid = recipient(task, server, route);
        if (maid == null) return false;
        return route == Phantom104Route.PARCEL
                ? ReceiveService.receive(MaidAccess.endpoint(maid), box.copy())
                : MaidCompatibility.returnCarrier(maid, MaidPhantomTasks.nativeCarrier());
    }

    public static void prepareReturn(Object task) {
        if (!available()) return;
        var mark = marker(task);
        if (!mark.marked()) return;
        if (mark.outbound()) {
            // The recipient is not the owner of the empty carrier.
            MaidPhantomTasks.forget(task);
        } else if (get(Holder.API.sourcePort, task) == null) {
            try { Holder.API.sourceId.set(task, mark.maidId()); }
            catch (IllegalAccessException error) { throw new IllegalStateException("Cannot restore Phantom sender", error); }
        }
    }
}
