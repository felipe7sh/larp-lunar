package gg.larp.minecraft.lunar.util;

import com.lunarclient.websocket.cosmetic.v2.CosmeticService;
import gg.larp.minecraft.log.Log;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.net.JarURLConnection;
import java.net.URL;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.util.Enumeration;
import java.util.Optional;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

public final class LunarCosmetics {
    private static final Log log = Log.get("lunar", "cosmetics-manager");

    private static final byte[] IS_LOADED = "isLoaded".getBytes(StandardCharsets.UTF_8);
    private static final byte[] FOR_EACH = "forEach".getBytes(StandardCharsets.UTF_8);
    private static final byte[] MAP_DESC = "Ljava/util/Map;".getBytes(StandardCharsets.UTF_8);
    private static final byte[] OPT_CLASS_SIG = "(Ljava/lang/Class;)Ljava/util/Optional;".getBytes(StandardCharsets.UTF_8);

    private static final byte[] REMOVE_PLAYER = "removePlayer".getBytes(StandardCharsets.UTF_8);
    private static final byte[] SIG_UUID_LIST = "(Ljava/util/UUID;Ljava/util/List;)V".getBytes(StandardCharsets.UTF_8);
    private static final byte[] SIG_UUID_LIST_MAP = "(Ljava/util/UUID;Ljava/util/List;Ljava/util/Map;)V".getBytes(StandardCharsets.UTF_8);

    private static volatile boolean classesScanned;
    private static volatile Class<?> managerClass;
    private static volatile Object managerInstance;

    private LunarCosmetics() {
    }

    public static synchronized boolean tryAutoAttach() {
        if (isAttached()) {
            return true;
        }
        try {
            ClassLoader cl = CosmeticService.class.getClassLoader();
            if (!classesScanned) {
                classesScanned = true;
                scanClasses(cl);
            }
            if (managerClass == null) {
                return false;
            }
            for (Method m : locatorGetters()) {
                Optional<?> optional = (Optional<?>) m.invoke(null, managerClass);
                if (optional != null && optional.isPresent() && managerClass.isInstance(optional.get())) {
                    managerInstance = optional.get();
                    log.info("cosmetics-manager: attached live instance %s", managerClass.getName());
                    return true;
                }
            }
        } catch (Throwable t) {
            log.warn("cosmetics-manager: auto-attach failed: %s", t.toString());
        }
        return false;
    }

    private static Method[] locatorGetters() throws ClassNotFoundException {
        Class<?> locator = findLocator();
        if (locator == null) {
            return new Method[0];
        }
        java.util.List<Method> getters = new java.util.ArrayList<>();
        for (Method m : locator.getDeclaredMethods()) {
            if (Modifier.isPublic(m.getModifiers()) && Modifier.isStatic(m.getModifiers())
                    && m.getReturnType() == Optional.class
                    && m.getParameterCount() == 1 && m.getParameterTypes()[0] == Class.class) {
                getters.add(m);
            }
        }
        return getters.toArray(new Method[0]);
    }

    private static volatile Class<?> locatorClass;

    private static Class<?> findLocator() throws ClassNotFoundException {
        if (locatorClass != null) {
            return locatorClass;
        }
        ClassLoader cl = CosmeticService.class.getClassLoader();
        try (JarFile jar = openLunarJar(cl)) {
            if (jar == null) {
                return null;
            }
            Enumeration<JarEntry> entries = jar.entries();
            while (entries.hasMoreElements()) {
                JarEntry entry = entries.nextElement();
                String name = entry.getName();
                if (!name.startsWith("com/moonsworth/lunar/") || !name.endsWith(".class") || name.contains("$")) {
                    continue;
                }
                byte[] bytes = readEntry(jar, entry);
                if (!contains(bytes, IS_LOADED) || !contains(bytes, FOR_EACH)
                        || !contains(bytes, OPT_CLASS_SIG) || !contains(bytes, MAP_DESC)) {
                    continue;
                }
                String cn = name.substring(0, name.length() - ".class".length()).replace('/', '.');
                Class<?> candidate = Class.forName(cn, false, cl);
                for (Method m : candidate.getDeclaredMethods()) {
                    if (Modifier.isPublic(m.getModifiers()) && Modifier.isStatic(m.getModifiers())
                            && m.getReturnType() == Optional.class
                            && m.getParameterCount() == 1 && m.getParameterTypes()[0] == Class.class) {
                        locatorClass = candidate;
                        return candidate;
                    }
                }
            }
        } catch (Throwable t) {
            log.warn("cosmetics-manager: locator search failed: %s", t.toString());
        }
        return null;
    }

    private static void scanClasses(ClassLoader cl) {
        try (JarFile jar = openLunarJar(cl)) {
            if (jar == null) {
                log.warn("cosmetics-manager: could not open Lunar jar for structural scan");
                return;
            }
            Enumeration<JarEntry> entries = jar.entries();
            while (entries.hasMoreElements()) {
                JarEntry entry = entries.nextElement();
                String name = entry.getName();
                if (!name.startsWith("com/moonsworth/lunar/") || !name.endsWith(".class") || name.contains("$")) {
                    continue;
                }
                byte[] bytes = readEntry(jar, entry);
                if (!contains(bytes, REMOVE_PLAYER) || !contains(bytes, SIG_UUID_LIST)
                        || !contains(bytes, SIG_UUID_LIST_MAP)) {
                    continue;
                }
                String cn = name.substring(0, name.length() - ".class".length()).replace('/', '.');
                Class<?> candidate;
                try {
                    candidate = Class.forName(cn, false, cl);
                } catch (Throwable ignored) {
                    continue;
                }
                if (hasEquipMethod(candidate)) {
                    managerClass = candidate;
                    return;
                }
            }
        } catch (Throwable t) {
            log.warn("cosmetics-manager: jar scan failed: %s", t.toString());
        }
    }

    private static boolean hasEquipMethod(Class<?> type) {
        boolean hasRemove = false;
        for (Method m : type.getDeclaredMethods()) {
            if (!Modifier.isPublic(m.getModifiers()) || Modifier.isStatic(m.getModifiers())
                    || m.getReturnType() != Void.TYPE) {
                continue;
            }
            Class<?>[] params = m.getParameterTypes();
            if (params.length == 3 && params[0] == java.util.UUID.class
                    && params[1] == java.util.List.class && params[2] == java.util.Map.class) {
                hasRemove = true;
            } else if (params.length == 1 && params[0] == java.util.UUID.class
                    && "removePlayer".equals(m.getName())) {
                hasRemove = true;
            }
        }
        return hasRemove;
    }

    public static boolean isAttached() {
        return managerInstance != null;
    }

    public static Object liveManager() {
        return managerInstance;
    }



    private static JarFile openLunarJar(ClassLoader cl) {
        try {
            URL url = cl.getResource(CosmeticService.class.getName().replace('.', '/') + ".class");
            if (url == null) return null;
            URLConnection conn = url.openConnection();
            if (conn instanceof JarURLConnection) {
                conn.setUseCaches(false);
                return ((JarURLConnection) conn).getJarFile();
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static byte[] readEntry(JarFile jar, JarEntry entry) throws IOException {
        try (InputStream is = jar.getInputStream(entry)) {
            return readAll(is);
        }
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

    private static boolean contains(byte[] haystack, byte[] needle) {
        outer:
        for (int i = 0; i <= haystack.length - needle.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (haystack[i + j] != needle[j]) {
                    continue outer;
                }
            }
            return true;
        }
        return false;
    }
}

