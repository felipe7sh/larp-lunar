package gg.larp.minecraft.loader.stage0;

import java.net.URL;
import java.net.URLDecoder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

final class CoreResolver {
    private CoreResolver() {
    }

    static Path resolve() {
        try {
            URL url = CoreResolver.class.getProtectionDomain().getCodeSource().getLocation();
            if (url != null) {
                Path jar = fromUrl(url);
                if (Files.isRegularFile(jar)) {
                    Stage0Log.info("core: using %s", jar.getFileName());
                    return jar;
                }
            }
        } catch (Throwable t) {
            Stage0Log.error("core: could not resolve own jar", t);
            return null;
        }
        Stage0Log.warn("core: own jar not found on disk");
        return null;
    }

    private static Path fromUrl(URL url) throws Exception {
        try {
            return Paths.get(url.toURI()).toAbsolutePath();
        } catch (Exception e) {
            String path = URLDecoder.decode(url.getFile(), "UTF-8");
            if (path.length() > 2 && path.charAt(0) == '/' && path.charAt(2) == ':') {
                path = path.substring(1);
            }
            return Paths.get(path).toAbsolutePath();
        }
    }
}

