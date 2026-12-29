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
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

public final class LarpRuntime {
    private static final Log log = Log.get("lunar", "larp");

    private static final String[] CAPE_YEARS = {"2011", "2012", "2013", "2015", "2016"};
    private static final int CAPE_ID_BASE = 900001;
    // the Mojang staff capes, ids continue after the MineCon block
    private static final int MOJANG_ID_BASE = CAPE_ID_BASE + 10;
    private static final String[] MOJANG_KEYS = {"mojang", "mojang_classic", "mojang_studios", "mojang_office", "migrator", "vanilla", "minecon_2019", "anniversary_15", "cherry", "pan", "experience", "mcc_15", "twitch", "tiktok", "translator", "mojira", "mapmaker", "cobalt", "scrolls", "turtle", "prismarine", "millionth_customer", "bacon", "birthday", "valentine", "new_year_2011", "common", "menace", "aurora", "copper", "home", "builder", "yearn", "zombie_horse", "hero", "twisted", "moonlight_trail", "crafter", "translator_chinese", "test", "db", "oxeye", "snowman", "spade", "blueprint", "translator_japanese", "avalanche", "cold_shoulder", "winter_wings", "pounce", "snow_golem"};
    private static final String[] MOJANG_NAMES = {"Mojang Cape", "Mojang (Classic) Cape", "Mojang Studios Cape", "Mojang Office Cape", "Migrator Cape", "Vanilla Cape", "Founder's Cape", "15th Anniversary Cape", "Cherry Blossom Cape", "Pan Cape", "Minecraft Experience Cape", "MCC 15th Year Cape", "Purple Heart Cape", "Follower's Cape", "Translator Cape", "Mojira Moderator Cape", "Realms Mapmaker Cape", "Cobalt Cape", "Scrolls Cape", "Turtle Cape", "Prismarine Cape", "Millionth Customer Cape", "Bacon Cape", "Birthday Cape", "Valentine Cape", "New Year's 2011 Cape", "Common Cape", "Menace Cape", "Aurora Cape", "Copper Cape", "Home Cape", "Builder Cape", "Yearn Cape", "Zombie Horse Cape", "Hero Cape", "Twisted Cape", "Moonlight Trail Cape", "Crafter Cape", "Translator (Chinese) Cape", "Test Cape", "dB Cape", "Oxeye Cape", "Snowman Cape", "Spade Cape", "Blueprint Cape", "Translator (Japanese) Cape", "Avalanche Cape", "Cold Shoulder Cape", "Winter Wings Cape", "Pounce Cape", "Snow Golem Cape"};
    // Lunar staff cloaks in the local catalog, unlocked by clearing their "special" flag
    private static final int[] STAFF_CAPE_IDS = {9372, 9371, 9370, 8398, 5623, 5255, 5147, 3728, 1984, 1467, 1103};

    private static final String CAPE_FILE_PREFIX = "larp_minecon_";
    private static final String CAPE_RESOURCE_PREFIX = "minecon_";
    private static final String CAPE_DIR = "dev_cosmetics/cloaks/";
    private static final String CAPE_CATEGORY = "cloak";

    private static volatile boolean capesSettled;
    private static volatile boolean staffSettled;
    private static volatile boolean staffWaitLogged;
    private static volatile Field specialFlagField;
    private static volatile boolean refreshPending;

    private LarpRuntime() {
    }

