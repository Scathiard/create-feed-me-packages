package dev.scathiard.feedmepackages.compat.maid.phantom;

import dev.scathiard.feedmepackages.compat.maid.phantom.v102.*;
import dev.scathiard.feedmepackages.mixin.OptionalMixins;

/** Shared launch/return-queue ports; flight behavior stays in the matching native-version adapter. */
public final class PhantomMaidCompat {
    private PhantomMaidCompat() {}
    public static boolean modern104() { return OptionalMixins.phantom104(); }
    public static boolean modern() { return dev.scathiard.feedmepackages.compat.maid.phantom.v103.Phantom103Flight.enabled(); }
    public static boolean classic() { return OptionalMixins.phantom100FlightCompatible(); }
    public static boolean enabled() { return modern104() ? flightReady() : modern() || classic() || Phantom102Gate.enabled(); }
    public static boolean flightReady() {
        if (modern104()) return OptionalMixins.phantom104FlightCompatible()
                && dev.scathiard.feedmepackages.compat.maid.phantom.v104.Phantom104Flight.available();
        return modern() ? OptionalMixins.phantom103FlightCompatible()
                : (classic() || Phantom102Gate.enabled() && OptionalMixins.phantom102FlightCompatible())
                    && MaidPhantomTasks.available() && MaidPhantomFlight.available();
    }
    public static boolean ready() {
        if (modern104()) return flightReady() && portReady();
        return flightReady() && OptionalMixins.phantom102Compatible() && (classic() || OptionalMixins.phantom102BeltCompatible())
                && portReady();
    }
    public static boolean portReady() {
        if (modern104()) return OptionalMixins.phantom104PortCompatible() && OptionalMixins.phantom104BeltCompatible();
        return modern() ? OptionalMixins.phantom103PortCompatible() && OptionalMixins.phantom103BeltCompatible()
                : OptionalMixins.phantom102PortReturnCompatible() && MaidPhantomPortReturn.available();
    }
}
