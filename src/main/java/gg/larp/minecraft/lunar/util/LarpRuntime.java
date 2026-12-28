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
        boolean added = false;
        for (int i = 0; i < CAPE_YEARS.length; i++) {
            int id = CAPE_ID_BASE + i;
            if (store.containsKey(id)) {
                continue;
            }
            Object entry;
            try {
                entry = entryCtor.newInstance(id, "MineCon " + CAPE_YEARS[i],
                        "lunar:" + CAPE_DIR + CAPE_FILE_PREFIX + CAPE_YEARS[i] + ".png",
                        CAPE_CATEGORY, "", "", null,
                        false, false, false, null, false,
                        Collections.<String>emptyList(),
                        Collections.<String>emptyList(),
                        Collections.<String>singletonList(CAPE_CATEGORY),
                        false);
            } catch (Throwable t) {
                log.warn("larp: could not build the MineCon %s store entry: %s", CAPE_YEARS[i], t.toString());
                continue;
            }
            store.put(id, entry);
            added = true;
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
            for (int i = 0; i < CAPE_YEARS.length; i++) {
                int id = CAPE_ID_BASE + i;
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
            log.info("larp: %d MineCon cape(s) added to Lunar's cloaks tab", CAPE_YEARS.length);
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
            Path target = dir.resolve(CAPE_FILE_PREFIX + year + ".png");
            try (InputStream in = LarpRuntime.class.getResourceAsStream(
                    "/gg/larp/minecraft/lunar/assets/minecon/" + CAPE_RESOURCE_PREFIX + year + ".png")) {
                if (in == null) {
                    log.warn("larp: texture %s is missing from the jar", year);
                    continue;
                }
                byte[] bytes = readAll(in);
                if (Files.exists(target) && java.util.Arrays.equals(Files.readAllBytes(target), bytes)) {
                    continue;
                }
                AtomicFiles.write(target, bytes);
                log.info("larp: wrote texture %s", target);
            } catch (IOException e) {
                log.warn("larp: could not write %s: %s", target, e.toString());
            }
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
                    && ((Integer) key) < CAPE_ID_BASE + CAPE_YEARS.length;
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