    public static void bootstrap() {
        logDiagnostics();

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
                if (capesSettled && staffSettled) {
                    return;
                }
                try {
                    Thread.sleep(5000L);
                } catch (InterruptedException e) {
                    return;
                }
            }
            log.warn("larp: gave up waiting for Lunar after 10 minutes (capes settled: %s, staff cloaks settled: %s)",
                    capesSettled, staffSettled);
        }, "larp");
        t.setDaemon(true);
        t.start();
    }

    private static void logDiagnostics() {
        try {
            String version = "dev";
            try (InputStream in = LarpRuntime.class.getResourceAsStream(
                    "/gg/larp/minecraft/loader/core/core.properties")) {
                if (in != null) {
                    Properties props = new Properties();
                    props.load(in);
                    version = props.getProperty("version", version);
                }
            }
            log.info("larp: %s starting (platform %s, java %s, %s %s)", version,
                    System.getProperty("larp.loader.platform", "unknown"),
                    System.getProperty("java.version"),
                    System.getProperty("os.name"), System.getProperty("os.arch"));
            log.info("larp: lunar jar: %s", describeLunarJar());
        } catch (Throwable t) {
            log.warn("larp: diagnostics failed: %s", t.toString());
        }
    }

    private static String describeLunarJar() {
        try {
            URL url = CosmeticService.class.getProtectionDomain().getCodeSource().getLocation();
            if (url == null) {
                return "not found on the class path";
            }
            Path jar;
            try {
                jar = Paths.get(url.toURI());
            } catch (Exception e) {
                String path = java.net.URLDecoder.decode(url.getFile(), "UTF-8");
                if (path.length() > 2 && path.charAt(0) == '/' && path.charAt(2) == ':') {
                    path = path.substring(1);
                }
                jar = Paths.get(path);
            }
            if (!Files.isRegularFile(jar)) {
                return url.toString();
            }
            return String.format("%s (%d bytes, %s)", jar.getFileName(), Files.size(jar),
                    new SimpleDateFormat("yyyy-MM-dd HH:mm").format(new Date(Files.getLastModifiedTime(jar).toMillis())));
        } catch (Throwable t) {
            return "unknown (" + t + ")";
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
        if (!staffSettled) {
            retryStaffUnlock();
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
            log.warn("larp: Lunar's asset folder was not found, larp capes skipped");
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
            log.warn("larp: cosmetics store map not found, larp capes skipped");
            return;
        }
        Class<?> entryClass = storeEntryClass(storeField);
        if (entryClass == null) {
            log.warn("larp: cosmetics store entry type not found, larp capes skipped");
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
            log.warn("larp: cosmetics store entry constructor not found, larp capes skipped");
            return;
        }
        entryCtor.setAccessible(true);
        if (unlockStaffCloaks(store, entryClass)) {
            staffSettled = true;
        }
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
            log.warn("larp: cosmetics catalog builder not found, larp capes skipped");
            return;
        }
        Class<?> cosmeticClass = build.getReturnType();
        Method visibleSet = findStableSet(manager, cosmeticClass);
        Method catalogMap = findCatalogMap(manager, cosmeticClass);
        if (catalogMap == null) {
            log.warn("larp: cloaks tab catalog not found, larp capes skipped");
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
            log.warn("larp: could not list the larp capes: %s", t.toString());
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
     *
     * @return true when every staff cloak entry present in the store is unlocked (or the catalog holds none), so
     *         the caller can stop retrying; false when Lunar's catalog has not loaded the entries yet
     */
    private static boolean unlockStaffCloaks(Map<Integer, Object> store, Class<?> entryClass) {
        if (store.isEmpty()) {
            return false;
        }
        boolean catalogLoaded = false;
        for (Object key : store.keySet()) {
            if (!(key instanceof Integer) || ((Integer) key) < CAPE_ID_BASE) {
                catalogLoaded = true;
                break;
            }
        }
        if (!catalogLoaded) {
            return false;
        }
        try {
            Method isSpecial = entryClass.getMethod("isSpecial");
            List<Object> present = new ArrayList<>();
            for (int id : STAFF_CAPE_IDS) {
                Object entry = store.get(id);
                if (entry != null) {
                    present.add(entry);
                }
            }
            if (present.isEmpty()) {
                log.info("larp: Lunar's catalog holds no staff cloak entries, nothing to unlock");
                return true;
            }
            Field field = specialFlagField;
            if (field != null && field.getDeclaringClass() != entryClass) {
                field = null;
                specialFlagField = null;
            }
            if (field == null) {
                field = probeSpecialFlag(entryClass, store.values().iterator().next(), isSpecial);
                if (field == null) {
                    log.warn("larp: could not locate the special flag on the store entry, staff cloaks stay locked");
                    return true;
                }
                specialFlagField = field;
            }
            field.setAccessible(true);
            int flipped = 0;
            for (Object entry : present) {
                if ((Boolean) isSpecial.invoke(entry)) {
                    field.setBoolean(entry, false);
                    flipped++;
                }
            }
            if (flipped > 0) {
                log.info("larp: %d Lunar staff cloak(s) unlocked", flipped);
            }
            return true;
        } catch (Throwable t) {
            log.warn("larp: staff cloak unlock failed: %s", t.toString());
            return false;
        }
    }

    private static Field probeSpecialFlag(Class<?> entryClass, Object sample, Method isSpecial) throws Exception {
        for (Field f : entryClass.getDeclaredFields()) {
            if (f.getType() != boolean.class) {
                continue;
            }
            f.setAccessible(true);
            boolean old = f.getBoolean(sample);
            try {
                f.setBoolean(sample, false);
                if (!(Boolean) isSpecial.invoke(sample)) {
                    return f;
                }
            } finally {
                f.setBoolean(sample, old);
            }
        }
        return null;
    }

    private static void retryStaffUnlock() {
        try {
            Object manager = LunarCosmetics.liveManager();
            if (manager == null) {
                return;
            }
            Field storeField = findStoreField(manager);
            if (storeField == null) {
                return;
            }
            Class<?> entryClass = storeEntryClass(storeField);
            if (entryClass == null) {
                return;
            }
            storeField.setAccessible(true);
            Object current = storeField.get(manager);
            if (!(current instanceof Map)) {
                return;
            }
            if (unlockStaffCloaks(castStore(current), entryClass)) {
                staffSettled = true;
            } else if (!staffWaitLogged) {
                staffWaitLogged = true;
                log.warn("larp: Lunar's catalog has not loaded the staff cloaks yet, will keep retrying");
            }
        } catch (Throwable t) {
            log.warn("larp: staff cloak retry failed: %s", t.toString());
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<Integer, Object> castStore(Object store) {
        return (Map<Integer, Object>) store;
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
            log.warn("larp: cosmetics store is not a map, larp capes skipped");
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

