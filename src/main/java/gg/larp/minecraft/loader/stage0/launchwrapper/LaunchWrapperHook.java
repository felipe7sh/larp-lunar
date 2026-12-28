package gg.larp.minecraft.loader.stage0.launchwrapper;

import gg.larp.minecraft.loader.stage0.Loader;
import gg.larp.minecraft.loader.stage0.Stage0;
import net.minecraft.launchwrapper.ITweaker;
import net.minecraft.launchwrapper.LaunchClassLoader;
import org.spongepowered.asm.mixin.Mixins;

import java.io.File;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URL;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

public class LaunchWrapperHook implements ITweaker {
    private Path gameDir;

    @Override
    public void acceptOptions(List<String> args, File gameDir, File assetsDir, String profile) {
        this.gameDir = gameDir != null ? gameDir.toPath().toAbsolutePath() : Paths.get("").toAbsolutePath();
    }

    @SuppressWarnings("Convert2MethodRef")
    @Override
    public void injectIntoClassLoader(LaunchClassLoader launchClassLoader) {
        Path dir = gameDir != null ? gameDir : Paths.get("").toAbsolutePath();
        Stage0.run(Loader.LAUNCHWRAPPER, dir,
                jar -> launchClassLoader.addURL(url(jar.toUri())),

                config -> Mixins.addConfiguration(config),
                () -> launchClassLoader);
    }

    static URL url(URI uri) {
        try {
            return uri.toURL();
        } catch (MalformedURLException e) {
            throw new IllegalArgumentException("not a valid jar path: " + uri, e);
        }
    }

    @Override
    public String getLaunchTarget() {
        return null;
    }

    @Override
    public String[] getLaunchArguments() {
        return new String[0];
    }
}

