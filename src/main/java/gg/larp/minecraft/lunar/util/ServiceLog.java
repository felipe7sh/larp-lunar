package gg.larp.minecraft.lunar.util;

import gg.larp.minecraft.log.Log;

public final class ServiceLog {
    private ServiceLog() {}

    public static final Log log = Log.get("lunar", "services");
}

