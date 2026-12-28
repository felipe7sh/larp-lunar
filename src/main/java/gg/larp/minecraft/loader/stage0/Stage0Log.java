package gg.larp.minecraft.loader.stage0;

import gg.larp.minecraft.util.os.OS;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public final class Stage0Log {
    private Stage0Log() {}

    private static final String STARTED = "larp.stage0.log.started";

    public static void info(String format, Object... args) {
        write("INFO", format(format, args), null);
    }

    public static void warn(String format, Object... args) {
        write("WARN", format(format, args), null);
    }

    public static void error(String message, Throwable t) {
        write("ERROR", message, t);
    }

    private static synchronized void write(String level, String message, Throwable t) {

        String line = now() + " " + (level.length() == 4 ? level + " " : level) + " ["
                + Thread.currentThread().getName() + "] (Larp/stage0) " + message;
        System.out.println(line);
        if (t != null) t.printStackTrace(System.out);

        try {
            Path file = OS.getConfigFolder().resolve("logs").resolve("stage0.log");
            Files.createDirectories(file.getParent());
            boolean first = System.getProperties().putIfAbsent(STARTED, "true") == null;
            try (Writer out = Files.newBufferedWriter(file, StandardCharsets.UTF_8, StandardOpenOption.CREATE, first ? StandardOpenOption.TRUNCATE_EXISTING : StandardOpenOption.APPEND)) {
                if (first) out.write(header());
                out.write(line + System.lineSeparator());
                if (t != null) out.write(stackTrace(t));
            }
        } catch (IOException | RuntimeException ignored) {

        }
    }

    private static String now() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS").format(new Date());
    }

    static String header() {
        String n = System.lineSeparator();
        return "==== Larp/stage0 log, started " + now() + " ====" + n
                + "jar:         " + jar(Stage0Log.class) + n
                + "java:        " + System.getProperty("java.version") + " (" + System.getProperty("java.vendor") + ")" + n
                + "os:          " + System.getProperty("os.name") + " " + System.getProperty("os.version")
                + " (" + System.getProperty("os.arch") + ")" + n
                + "folder:      " + OS.getConfigFolder() + n
                + "hook:        " + System.getProperty("larp.stage0.claimed", "none yet") + n;
    }

    static String jar(Class<?> type) {
        try {
            return type.getProtectionDomain().getCodeSource().getLocation().toString();
        } catch (RuntimeException e) {
            return "unknown";
        }
    }

    private static String format(String format, Object[] args) {
        if (args.length == 0) return format;
        try {
            return String.format(Locale.ROOT, format, args);
        } catch (RuntimeException e) {
            return format;
        }
    }

    private static String stackTrace(Throwable t) {
        StringWriter out = new StringWriter();
        t.printStackTrace(new PrintWriter(out));
        return out.toString();
    }
}

