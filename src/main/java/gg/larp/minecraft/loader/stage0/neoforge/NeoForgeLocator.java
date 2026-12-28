package gg.larp.minecraft.loader.stage0.neoforge;

import gg.larp.minecraft.loader.stage0.Loader;
import gg.larp.minecraft.loader.stage0.Stage0;
import net.neoforged.neoforgespi.ILaunchContext;
import net.neoforged.neoforgespi.locating.IDiscoveryPipeline;
import net.neoforged.neoforgespi.locating.IModFileCandidateLocator;
import net.neoforged.neoforgespi.locating.IncompatibleFileReporting;
import net.neoforged.neoforgespi.locating.ModFileDiscoveryAttributes;

import java.nio.file.Paths;

public class NeoForgeLocator implements IModFileCandidateLocator {
    @Override
    public void findCandidates(ILaunchContext context, IDiscoveryPipeline pipeline) {
        Stage0.run(Loader.NEOFORGE, Paths.get("").toAbsolutePath(),
                jar -> pipeline.addPath(jar, ModFileDiscoveryAttributes.DEFAULT, IncompatibleFileReporting.WARN_ALWAYS),
                config -> {  });
    }

    @Override
    public String toString() {
        return "larp";
    }
}

