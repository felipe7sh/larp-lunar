package gg.larp.minecraft.lunar.util;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class StaffModsTest {

    static class FakeStaffModClass {
        static final FakeStaffModClass XRAY = new FakeStaffModClass("Xray", 1);
        static final FakeStaffModClass BHOP = new FakeStaffModClass("Bhop", 2);
        private final String name;
        private final int ordinal;
        private boolean available;

        FakeStaffModClass(String name, int ordinal) {
            this.name = name;
            this.ordinal = ordinal;
        }

        public String getName() {
            return name;
        }

        public int getOrdinal() {
            return ordinal;
        }

        public boolean isAvailable() {
            return available;
        }

        public void setAvailable(boolean available) {
            this.available = available;
        }
    }

    static class NotAStaffModClass {
        public String hello() {
            return "x";
        }
    }

    @Test
    public void findsEveryStaticInstance() throws Exception {
        List<StaffMods.StaffMod> mods = StaffMods.fromClass(FakeStaffModClass.class);
        assertEquals(2, mods.size());
    }

    @Test
    public void keepsTheFlagSet() throws Exception {
        List<StaffMods.StaffMod> mods = StaffMods.fromClass(FakeStaffModClass.class);
        for (StaffMods.StaffMod mod : mods) {
            assertFalse((Boolean) mod.getter.invoke(mod.instance));
            mod.makeAvailable();
            assertTrue((Boolean) mod.getter.invoke(mod.instance));
        }
    }

    @Test
    public void ignoresClassesWithoutTheShape() throws Exception {
        assertTrue(StaffMods.fromClass(NotAStaffModClass.class).isEmpty());
    }
}