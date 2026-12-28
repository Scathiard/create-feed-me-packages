package dev.scathiard.feedmepackages.compat.maid.phantom.v104;

import java.io.IOException;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** Read only bytecode during mixin selection. Never link a Phantom class on an optional classpath. */
public record Phantom104Shape(boolean detected, boolean dispatch, boolean receive, boolean flight,
                              boolean port, boolean belt) {
    private static final String COURIER = "com/yision/phantom/logistics/courier/";
    private static final String PORT = "com/yision/phantom/block/phantomport/";
    private static final String TASK = COURIER + "AirCourierTask";
    private static final String DELIVERY = COURIER + "AirCourierDeliveryService";
    private static final String MANAGER = COURIER + "AirCourierTaskManager";
    private static final String QUEUE = PORT + "PhantomPortReturnQueue";
    private static final String PENDING = QUEUE + "$PendingReturnCarrier";
    private static final String SERVER = "Lnet/minecraft/server/MinecraftServer;";
    private static final String LEVEL = "Lnet/minecraft/server/level/ServerLevel;";
    private static final String PLAYER = "Lnet/minecraft/server/level/ServerPlayer;";
    private static final String ITEM = "Lnet/minecraft/world/item/ItemStack;";
    private static final String POS = "Lnet/minecraft/core/BlockPos;";
    private static final String KEY = "Lnet/minecraft/resources/ResourceKey;";
    private static final String VEC = "Lnet/minecraft/world/phys/Vec3;";
    private static final String UUID = "Ljava/util/UUID;";
    private static final String MISSION = "Lcom/yision/phantom/entity/courier/AirCourierEntity$Mission;";
    private static final String TAG = "Lnet/minecraft/nbt/CompoundTag;";
    private static final String NBT = "(Lnet/minecraft/core/HolderLookup$Provider;" + TAG + ")";
    private static final String BOOL = "(" + SERVER + ")Z";
    private static final String ADD = "(" + SERVER + "L" + TASK + ";)Z";
    private static final String HUD = "(" + SERVER + "L" + TASK + ";)V";
    private static final String BELT = "(Lcom/simibubi/create/content/kinetics/belt/BeltBlockEntity;"
            + "Lcom/simibubi/create/content/kinetics/belt/transport/TransportedItemStack;)Z";
    private static final String FINISH = "(" + SERVER + ITEM + MISSION + KEY + POS + "L" + PORT
            + "PhantomPortReference;" + UUID + "L" + PORT + "PhantomPortBlockEntity;" + UUID + UUID + UUID + ")Z";
    public static final String GIVE = "givePackage(" + PLAYER + ITEM + ")Z";
    public static final String WRAP_FINISH = "L" + DELIVERY + ";finishDelivery" + FINISH;
    public static final String WRAP_PENDING = "L" + PENDING + ";isPlayerReturn()Z";
    public static final String WRAP_ADD = "L" + MANAGER + ";addTask" + ADD;
    public static final String WRAP_HUD = "L" + COURIER + "hud/AirCourierHudSync;onCourierTaskStarted" + HUD;

    @FunctionalInterface public interface Reader {
        ClassNode read(String dottedName) throws ClassNotFoundException, IOException;
    }

    public static Phantom104Shape inspect(Reader reader) throws ClassNotFoundException, IOException {
        var task = reader.read(TASK.replace('/', '.'));
        var manager = reader.read(MANAGER.replace('/', '.'));
        if (!method(task, "prepareForDispatch", BOOL, false) && !method(manager, "addTask", ADD, true))
            return new Phantom104Shape(false, false, false, false, false, false);
        var delivery = reader.read(DELIVERY.replace('/', '.'));
        var data = reader.read((COURIER + "AirCourierTaskSavedData").replace('/', '.'));
        var dispatch = reader.read((COURIER + "AirCourierDispatchService").replace('/', '.'));
        var belt = reader.read((COURIER + "AirCourierBeltHooks").replace('/', '.'));
        var queue = reader.read(QUEUE.replace('/', '.'));
        var pending = reader.read(PENDING.replace('/', '.'));
        var address = reader.read("com.yision.phantom.logistics.address.PhantomAddressRules");
        var rules = reader.read((COURIER + "AirCourierDimensionRules").replace('/', '.'));
        var target = reader.read((TASK + "$FlightTarget").replace('/', '.'));
        var player = reader.read((COURIER + "AirCourierTarget$PlayerTarget").replace('/', '.'));
        boolean core = core(task, manager, delivery)
                && method(data, "getTasks", "()Ljava/util/Collection;", false)
                && method(dispatch, "resolvePackageTarget", "(" + LEVEL + ITEM + VEC + KEY + POS + ")L" + COURIER + "AirCourierTarget;", true);
        boolean receive = core && receives(delivery);
        boolean flight = core && method(rules, "canTarget", "(" + LEVEL + KEY + ")Z", true)
                && method(address, "matchesPackage", "(" + ITEM + "Ljava/lang/String;)Z", true)
                && method(player, "<init>", "(" + UUID + KEY + ")V", false)
                && method(target, "<init>", "(" + LEVEL + PLAYER + VEC + VEC + "D)V", false)
                && flight(task);
        boolean port = core && method(pending, "playerId", "()" + UUID, false)
                && method(pending, "isPlayerReturn", "()Z", false)
                && method(queue, "tick", "()V", false)
                && once(queue, "tick", "()V", PENDING, "isPlayerReturn", "()Z")
                && once(queue, "tick", "()V", DELIVERY, "resolvePlayer", "(" + SERVER + UUID + ")" + PLAYER)
                && once(queue, "tick", "()V", QUEUE, "tryQueueStoredReturnCarrier", "(L" + PENDING + ";)Z");
        boolean launch = core && method(belt, "launchPackageCourier", BELT, true)
                && method(belt, "launchReturningCarrier", BELT, true)
                && once(belt, "launchPackageCourier", BELT, MANAGER, "addTask", ADD)
                && once(belt, "launchReturningCarrier", BELT, MANAGER, "addTask", ADD)
                && once(belt, "launchPackageCourier", BELT, COURIER + "hud/AirCourierHudSync", "onCourierTaskStarted", HUD)
                && once(belt, "launchPackageCourier", BELT, TASK, "setPortReferences",
                        "(L" + PORT + "PhantomPortReference;L" + PORT + "PhantomPortReference;)V");
        return new Phantom104Shape(true, core, receive, flight, port, launch);
    }

    static boolean core(ClassNode task, ClassNode manager, ClassNode delivery) {
        return method(task, "prepareForDispatch", BOOL, false) && method(task, "tick", BOOL, false)
                && method(manager, "addTask", ADD, true) && method(delivery, "finishDelivery", FINISH, true);
    }

    static boolean receives(ClassNode delivery) {
        return method(delivery, "givePackage", "(" + PLAYER + ITEM + ")Z", true)
                && once(delivery, "finishDelivery", FINISH, DELIVERY, "givePackage", "(" + PLAYER + ITEM + ")Z");
    }

    private static boolean flight(ClassNode task) {
        String motion = VEC + VEC + VEC;
        return field(task, "id", UUID) && method(task, "id", "()" + UUID, false) && method(task, "markRemoved", "()V", false)
                && method(task, "save", NBT + TAG, false) && method(task, "load", NBT + "L" + TASK + ";", true)
                && method(task, "forPackageToPlayer", "(" + UUID + ITEM + LEVEL + UUID + KEY
                        + motion + KEY + POS + UUID + UUID + UUID + ")L" + TASK + ";", true)
                && method(task, "forCarrierReturnToPlayer", "(" + UUID + LEVEL + UUID + KEY + motion + ")L" + TASK + ";", true)
                && method(task, "resolveFlightTarget", "(" + SERVER + ")L" + TASK + "$FlightTarget;", false)
                && method(task, "startCarrierReturn", "(" + SERVER + ")V", false)
                && method(task, "doFinishDelivery", "(" + SERVER + LEVEL + ")V", false)
                && once(task, "doFinishDelivery", "(" + SERVER + LEVEL + ")V", DELIVERY, "finishDelivery", FINISH)
                && field(task, "sourcePhantomPortPos", POS) && field(task, "targetPhantomPortPos", POS)
                && field(task, "sourcePlayerId", UUID) && field(task, "targetPlayerId", UUID)
                && field(task, "currentDimension", KEY) && field(task, "mission", MISSION) && field(task, "box", ITEM);
    }

    private static boolean field(ClassNode node, String name, String descriptor) {
        return node.fields.stream().anyMatch(f -> f.name.equals(name) && f.desc.equals(descriptor)
                && (f.access & Opcodes.ACC_STATIC) == 0);
    }

    private static boolean method(ClassNode node, String name, String descriptor, boolean isStatic) {
        return node.methods.stream().anyMatch(m -> m.name.equals(name) && m.desc.equals(descriptor)
                && ((m.access & Opcodes.ACC_STATIC) != 0) == isStatic);
    }

    private static boolean once(ClassNode node, String name, String desc, String owner, String call, String signature) {
        int count = 0;
        for (var m : node.methods) {
            if (!m.name.equals(name) || !m.desc.equals(desc)) continue;
            for (var instruction : m.instructions)
                if (instruction instanceof MethodInsnNode op && op.owner.equals(owner)
                        && op.name.equals(call) && op.desc.equals(signature)) count++;
        }
        return count == 1;
    }
}
