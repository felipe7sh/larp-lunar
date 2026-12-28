package gg.larp.minecraft.loader.core;

import gg.larp.minecraft.log.Log;
import gg.larp.minecraft.util.os.OS;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.jar.JarFile;

public final class Bootstrap {
    private static final Log log = Log.get("loader");
    private static final String MIXIN_CONFIG = "larp.mixins.json";
    private static final String LUNAR_MARKER_CLASS = "com.moonsworth.lunar.genesis.Genesis";
    private static final String SERVICES = "META-INF/services/gg.larp.minecraft.patch.LarpPatch";

    private final java.util.Map<String, Object> context;
    private final Consumer<Path> addToClasspath;
    private final Consumer<String> addMixinConfig;

    @SuppressWarnings("unchecked")
    private Bootstrap(java.util.Map<String, Object> context) {
        this.context = context;
        this.addToClasspath = (Consumer<Path>) context.get("addToClasspath");
        this.addMixinConfig = (Consumer<String>) context.get("addMixinConfig");
    }

    @SuppressWarnings("unused")
    public static void run(java.util.Map<String, Object> context) {
        Log.setOwner("loader");
        try {
            new Bootstrap(context).patch();
        } catch (Throwable t) {
            log.error("larp-core: failed, no patches this launch", t);
        }
    }

    private void patch() {
        String version = version();
        String platform = String.valueOf(context.get("platform"));
        log.info("larp-core: %s, stage0 %s (contract %s) on %s",
                version, context.get("stage0Version"), context.get("contract"), platform);

        Path jar = (Path) context.get("coreJar");
        addToClasspath.accept(jar);
        log.info("class path: added %s", jar.getFileName());

        if (!isLunarPresent()) {
            log.info("lunar: target class %s not detected on class path, skipping the lunar patch", LUNAR_MARKER_CLASS);
            return;
        }

        List<String[]> inits = new ArrayList<>();
        try {
            for (String entryPoint : services(jar)) {
                inits.add(new String[]{"lunar", entryPoint});
            }
            for (String config : mixinConfigs(jar)) {
                addMixinConfig.accept(config);
            }
            log.info("lunar: loaded %s", jar.getFileName());
        } catch (Throwable t) {
            log.error("lunar: failed to load patch", t);
        }

        if (!inits.isEmpty()) {
            System.setProperty(PatchInit.PENDING, PatchInit.encode(inits));
            System.setProperty(PatchInit.PLATFORM, platform);
            System.setProperty(PatchInit.CORE_VERSION, version);
            if (!runInGameClassLoader()) {
                addMixinConfig.accept(MIXIN_CONFIG);
            }
        }
    }

    private boolean isLunarPresent() {
        String resource = LUNAR_MARKER_CLASS.replace('.', '/') + ".class";
        if (ClassLoader.getSystemResource(resource) != null
                || Thread.currentThread().getContextClassLoader().getResource(resource) != null
                || Bootstrap.class.getClassLoader().getResource(resource) != null) {
            return true;
        }
        Object clSupplier = context.get("gameClassLoader");
        if (clSupplier instanceof Supplier<?>) {
            Object cl = ((Supplier<?>) clSupplier).get();
            if (cl instanceof ClassLoader && ((ClassLoader) cl).getResource(resource) != null) {
                return true;
            }
        }

        return true;
    }

    @SuppressWarnings("unchecked")
    private boolean runInGameClassLoader() {
        Object supplierObj = context.get("gameClassLoader");
        if (!(supplierObj instanceof Supplier<?>)) {
            return false;
        }
        try {
            ClassLoader gameCl = ((Supplier<ClassLoader>) supplierObj).get();
            if (gameCl == null) {
                return false;
            }
            Class<?> initClass = Class.forName(PatchInit.class.getName(), true, gameCl);
            initClass.getMethod("runPending").invoke(null);
            return true;
        } catch (Throwable t) {
            log.warn("larp-core: could not run PatchInit in game class loader, falling back to mixin plugin: %s", t.toString());
            return false;
        }
    }

    private static List<String> services(Path jarPath) throws IOException {
        List<String> result = new ArrayList<>();
        try (JarFile jar = new JarFile(jarPath.toFile())) {
            java.util.zip.ZipEntry entry = jar.getEntry(SERVICES);
            if (entry != null) {
                try (InputStream in = jar.getInputStream(entry)) {
                    String text = new String(readAll(in), java.nio.charset.StandardCharsets.UTF_8);
                    for (String line : text.split("\n")) {
                        String trimmed = line.trim();
                        if (!trimmed.isEmpty() && !trimmed.startsWith("#")) {
                            result.add(trimmed);
                        }
                    }
                }
            }
        }
        return result;
    }

    private static List<String> mixinConfigs(Path jarPath) throws IOException {
        List<String> result = new ArrayList<>();
        try (JarFile jar = new JarFile(jarPath.toFile())) {
            if (jar.getManifest() != null) {
                String attr = jar.getManifest().getMainAttributes().getValue("MixinConfigs");
                if (attr != null) {
                    for (String part : attr.split(",")) {
                        String trimmed = part.trim();
                        if (!trimmed.isEmpty()) {
                            result.add(trimmed);
                        }
                    }
                }
            }
        }
        if (result.isEmpty()) {
            result.add(MIXIN_CONFIG);
        }
        return result;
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



    private static String version() {
        try (InputStream in = Bootstrap.class.getResourceAsStream("core.properties")) {
            Properties props = new Properties();
            if (in != null) props.load(in);
            return props.getProperty("version", "0.1.0-SNAPSHOT");
        } catch (IOException e) {
            return "0.1.0-SNAPSHOT";
        }
    }
}

