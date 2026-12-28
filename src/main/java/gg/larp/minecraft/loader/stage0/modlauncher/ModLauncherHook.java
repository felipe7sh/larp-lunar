package gg.larp.minecraft.loader.stage0.modlauncher;

import cpw.mods.modlauncher.api.IEnvironment;
import cpw.mods.modlauncher.api.IModuleLayerManager;
import cpw.mods.modlauncher.api.ITransformationService;
import cpw.mods.modlauncher.api.ITransformer;
import gg.larp.minecraft.loader.stage0.Loader;
import gg.larp.minecraft.loader.stage0.Stage0;
import gg.larp.minecraft.loader.stage0.Stage0Log;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

public class ModLauncherHook implements ITransformationService {

    static boolean layered = hasClass("cpw.mods.modlauncher.api.IModuleLayerManager");

    private final List<Path> jars = new ArrayList<>();
    private final List<String> mixinConfigs = new ArrayList<>();
    private boolean active;

    @Override
    public @NotNull String name() {
        return "larp";
    }

    @Override
    public void initialize(IEnvironment environment) {
        if (!jars.isEmpty() && !layered) {
            try {
                MixinBootstrap.init();
                MixinEnvironment.getDefaultEnvironment();
            } catch (Throwable ignored) {

            }
            addMixinConfigs();
        }
    }

    @Override
    public void onLoad(IEnvironment environment, Set<String> otherServices) {
        Stage0.run(Loader.MODLAUNCHER, Paths.get("").toAbsolutePath(), jars::add, mixinConfigs::add);
        active = true;
    }

    static void addConfiguration(Class<?> mixins, String config) throws Throwable {
        Method register = mixins.getMethod("addConfiguration", String.class);
        Object[] args = {config};
        for (Method method : mixins.getMethods()) {
            Class<?>[] types = method.getParameterTypes();
            if (method.getName().equals("addConfiguration") && types.length == 2 && types[0] == String.class
                    && types[1].getName().endsWith(".IMixinConfigSource")) {
                register = method;
                args = new Object[]{config, null};
            }
        }
        try {
            register.invoke(null, args);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    private void addMixinConfigs() {
        List<URL> urls = new ArrayList<>();
        for (Path jar : jars) {
            try {
                urls.add(jar.toUri().toURL());
            } catch (java.net.MalformedURLException ignored) {
            }
        }
        ClassLoader backup = Thread.currentThread().getContextClassLoader();
        Thread.currentThread().setContextClassLoader(new URLClassLoader(urls.toArray(new URL[0]), backup));
        try {
            for (String config : mixinConfigs) {
                try {
                    addConfiguration(Mixins.class, config);
                } catch (Throwable t) {
                    Stage0Log.error("mixin config " + config + ": could not register", t);
                }
            }
        } finally {
            Thread.currentThread().setContextClassLoader(backup);
        }
    }

    @Override
    public List<ITransformationService.Resource> beginScanning(IEnvironment environment) {
        return Collections.emptyList();
    }

    @Override
    public List<ITransformationService.Resource> completeScan(IModuleLayerManager layerManager) {
        if (!active) return Collections.emptyList();

        addMixinConfigs();
        return ModernResources.of(jars);
    }

    @SuppressWarnings("rawtypes")
    @Override
    public @NotNull List<ITransformer> transformers() {
        return Collections.emptyList();
    }

    static boolean hasClass(String name) {
        try {
            Class.forName(name, false, ModLauncherHook.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }
}

