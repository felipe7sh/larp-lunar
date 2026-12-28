package gg.larp.minecraft.lunar.mixin.com.lunarclient.websocket.badge.v1;

import com.google.protobuf.RpcCallback;
import com.google.protobuf.RpcController;
import com.lunarclient.websocket.badge.v1.BadgeService;
import com.lunarclient.websocket.badge.v1.EquipBadgeRequest;
import com.lunarclient.websocket.badge.v1.EquipBadgeResponse;
import com.lunarclient.websocket.badge.v1.LoginRequest;
import com.lunarclient.websocket.badge.v1.LoginResponse;
import gg.larp.minecraft.lunar.util.FileUtils;
import gg.larp.minecraft.lunar.util.Replies;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;

import static gg.larp.minecraft.lunar.util.ServiceLog.log;

@Mixin(value = BadgeService.Stub.class, remap = false)
public class MixinBadgeServiceStub {
    @Overwrite
    public void login(RpcController rpcController, LoginRequest loginRequest, RpcCallback<LoginResponse> rpcCallback) {

        int badgeId = FileUtils.readBadge();

        LoginResponse response = LoginResponse.newBuilder()
                .setHasAllBadgesFlag(true)
                .setEquippedBadgeId(badgeId)
                .build();

        Replies.reply(rpcCallback, response);
        log.info("badges login: unlocked all, restored badge %d", badgeId);
    }

    @Overwrite
    public void equipBadge(RpcController rpcController, EquipBadgeRequest equipBadgeRequest, RpcCallback<EquipBadgeResponse> rpcCallback) {

        FileUtils.writeBadge(equipBadgeRequest.getBadgeId());
        log.info("badge %d: equipped, saved", equipBadgeRequest.getBadgeId());
    }
}

