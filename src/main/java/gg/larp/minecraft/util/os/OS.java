package gg.larp.minecraft.util.os;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;

public final class OS {
    private OS() {
    }

    public static Path getConfigFolder() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String home = System.getProperty("user.home", ".");
        if (os.contains("win")) {
            String appData = System.getenv("APPDATA");
            Path base = (appData != null && !appData.isEmpty())
                    ? Paths.get(appData)
                    : Paths.get(home, "AppData", "Roaming");
            return base.resolve(".minecraft").resolve("larp").toAbsolutePath();
        }
        if (os.contains("mac")) {
            return Paths.get(home, "Library", "Application Support", "larp").toAbsolutePath();
        }
        String xdg = System.getenv("XDG_DATA_HOME");
        Path base = (xdg != null && !xdg.isEmpty())
                ? Paths.get(xdg)
                : Paths.get(home, ".local", "share");
        return base.resolve("larp").toAbsolutePath();
    }
}

