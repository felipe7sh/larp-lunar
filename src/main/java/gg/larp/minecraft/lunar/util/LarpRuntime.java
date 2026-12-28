package gg.larp.minecraft.lunar.util;

import com.lunarclient.websocket.cosmetic.v2.CosmeticService;
import gg.larp.minecraft.log.Log;
import gg.larp.minecraft.util.io.AtomicFiles;
import gg.larp.minecraft.util.os.OS;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class LarpRuntime {
    private static final Log log = Log.get("lunar", "larp");

    private static final String[] CAPE_YEARS = {"2011", "2012", "2013", "2015", "2016"};
    private static final int CAPE_ID_BASE = 900001;
    // the Mojang staff capes, ids continue after the MineCon block
    private static final int MOJANG_ID_BASE = CAPE_ID_BASE + 10;
    private static final String[] MOJANG_KEYS = {"mojang", "mojang_classic", "mojang_studios"};
    private static final String[] MOJANG_NAMES = {"Mojang Cape", "Classic Mojang Cape", "Mojang Studios Cape"};
    // Lunar staff cloaks in the local catalog, unlocked by clearing their "special" flag
    private static final int[] STAFF_CAPE_IDS = {9372, 9371, 9370, 8398, 5623, 5255, 5147, 3728, 1984, 1467, 1103};

    private static final String CAPE_FILE_PREFIX = "larp_minecon_";
    private static final String CAPE_RESOURCE_PREFIX = "minecon_";
    private static final String CAPE_DIR = "dev_cosmetics/cloaks/";
    private static final String CAPE_CATEGORY = "cloak";

    private static volatile boolean capesSettled;
    private static volatile boolean refreshPending;

    private LarpRuntime() {
    }

    public static void bootstrap() {

        Path assets = lunarAssetsDir();
        if (assets != null) {
            try {
                writeCapeTextures(assets);
            } catch (Throwable t) {
                log.warn("larp: could not pre-write cape textures: %s", t.toString());
            }
        }
        Thread t = new Thread(() -> {
            long deadline = System.currentTimeMillis() + 600000L;
            while (System.currentTimeMillis() < deadline) {
                requestRefresh();
                if (capesSettled) {
                    return;
                }
                try {
                    Thread.sleep(5000L);
                } catch (InterruptedException e) {
                    return;
                }
            }
        }, "larp");
        t.setDaemon(true);
        t.start();
    }

    public static void onCosmeticLogin() {
        requestRefresh();
    }

    private static Object staffModHandler;
    private static volatile boolean staffModsEnabled;

    /** Called from the staff-mod handler mixin as soon as Lunar registers its Apollo message handler. */
    public static void onStaffModHandler(Object handler) {
        if (staffModHandler != null) {
            return;
        }
        staffModHandler = handler;
        Thread t = new Thread(() -> {
            for (int attempt = 0; attempt < 24 && !staffModsEnabled; attempt++) {
                try {
                    Thread.sleep(2500L);
                } catch (InterruptedException e) {
                    return;
                }
                if (enableStaffMods(handler)) {
                    return;
                }
            }
        }, "larp-staff-mods");
        t.setDaemon(true);
        t.start();
    }

    /**
     * Enables Lunar's staff mods (xray, bhop, nametags) locally by invoking the staff-mod handler's apply method
     * with every staff mod ordinal, the same call Lunar's backend triggers with an {@code EnableStaffModsMessage}
     * for staff accounts. Retried for a minute because the module manager may not be ready at handler
     * registration time; the call is idempotent.
     */
    private static boolean enableStaffMods(Object handler) {
        try {
            Method enable = null;
            for (Method m : handler.getClass().getDeclaredMethods()) {
                Class<?>[] params = m.getParameterTypes();
                if (params.length == 3 && params[0] == List.class
                        && params[1] == boolean.class && params[2] == boolean.class) {
                    enable = m;
                    break;
                }
            }
            if (enable == null) {
                return false;
            }
            enable.setAccessible(true);
            List<Integer> ordinals = new ArrayList<>();
            ordinals.add(1);
            ordinals.add(2);
            ordinals.add(3);
            enable.invoke(handler, ordinals, true, true);
            staffModsEnabled = true;
            log.info("larp: staff mods (xray, bhop, nametags) enabled locally");
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static void requestRefresh() {
        if (refreshPending) {
            return;
        }
        refreshPending = true;
        Replies.reply(ignored -> {
            try {
                refresh();
            } catch (Throwable t) {
                log.warn("larp: refresh failed: %s", t.toString());
            } finally {
                refreshPending = false;
            }
        }, null);
    }

    private static void refresh() {
        if (!capesSettled) {
            installCapes();
        }
    }

    private static void installCapes() {
        Object manager = LunarCosmetics.liveManager();
        if (manager == null && !LunarCosmetics.tryAutoAttach()) {
            return;
        }
        manager = LunarCosmetics.liveManager();
        if (manager == null) {
            return;
        }
        Path assets = lunarAssetsDir();
        if (assets == null) {
            log.warn("larp: Lunar's asset folder was not found, MineCon capes skipped");
            return;
        }
        writeCapeTextures(assets);
        reinject(manager);
    }

    private static void reinject(Object manager) {
        if (manager == null) {
            return;
        }
        try {
            reinjectCapes(manager);
        } catch (Throwable t) {
            log.warn("larp: reinject failed: %s", t.toString());
        }
    }

    private static void reinjectCapes(Object manager) {
        Field storeField = findStoreField(manager);
        if (storeField == null) {
            log.warn("larp: cosmetics store map not found, MineCon capes skipped");
            return;
        }
        Class<?> entryClass = storeEntryClass(storeField);
        if (entryClass == null) {
            log.warn("larp: cosmetics store entry type not found, MineCon capes skipped");
            return;
        }
        Map<Integer, Object> store;
        try {
            storeField.setAccessible(true);
            store = ensureProtectedStore(manager, storeField);
            if (store == null) {
                return;
            }
        } catch (Throwable t) {
            log.warn("larp: could not read the cosmetics store: %s", t.toString());
            return;
        }

        Constructor<?> entryCtor = findStoreEntryConstructor(entryClass);
        if (entryCtor == null) {
            log.warn("larp: cosmetics store entry constructor not found, MineCon capes skipped");
            return;
        }
        entryCtor.setAccessible(true);
        unlockStaffCloaks(store, entryClass);
        boolean added = false;
        List<Integer> ids = new ArrayList<>();
        for (int i = 0; i < CAPE_YEARS.length; i++) {
            ids.add(CAPE_ID_BASE + i);
            added |= addCape(store, entryCtor, CAPE_ID_BASE + i, "MineCon " + CAPE_YEARS[i],
                    "lunar:" + CAPE_DIR + CAPE_FILE_PREFIX + CAPE_YEARS[i] + ".png");
        }
        for (int i = 0; i < MOJANG_KEYS.length; i++) {
            ids.add(MOJANG_ID_BASE + i);
            added |= addCape(store, entryCtor, MOJANG_ID_BASE + i, MOJANG_NAMES[i],
                    "lunar:" + CAPE_DIR + "larp_mojang_" + MOJANG_KEYS[i] + ".png");
        }

        Method build = findSingleIntMethod(manager);
        if (build == null) {
            log.warn("larp: cosmetics catalog builder not found, MineCon capes skipped");
            return;
        }
        Class<?> cosmeticClass = build.getReturnType();
        Method visibleSet = findStableSet(manager, cosmeticClass);
        Method catalogMap = findCatalogMap(manager, cosmeticClass);
        if (catalogMap == null) {
            log.warn("larp: cloaks tab catalog not found, MineCon capes skipped");
            return;
        }
        try {
            catalogMap.setAccessible(true);
            if (visibleSet != null) {
                visibleSet.setAccessible(true);
            }
            Object catalog = catalogMap.invoke(manager);
            Object visible = visibleSet == null ? null : visibleSet.invoke(manager);
            for (int id : ids) {
                Object cosmetic = build.invoke(manager, id);
                if (cosmetic == null) {
                    continue;
                }
                if (visible != null) {
                    ((Set<Object>) visible).add(cosmetic);
                }
                ((Map<Long, Object>) catalog).put((long) id, cosmetic);
            }
        } catch (Throwable t) {
            log.warn("larp: could not list the MineCon capes: %s", t.toString());
            return;
        }
        capesSettled = true;
        if (added) {
            log.info("larp: %d cape(s) added to Lunar's cloaks tab", ids.size());
        }
    }

    private static boolean addCape(Map<Integer, Object> store, Constructor<?> entryCtor, int id, String name,
            String resource) {
        if (store.containsKey(id)) {
            return false;
        }
        try {
            store.put(id, entryCtor.newInstance(id, name, resource,
                    CAPE_CATEGORY, "", "", null,
                    false, false, false, null, false,
                    Collections.<String>emptyList(),
                    Collections.<String>emptyList(),
                    Collections.<String>singletonList(CAPE_CATEGORY),
                    false));
            return true;
        } catch (Throwable t) {
            log.warn("larp: could not build the %s store entry: %s", name, t.toString());
            return false;
        }
    }

    /**
     * Clears the {@code special} flag on the Lunar staff cloaks that ship in the local catalog, so the cloaks tab
     * offers them like any other cloak. The flag has no stable name, so it is located by probing: the boolean field
     * whose temporary clear makes {@code isSpecial()} report false is the one.
     */
    private static void unlockStaffCloaks(Map<Integer, Object> store, Class<?> entryClass) {
        if (store.isEmpty()) {
            return;
        }
        try {
            Method isSpecial = entryClass.getMethod("isSpecial");
            Field field = null;
            Object sample = store.values().iterator().next();
            for (Field f : entryClass.getDeclaredFields()) {
                if (f.getType() != boolean.class) {
                    continue;
                }
                f.setAccessible(true);
                boolean old = f.getBoolean(sample);
                f.setBoolean(sample, false);
                boolean still = (Boolean) isSpecial.invoke(sample);
                f.setBoolean(sample, old);
                if (!still) {
                    field = f;
                    break;
                }
            }
            if (field == null) {
                log.warn("larp: could not locate the special flag on the store entry");
                return;
            }
            field.setAccessible(true);
            int flipped = 0;
            for (int id : STAFF_CAPE_IDS) {
                Object entry = store.get(id);
                if (entry != null && (Boolean) isSpecial.invoke(entry)) {
                    field.setBoolean(entry, false);
                    flipped++;
                }
            }
            if (flipped > 0) {
                log.info("larp: %d Lunar staff cloak(s) unlocked", flipped);
            }
        } catch (Throwable t) {
            log.warn("larp: staff cloak unlock failed: %s", t.toString());
        }
    }

    private static void writeCapeTextures(Path assets) {
        Path dir = assets.resolve("dev_cosmetics").resolve("cloaks");
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            log.warn("larp: could not create %s: %s", dir, e.toString());
            return;
        }
        for (String year : CAPE_YEARS) {
            writeTexture(dir, CAPE_FILE_PREFIX + year + ".png",
                    "/gg/larp/minecraft/lunar/assets/minecon/" + CAPE_RESOURCE_PREFIX + year + ".png");
        }
        for (String key : MOJANG_KEYS) {
            writeTexture(dir, "larp_mojang_" + key + ".png",
                    "/gg/larp/minecraft/lunar/assets/mojang/" + key + ".png");
        }
    }

    private static void writeTexture(Path dir, String fileName, String resource) {
        Path target = dir.resolve(fileName);
        try (InputStream in = LarpRuntime.class.getResourceAsStream(resource)) {
            if (in == null) {
                log.warn("larp: texture %s is missing from the jar", fileName);
                return;
            }
            byte[] bytes = readAll(in);
            if (Files.exists(target) && java.util.Arrays.equals(Files.readAllBytes(target), bytes)) {
                return;
            }
            AtomicFiles.write(target, bytes);
            log.info("larp: wrote texture %s", target);
        } catch (IOException e) {
            log.warn("larp: could not write %s: %s", target, e.toString());
        }
    }

    private static Path lunarAssetsDir() {
        List<Path> bases = new ArrayList<>();
        String dataDir = System.getProperty("lunar.dataDir");
        if (dataDir != null && !dataDir.trim().isEmpty()) {
            bases.add(Paths.get(dataDir.trim()));
        }
        bases.add(Paths.get(System.getProperty("user.home", "."), ".lunarclient"));
        for (Path base : bases) {
            Path dir = base.resolve("textures").resolve("assets").resolve("lunar");
            if (Files.isDirectory(dir)) {
                return dir;
            }
        }
        return null;
    }

    private static Field findStoreField(Object manager) {
        for (Class<?> c = manager.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) || !Map.class.isAssignableFrom(f.getType())) {
                    continue;
                }
                Type generic = f.getGenericType();
                if (!(generic instanceof ParameterizedType)) {
                    continue;
                }
                Type[] args = ((ParameterizedType) generic).getActualTypeArguments();
                if (args.length != 2 || args[0] != Integer.class) {
                    continue;
                }
                if (args[1] instanceof Class<?> && args[1] != Integer.class) {
                    return f;
                }
            }
        }
        return null;
    }

    private static Class<?> storeEntryClass(Field storeField) {
        Type generic = storeField.getGenericType();
        if (!(generic instanceof ParameterizedType)) {
            return null;
        }
        Type[] args = ((ParameterizedType) generic).getActualTypeArguments();
        return args.length == 2 && args[1] instanceof Class<?> ? (Class<?>) args[1] : null;
    }

    private static Method findSingleIntMethod(Object manager) {
        for (Method m : manager.getClass().getMethods()) {
            if (Modifier.isStatic(m.getModifiers())) {
                continue;
            }
            if (m.getParameterCount() == 1 && m.getParameterTypes()[0] == int.class
                    && m.getReturnType() != void.class) {
                return m;
            }
        }
        return null;
    }

    private static Method findStableSet(Object manager, Class<?> cosmeticClass) {
        Method candidate = null;
        for (Method m : manager.getClass().getMethods()) {
            if (Modifier.isStatic(m.getModifiers()) || m.getParameterCount() != 0
                    || !Set.class.isAssignableFrom(m.getReturnType())) {
                continue;
            }
            if (!genericArgIs(m.getGenericReturnType(), 1, cosmeticClass)) {
                continue;
            }
            try {
                m.setAccessible(true);
                Object first = m.invoke(manager);
                Object second = m.invoke(manager);
                if (first == second && first != null) {
                    return m;
                }
                if (candidate == null) {
                    candidate = m;
                }
            } catch (Throwable ignored) {
            }
        }
        return candidate;
    }

    private static Method findCatalogMap(Object manager, Class<?> cosmeticClass) {
        for (Method m : manager.getClass().getMethods()) {
            if (Modifier.isStatic(m.getModifiers()) || m.getParameterCount() != 0
                    || !Map.class.isAssignableFrom(m.getReturnType())) {
                continue;
            }
            Type generic = m.getGenericReturnType();
            if (!(generic instanceof ParameterizedType)) {
                continue;
            }
            Type[] args = ((ParameterizedType) generic).getActualTypeArguments();
            if (args.length != 2 || args[0] != Long.class) {
                continue;
            }
            if (cosmeticClass == null || (args[1] instanceof Class<?> && args[1] == cosmeticClass)) {
                return m;
            }
        }
        return null;
    }

    private static boolean genericArgIs(Type generic, int index, Class<?> expected) {
        if (!(generic instanceof ParameterizedType)) {
            return false;
        }
        Type[] args = ((ParameterizedType) generic).getActualTypeArguments();
        return args.length > index && args[index] == expected;
    }

    private static Map<Integer, Object> ensureProtectedStore(Object manager, Field field) throws IllegalAccessException {
        Object current = field.get(manager);
        if (!(current instanceof Map)) {
            log.warn("larp: cosmetics store is not a map, MineCon capes skipped");
            return null;
        }
        if (current instanceof ProtectedStore) {
            return (ProtectedStore) current;
        }
        ProtectedStore wrapper = new ProtectedStore((Map<Integer, Object>) current);
        field.set(manager, wrapper);
        log.info("larp: cosmetics store map protected against catalog reloads");
        return wrapper;
    }

    private static final class ProtectedStore extends java.util.HashMap<Integer, Object> {
        ProtectedStore(Map<Integer, Object> initial) {
            super(initial);
        }

        private boolean pinned(Object key) {
            return key instanceof Integer
                    && ((Integer) key) >= CAPE_ID_BASE
                    && ((Integer) key) < CAPE_ID_BASE + 100;
        }

        @Override
        public void clear() {
            Map<Integer, Object> keep = new java.util.HashMap<>();
            for (Map.Entry<Integer, Object> e : entrySet()) {
                if (pinned(e.getKey())) {
                    keep.put(e.getKey(), e.getValue());
                }
            }
            super.clear();
            putAll(keep);
        }

        @Override
        public Object remove(Object key) {
            if (pinned(key)) {
                return null;
            }
            return super.remove(key);
        }

        @Override
        public boolean remove(Object key, Object value) {
            if (pinned(key)) {
                return false;
            }
            return super.remove(key, value);
        }


    }

    private static Constructor<?> findStoreEntryConstructor(Class<?> entryClass) {
        Constructor<?>[] ctors = entryClass.getConstructors();
        for (Constructor<?> c : ctors) {
            if (c.getParameterTypes().length == 16) {
                return c;
            }
        }
        return ctors.length > 0 ? ctors[0] : null;
    }

    private static byte[] readAll(InputStream is) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = is.read(buf)) != -1) {
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }
}

