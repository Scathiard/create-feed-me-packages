package dev.scathiard.feedmepackages.compat.maid.phantom.v104;

import dev.scathiard.feedmepackages.compat.maid.phantom.v102.PhantomMaidTaskMarker;
import java.util.UUID;

/** A RETURN marker names the sender. During the cargo leg the recipient may still be a native player or port. */
enum Phantom104Route {
    NATIVE, PARCEL, CARRIER, BLOCKED;

    static Phantom104Route select(PhantomMaidTaskMarker.Decoded mark, String mission, UUID target,
                                  boolean port, boolean reserved, UUID addressed) {
        if (mark.state() == PhantomMaidTaskMarker.State.CORRUPT) return BLOCKED;
        if (mission.equals("PACKAGE_TO_PLAYER")) {
            if (!reserved) return mark.outbound() ? BLOCKED : NATIVE;
            if (!mark.marked() || port || addressed == null || !addressed.equals(target)) return BLOCKED;
            return !mark.outbound() || target.equals(mark.maidId()) ? PARCEL : BLOCKED;
        }
        if (reserved || mark.outbound()) return BLOCKED;
        if (mark.marked() && mission.equals("CARRIER_RETURN_TO_PLAYER"))
            return !port && mark.maidId().equals(target) ? CARRIER : BLOCKED;
        return NATIVE;
    }
}
