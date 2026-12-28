package gg.larp.minecraft.lunar;

import gg.larp.minecraft.lunar.util.LarpRuntime;
import gg.larp.minecraft.patch.LarpPatch;
import gg.larp.minecraft.patch.PatchContext;

public class LarpLunar implements LarpPatch {
    @Override
    public void init(PatchContext context) {
        context.log().info("larp: initialized on %s, core %s", context.platform(), context.coreVersion());

        LarpRuntime.bootstrap();
    }
}

