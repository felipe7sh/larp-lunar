package gg.larp.minecraft.lunar.util;

import com.lunarclient.websocket.cosmetic.v2.CosmeticService;
import gg.larp.minecraft.log.Log;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.net.JarURLConnection;
import java.net.URL;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

public class StaffMods {
    private static final Log log = Log.get("larp", "staff-mods");

    private static final int MAX_CLASS_SIZE = 4096;
    private static final byte[][] SHAPE = {
            "Xray".getBytes(StandardCharsets.UTF_8),
            "(Ljava/lang/String;I)V".getBytes(StandardCharsets.UTF_8),
            "(Z)V".getBytes(StandardCharsets.UTF_8)
    };

    private static final String OWN = "com/moonsworth/lunar/";
    private static final String LIBRARIES = OWN + "libs/";
    private static final String MOD = "fabric.mod.json";
    private static final byte[] MIXIN = "Lorg/spongepowered/asm/mixin/Mixin;".getBytes(StandardCharsets.UTF_8);

    private static boolean started;

    private StaffMods() {
    }

    public static synchronized void unlock() {
        if (started) {
            return;
        }
        started = true;
        ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "larp-staff-mods");
            thread.setDaemon(true);
            return thread;
        });
        executor.execute(() -> {
            List<StaffMod> staffMods = find();
            if (staffMods.isEmpty()) {
                log.warn("staff mods: none found among Lunar's classes, they stay locked");
                executor.shutdown();
                return;
            }
            log.info("staff mods: unlocked %d, re-applying every second", staffMods.size());
            executor.scheduleWithFixedDelay(() -> {
                for (StaffMod staffMod : staffMods) {
                    staffMod.makeAvailable();
                }
            }, 0, 1, TimeUnit.SECONDS);
        });
    }

    private static List<StaffMod> find() {
        List<StaffMod> staffMods = new ArrayList<>();
        try {
            for (Class<?> candidate : findCandidateClasses()) {
                try {
                    staffMods.addAll(fromClass(candidate));
                } catch (LinkageError ignored) {
                }
            }
        } catch (Throwable e) {
            log.warn("staff mods: search failed, most likely because Lunar changed: %s", e.toString());
        }
        return staffMods;
    }

    private static List<Class<?>> findCandidateClasses() throws IOException {
        List<Class<?>> found = new ArrayList<>();
        ClassLoader classLoader = CosmeticService.class.getClassLoader();
        URL services = classLoader.getResource(CosmeticService.class.getName().replace('.', '/') + ".class");
        if (services == null) {
            throw new IOException("Could not locate Lunar's classes.");
        }
        search(services, classLoader, found);
        String searched = jarOf(services);
        for (URL mod : Collections.list(classLoader.getResources(MOD))) {
            if ("jar".equals(mod.getProtocol()) && !jarOf(mod).equals(searched)) {
                search(mod, classLoader, found);
            }
        }
        return found;
    }

    private static void search(URL resource, ClassLoader classLoader, List<Class<?>> found) throws IOException {
        try (JarFile jar = openJar(resource)) {
            Enumeration<JarEntry> entries = jar.entries();
            while (entries.hasMoreElements()) {
                JarEntry entry = entries.nextElement();
                String name = entry.getName();
                if (!name.startsWith(OWN) || name.startsWith(LIBRARIES) || !name.endsWith(".class")) {
                    continue;
                }
                if (entry.getSize() > MAX_CLASS_SIZE) {
                    continue;
                }
                byte[] bytes = read(jar, entry);
                if (!containsAll(bytes, SHAPE) || contains(bytes, MIXIN)) {
                    continue;
                }
                String className = name.substring(0, name.length() - ".class".length()).replace('/', '.');
                try {
                    found.add(Class.forName(className, false, classLoader));
                } catch (ClassNotFoundException | LinkageError | RuntimeException ignored) {
                }
            }
        }
    }

    private static JarFile openJar(URL resource) throws IOException {
        URLConnection connection = resource.openConnection();
        if (!(connection instanceof JarURLConnection)) {
            throw new IOException("Lunar's classes are not in a jar: " + resource);
        }
        connection.setUseCaches(false);
        return ((JarURLConnection) connection).getJarFile();
    }

    private static byte[] read(JarFile jar, JarEntry entry) throws IOException {
        try (InputStream is = jar.getInputStream(entry)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = is.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        }
    }

    private static String jarOf(URL resource) {
        return resource.getPath().substring(0, resource.getPath().lastIndexOf("!/"));
    }

    private static boolean containsAll(byte[] bytes, byte[][] needles) {
        for (byte[] needle : needles) {
            if (!contains(bytes, needle)) {
                return false;
            }
        }
        return true;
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

    private static List<StaffMod> fromClass(Class<?> clazz) throws ReflectiveOperationException {
        List<StaffMod> staffMods = new ArrayList<>();
        int names = 0;
        int ordinals = 0;
        Method getter = null;
        Method setter = null;
        for (Method method : clazz.getDeclaredMethods()) {
            if (Modifier.isStatic(method.getModifiers())) {
                continue;
            }
            Class<?> type = method.getReturnType();
            Class<?>[] parameters = method.getParameterTypes();
            if (parameters.length == 0 && type == String.class) {
                names++;
            } else if (parameters.length == 0 && type == int.class) {
                ordinals++;
            } else if (parameters.length == 0 && type == boolean.class) {
                if (getter != null) {
                    return staffMods;
                }
                getter = method;
            } else if (type == void.class && parameters.length == 1 && parameters[0] == boolean.class) {
                if (setter != null) {
                    return staffMods;
                }
                setter = method;
            }
        }
        if (names != 1 || ordinals != 1 || getter == null || setter == null) {
            return staffMods;
        }
        getter.setAccessible(true);
        setter.setAccessible(true);
        for (Field field : clazz.getDeclaredFields()) {
            int modifiers = field.getModifiers();
            if (field.getType() == clazz && Modifier.isStatic(modifiers) && Modifier.isFinal(modifiers)) {
                field.setAccessible(true);
                staffMods.add(new StaffMod(field.get(null), getter, setter));
            }
        }
        return staffMods;
    }

    private static final class StaffMod {
        private final Object instance;
        private final Method getter;
        private final Method setter;
        private boolean failed;

        StaffMod(Object instance, Method getter, Method setter) {
            this.instance = instance;
            this.getter = getter;
            this.setter = setter;
        }

        void makeAvailable() {
            if (failed) {
                return;
            }
            try {
                if (!(boolean) getter.invoke(instance)) {
                    setter.invoke(instance, true);
                }
            } catch (Throwable e) {
                failed = true;
                log.warn("staff mods: could not keep one unlocked, most likely because Lunar changed: %s",
                        e.toString());
            }
        }
    }
}