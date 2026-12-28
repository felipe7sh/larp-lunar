package gg.larp.minecraft.patch;

import gg.larp.minecraft.log.Log;

public final class PatchContext {
    private final String project;
    private final String platform;
    private final String coreVersion;
    private final Log log;

    public PatchContext(String project, String platform, String coreVersion) {
        this.project = project;
        this.platform = platform;
        this.coreVersion = coreVersion;
        this.log = Log.get(project);
    }

    public String project() {
        return project;
    }

    public String platform() {
        return platform;
    }

    public String coreVersion() {
        return coreVersion;
    }

    public Log log() {
        return log;
    }
}

