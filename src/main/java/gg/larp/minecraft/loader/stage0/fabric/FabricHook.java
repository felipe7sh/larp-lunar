package gg.larp.minecraft.loader.stage0.fabric;

import gg.larp.minecraft.loader.stage0.Loader;
import gg.larp.minecraft.loader.stage0.Stage0;
import gg.larp.minecraft.loader.stage0.Stage0Log;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.LanguageAdapter;
import net.fabricmc.loader.api.LanguageAdapterException;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import net.fabricmc.loader.impl.launch.FabricLauncherBase;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.ConcurrentModificationException;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

public class FabricHook implements LanguageAdapter, PreLaunchEntrypoint {
    private static final List<String> pendingMixinConfigs = new ArrayList<>();

    public static void onLanguageAdapterInit() {
        try {
            Stage0.run(Loader.FABRIC, FabricLoader.getInstance().getGameDir(),
                    jar -> FabricLauncherBase.getLauncher().addToClassPath(jar),
                    pendingMixinConfigs::add,
                    () -> FabricLauncherBase.getLauncher().getTargetClassLoader());
        } catch (Throwable t) {
            Stage0Log.error("fabric hook: could not start", t);
        }
    }

    @Override
    public void onPreLaunch() {
        for (String config : pendingMixinConfigs) {
            try {
                Mixins.addConfiguration(config);
            } catch (Throwable t) {
                Stage0Log.error("mixin config " + config + ": could not register", t);
            }
        }
        pendingMixinConfigs.clear();
        selectNewConfigs();
    }

    static void selectNewConfigs() {
        selectNewConfigs(Mixins::getUnvisitedCount, MixinEnvironment::getDefaultEnvironment);
    }

    static void selectNewConfigs(IntSupplier unvisited, Supplier<Object> defaultEnvironment) {
        try {
            if (unvisited.getAsInt() == 0) return;
            Object environment = defaultEnvironment.get();
            Object processor = processor(environment.getClass().getMethod("getActiveTransformer").invoke(environment));
            Method select = processor.getClass().getDeclaredMethod("select", environment.getClass());
            select.setAccessible(true);
            for (int pass = 1; ; pass++) {
                try {
                    select.invoke(processor, environment);
                    return;
                } catch (InvocationTargetException e) {
                    if (!(e.getCause() instanceof ConcurrentModificationException) || pass == SELECT_PASSES) throw e;
                }
            }
        } catch (Throwable t) {
            Stage0Log.error("mixin configs: could not select the patches' ones", t);
        }
    }

    private static final int SELECT_PASSES = 5;

    private static Object processor(Object active) throws ReflectiveOperationException {
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        Deque<Object> transformers = new ArrayDeque<>();
        transformers.add(active);
        while (!transformers.isEmpty()) {
            Object transformer = transformers.remove();
            if (!seen.add(transformer)) continue;
            for (Field field : transformer.getClass().getDeclaredFields()) {
                boolean processor = field.getName().equals("processor");
                if (!processor && !IMixinTransformer.class.isAssignableFrom(field.getType())) continue;
                field.setAccessible(true);
                Object value = field.get(transformer);
                if (processor) return value;
                if (value != null) transformers.add(value);
            }
        }
        throw new NoSuchFieldException("processor, in " + active.getClass().getName() + " or a transformer it wraps");
    }

    @Override
    public <T> T create(ModContainer mod, String value, Class<T> type) throws LanguageAdapterException {
        throw new LanguageAdapterException("Larp called as a language adapter!");
    }

    static {
        onLanguageAdapterInit();
    }
}

