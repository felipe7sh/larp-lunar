package gg.larp.minecraft.loader.stage0;

import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class Stage0 {
    private Stage0() {}

    public static final int CONTRACT = 2;

    private static final String CLAIM = "larp.stage0.claimed";
    private static final String BOOTSTRAP = "gg.larp.minecraft.loader.core.Bootstrap";

    private static boolean claim(String hook) {
        Object first = System.getProperties().putIfAbsent(CLAIM, hook);
        if (first == null) return true;
        Stage0Log.info("%s hook: skipped, %s already started larp", hook, first);
        return false;
    }

    public static void run(Loader platform, Path gameDir, Consumer<Path> addToClasspath, Consumer<String> addMixinConfig) {
        run(platform, gameDir, addToClasspath, addMixinConfig, null);
    }

    public static void run(Loader platform, Path gameDir, Consumer<Path> addToClasspath, Consumer<String> addMixinConfig,
                           Supplier<ClassLoader> gameClassLoader) {
        if (!claim(platform.id)) return;
        try {
            Stage0Log.info("stage0: %s on %s, java %s", version(), platform.id, System.getProperty("java.version"));
            Path core = CoreResolver.resolve();
            if (core == null) {
                Stage0Log.warn("larp: off for this launch");
                return;
            }

            Map<String, Object> context = new HashMap<>();
            context.put("contract", CONTRACT);
            context.put("stage0Version", version());
            context.put("platform", platform.id);
            context.put("gameDir", gameDir);
            context.put("coreJar", core);
            context.put("addToClasspath", addToClasspath);
            context.put("addMixinConfig", addMixinConfig);
            if (gameClassLoader != null) context.put("gameClassLoader", gameClassLoader);

            ClassLoader loader = new ChildFirstClassLoader(core, Stage0.class.getClassLoader());
            Class.forName(BOOTSTRAP, true, loader).getMethod("run", Map.class).invoke(null, context);
        } catch (InvocationTargetException e) {
            Stage0Log.error("core: failed", e.getCause());
        } catch (Throwable t) {
            Stage0Log.error("core: could not start", t);
        }
    }

    static String version() {
        return version(Stage0.class.getResourceAsStream("stage0.properties"));
    }

    static String version(InputStream properties) {
        try (InputStream in = properties) {
            Properties read = new Properties();
            if (in != null) read.load(in);
            return read.getProperty("version", "unknown");
        } catch (Throwable t) {
            return "unknown";
        }
    }
}

