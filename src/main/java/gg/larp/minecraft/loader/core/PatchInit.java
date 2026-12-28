package gg.larp.minecraft.loader.core;

import gg.larp.minecraft.log.Log;
import gg.larp.minecraft.patch.LarpPatch;
import gg.larp.minecraft.patch.PatchContext;

import java.util.ArrayList;
import java.util.List;

public final class PatchInit {
    private PatchInit() {
    }

    static final String PENDING = "larp.loader.pending";
    static final String PLATFORM = "larp.loader.platform";
    static final String CORE_VERSION = "larp.loader.coreVersion";

    public static void runPending() {
        Object pending = System.getProperties().remove(PENDING);
        if (!(pending instanceof String)) {
            return;
        }
        Log log = Log.get("loader", "init");
        String platform = System.getProperty(PLATFORM, "unknown");
        String coreVersion = System.getProperty(CORE_VERSION, "unknown");
        for (String[] entry : entries((String) pending)) {
            String project = entry[0];
            String className = entry[1];
            try {
                Class<?> type = Class.forName(className, true, PatchInit.class.getClassLoader());
                if (!LarpPatch.class.isAssignableFrom(type)) {
                    log.error("%s: %s is not an LarpPatch, skipped", project, className);
                    continue;
                }
                LarpPatch patch = (LarpPatch) type.getDeclaredConstructor().newInstance();
                patch.init(new PatchContext(project, platform, coreVersion));
                log.info("%s: initialized %s", project, className);
            } catch (Throwable t) {
                log.error("%s: %s failed to initialize", project, className, t);
            }
        }
    }

    static List<String[]> entries(String pending) {
        List<String[]> entries = new ArrayList<>();
        if (pending == null) return entries;
        for (String line : pending.split("\n")) {
            int split = line.indexOf('=');
            if (split > 0 && split < line.length() - 1) {
                entries.add(new String[]{line.substring(0, split), line.substring(split + 1)});
            }
        }
        return entries;
    }

    static String encode(List<String[]> entries) {
        StringBuilder out = new StringBuilder();
        for (String[] entry : entries) {
            if (out.length() > 0) out.append('\n');
            out.append(entry[0]).append('=').append(entry[1]);
        }
        return out.toString();
    }
}

