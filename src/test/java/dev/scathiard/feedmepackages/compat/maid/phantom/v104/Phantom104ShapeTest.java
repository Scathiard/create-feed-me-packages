package dev.scathiard.feedmepackages.compat.maid.phantom.v104;

import dev.scathiard.feedmepackages.compat.maid.phantom.v102.PhantomMaidTaskMarker;
import dev.scathiard.feedmepackages.compat.maid.phantom.v102.PhantomMaidTaskMarker.Direction;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import static dev.scathiard.feedmepackages.compat.maid.phantom.v104.Phantom104Route.*;
import static org.junit.jupiter.api.Assertions.*;

class Phantom104ShapeTest {
    private static final String SERVER = "Lnet/minecraft/server/MinecraftServer;";
    private static final String ITEM = "Lnet/minecraft/world/item/ItemStack;";
    private static final String PLAYER = "Lnet/minecraft/server/level/ServerPlayer;";
    private static final String COURIER = "com/yision/phantom/logistics/courier/";
    private static final String PORT = "Lcom/yision/phantom/block/phantomport/";
    private static final String ID = "Ljava/util/UUID;";
    private final ClassNode task = new ClassNode(), manager = new ClassNode(), delivery = new ClassNode();

    Phantom104ShapeTest() {
        task.methods.add(new MethodNode(0, "prepareForDispatch", "(" + SERVER + ")Z", null, null));
        task.methods.add(new MethodNode(0, "tick", "(" + SERVER + ")Z", null, null));
        manager.methods.add(new MethodNode(Opcodes.ACC_STATIC, "addTask", "(" + SERVER + "L" + COURIER + "AirCourierTask;)Z", null, null));
        var finish = new MethodNode(Opcodes.ACC_STATIC, "finishDelivery", "(" + SERVER + ITEM
                + "Lcom/yision/phantom/entity/courier/AirCourierEntity$Mission;Lnet/minecraft/resources/ResourceKey;"
                + "Lnet/minecraft/core/BlockPos;" + PORT + "PhantomPortReference;" + ID + PORT
                + "PhantomPortBlockEntity;" + ID + ID + ID + ")Z", null, null);
        String give = "(" + PLAYER + ITEM + ")Z";
        finish.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, COURIER + "AirCourierDeliveryService", "givePackage", give));
        delivery.methods.add(finish);
        delivery.methods.add(new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, "givePackage", give, null, null));
    }

    @Test void nativeBooleanContractAndExactlyOneHandoffMatch() {
        assertTrue(Phantom104Shape.core(task, manager, delivery));
        assertTrue(Phantom104Shape.receives(delivery));
    }

    @Test void olderVoidContractIsNot104() {
        task.methods.getFirst().desc = "(" + SERVER + ")V";
        assertFalse(Phantom104Shape.core(task, manager, delivery));
        task.methods.getFirst().desc = "(" + SERVER + ")Z";
        manager.methods.getFirst().desc = "(" + SERVER + "L" + COURIER + "AirCourierTask;)V";
        assertFalse(Phantom104Shape.core(task, manager, delivery));
    }

    @Test void missingTickOrChangedPortReferenceIsRejected() {
        delivery.methods.getFirst().desc = delivery.methods.getFirst().desc.replace(PORT + "PhantomPortReference;", "");
        assertFalse(Phantom104Shape.core(task, manager, delivery));
        var fixture = new Phantom104ShapeTest();
        fixture.task.methods.removeLast();
        assertFalse(Phantom104Shape.core(fixture.task, fixture.manager, fixture.delivery));
    }

    @Test void missingOrUnreachableGivePackageDisablesReceipt() {
        delivery.methods.getFirst().instructions.clear();
        assertFalse(Phantom104Shape.receives(delivery));
        var fixture = new Phantom104ShapeTest();
        fixture.delivery.methods.removeLast();
        assertFalse(Phantom104Shape.receives(fixture.delivery));
        assertTrue(Phantom104Shape.core(fixture.task, fixture.manager, fixture.delivery));
    }

    private static PhantomMaidTaskMarker.Decoded mark(UUID maid, Direction direction) {
        return PhantomMaidTaskMarker.decode(UUID.randomUUID().toString(), maid.toString(), direction.name());
    }

    @Test void brokenIdentityNeverFallsThroughToAPlayer() {
        UUID maid = UUID.randomUUID(), other = UUID.randomUUID();
        var corrupted = PhantomMaidTaskMarker.decode(null, maid.toString(), "RETURN");
        var outbound = mark(maid, Direction.OUTBOUND);
        assertEquals(BLOCKED, select(corrupted, "PACKAGE_TO_PLAYER", other, false, false, null));
        assertEquals(BLOCKED, select(outbound, "PACKAGE_TO_PLAYER", other, false, true, maid));
        assertEquals(BLOCKED, select(outbound, "PACKAGE_TO_PLAYER", other, false, true, other));
        assertEquals(BLOCKED, select(outbound, "PACKAGE_TO_PLAYER", maid, true, true, maid));
        assertEquals(BLOCKED, select(outbound, "PACKAGE_TO_PLAYER", maid, false, false, null));
        assertEquals(PARCEL, select(outbound, "PACKAGE_TO_PLAYER", maid, false, true, maid));
    }

    @Test void senderMarkerDoesNotInterceptAnOrdinaryOutboundLeg() {
        UUID maid = UUID.randomUUID(), other = UUID.randomUUID();
        var sender = mark(maid, Direction.RETURN);
        assertEquals(NATIVE, select(sender, "PACKAGE_TO_PLAYER", other, false, false, null));
        assertEquals(NATIVE, select(sender, "PACKAGE_TO_AIRPORT", null, true, false, null));
        assertEquals(CARRIER, select(sender, "CARRIER_RETURN_TO_PLAYER", maid, false, false, null));
        assertEquals(BLOCKED, select(sender, "CARRIER_RETURN_TO_PLAYER", other, false, false, null));
        var ordinary = PhantomMaidTaskMarker.decode(null, null, null);
        assertEquals(NATIVE, select(ordinary, "CARRIER_RETURN_TO_PLAYER", other, false, false, null));
        assertEquals(BLOCKED, select(ordinary, "PACKAGE_TO_PLAYER", maid, false, true, maid));
    }
}
