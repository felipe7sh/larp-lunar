package gg.larp.minecraft.lunar.util;

import org.junit.Test;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class LarpRuntimeSpecialItemsTest {

    static class FakeEntry {
        private boolean special;

        FakeEntry(boolean special) {
            this.special = special;
        }

        public boolean isSpecial() {
            return special;
        }
    }

    static class ThrowingEntry {
        private boolean special;
        private boolean boom;

        ThrowingEntry(boolean special, boolean boom) {
            this.special = special;
            this.boom = boom;
        }

        public boolean isSpecial() {
            if (boom) {
                throw new IllegalStateException("boom");
            }
            return special;
        }
    }

    static class NoFlagEntry {
        public boolean isSpecial() {
            return true;
        }
    }

    private static Map<Integer, Object> loadedStore(Object... entries) {
        Map<Integer, Object> store = new LinkedHashMap<>();
        int key = 100;
        for (Object entry : entries) {
            store.put(key++, entry);
        }
        return store;
    }

    @Test
    public void flipsEverySpecialEntry() {
        FakeEntry locked = new FakeEntry(true);
        FakeEntry unlocked = new FakeEntry(false);
        Map<Integer, Object> store = loadedStore(locked, unlocked);
        assertTrue(LarpRuntime.unlockSpecialItems(store, FakeEntry.class));
        assertFalse(locked.isSpecial());
        assertFalse(unlocked.isSpecial());
    }

    @Test
    public void skipsEntriesThatThrow() {
        ThrowingEntry good = new ThrowingEntry(true, false);
        ThrowingEntry bad = new ThrowingEntry(true, true);
        Map<Integer, Object> store = loadedStore(good, bad);
        assertTrue(LarpRuntime.unlockSpecialItems(store, ThrowingEntry.class));
        assertFalse(good.isSpecial());
    }

    @Test
    public void emptyStoreDoesNotSettle() {
        assertFalse(LarpRuntime.unlockSpecialItems(new HashMap<Integer, Object>(), FakeEntry.class));
    }

    @Test
    public void unloadedCatalogDoesNotSettle() {
        Map<Integer, Object> store = new HashMap<>();
        store.put(900001, new FakeEntry(true));
        assertFalse(LarpRuntime.unlockSpecialItems(store, FakeEntry.class));
    }

    @Test
    public void settledWhenNothingIsSpecial() {
        Map<Integer, Object> store = loadedStore(new FakeEntry(false));
        assertTrue(LarpRuntime.unlockSpecialItems(store, FakeEntry.class));
    }

    @Test
    public void settlesWhenTheFlagCannotBeProbed() {
        Map<Integer, Object> store = loadedStore(new NoFlagEntry());
        assertTrue(LarpRuntime.unlockSpecialItems(store, NoFlagEntry.class));
    }
}