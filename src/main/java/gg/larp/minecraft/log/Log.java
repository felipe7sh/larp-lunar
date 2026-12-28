package gg.larp.minecraft.log;

import gg.larp.minecraft.util.os.OS;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class Log {
    private static final long MAX_BYTES = 1024L * 1024L;
    private static final Map<String, Object> FILE_LOCKS = new ConcurrentHashMap<>();
    private static volatile String ownerProject;

    private final String project;
    private final String topic;

    private Log(String project, String topic) {
        this.project = project;
        this.topic = topic;
    }

    public static void setOwner(String project) {
        ownerProject = project;
    }

    public static Log get(String project) {
        return new Log(project, null);
    }

    public static Log get(String project, String topic) {
        return new Log(project, topic);
    }

    public void info(String format, Object... args) {
        write("INFO", format, args, null);
    }

    public void warn(String format, Object... args) {
        write("WARN", format, args, null);
    }

    public void error(String format, Object... args) {
        Throwable thrown = null;
        Object[] fmtArgs = args;
        if (args != null && args.length > 0 && args[args.length - 1] instanceof Throwable) {
            thrown = (Throwable) args[args.length - 1];
            fmtArgs = new Object[args.length - 1];
            System.arraycopy(args, 0, fmtArgs, 0, fmtArgs.length);
        }
        write("ERROR", format, fmtArgs, thrown);
    }



    private void write(String level, String format, Object[] args, Throwable thrown) {
        String targetProject = (ownerProject != null && "loader".equals(project)) ? ownerProject : project;
        String msg;
        try {
            msg = (args == null || args.length == 0) ? format : String.format(format, args);
        } catch (Throwable t) {
            msg = format;
        }
        String ts = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS").format(new Date());
        String prefix = topic == null ? "" : "[" + topic + "] ";
        String line = ts + " [" + level + "] " + prefix + msg;

        Path logFile = OS.getConfigFolder().resolve("logs").resolve(targetProject + ".log");
        Object lock = FILE_LOCKS.computeIfAbsent(targetProject, k -> new Object());
        synchronized (lock) {
            try {
                Files.createDirectories(logFile.getParent());
                rotateIfNeeded(logFile);
                try (BufferedWriter bw = Files.newBufferedWriter(logFile, StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {
                    bw.write(line);
                    bw.newLine();
                    if (thrown != null) {
                        StringWriter sw = new StringWriter();
                        thrown.printStackTrace(new PrintWriter(sw));
                        bw.write(sw.toString());
                    }
                }
            } catch (IOException ignored) {
            }
        }
    }

    private static void rotateIfNeeded(Path file) throws IOException {
        if (!Files.isRegularFile(file) || Files.size(file) < MAX_BYTES) {
            return;
        }
        Path rotated = file.resolveSibling(file.getFileName() + ".1");
        Files.deleteIfExists(rotated);
        Files.move(file, rotated, StandardCopyOption.REPLACE_EXISTING);
    }
}

