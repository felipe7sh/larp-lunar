package gg.larp.minecraft.loader.stage0.modlauncher;

import cpw.mods.jarhandling.SecureJar;
import cpw.mods.modlauncher.api.IModuleLayerManager;
import cpw.mods.modlauncher.api.ITransformationService;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class ModernResources {
    private ModernResources() {}

    static List<ITransformationService.Resource> of(List<Path> jars) {
        List<ITransformationService.Resource> resources = new ArrayList<>();
        for (Path jar : jars) {
            resources.add(new ITransformationService.Resource(IModuleLayerManager.Layer.GAME, Collections.singletonList(SecureJar.from(jar))));
        }
        return resources;
    }
}

