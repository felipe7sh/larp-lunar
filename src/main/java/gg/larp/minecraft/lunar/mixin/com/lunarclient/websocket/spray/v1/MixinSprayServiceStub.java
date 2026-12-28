package gg.larp.minecraft.lunar.mixin.com.lunarclient.websocket.spray.v1;

import com.google.protobuf.RpcCallback;
import com.google.protobuf.RpcController;
import com.lunarclient.websocket.spray.v1.EquippedSpray;
import com.lunarclient.websocket.spray.v1.LoginRequest;
import com.lunarclient.websocket.spray.v1.LoginResponse;
import com.lunarclient.websocket.spray.v1.SprayService;
import com.lunarclient.websocket.spray.v1.UpdateEquippedSpraysRequest;
import com.lunarclient.websocket.spray.v1.UpdateEquippedSpraysResponse;
import com.lunarclient.websocket.spray.v1.UseSprayRequest;
import com.lunarclient.websocket.spray.v1.UseSprayResponse;
import gg.larp.minecraft.lunar.util.FileUtils;
import gg.larp.minecraft.lunar.util.Replies;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;

import java.util.List;

import static gg.larp.minecraft.lunar.util.ServiceLog.log;

@Mixin(value = SprayService.Stub.class, remap = false)
public class MixinSprayServiceStub {
    @Overwrite
    public void login(RpcController rpcController, LoginRequest loginRequest, RpcCallback<LoginResponse> rpcCallback) {

        List<EquippedSpray> equippedSprays = FileUtils.readEquippedSprays();

        LoginResponse response = LoginResponse.newBuilder()
                .setHasAllSpraysFlag(true)
                .addAllEquippedSprays(equippedSprays)
                .build();

        Replies.reply(rpcCallback, response);
        log.info("sprays login: unlocked all, restored %d equipped spray(s)", equippedSprays.size());
    }

    @Overwrite
    public void useSpray(RpcController rpcController, UseSprayRequest useSprayRequest, RpcCallback<UseSprayResponse> rpcCallback) {

        UseSprayResponse response = UseSprayResponse.newBuilder()
                .setStatus(UseSprayResponse.Status.STATUS_OK)
                .build();

        Replies.reply(rpcCallback, response);
        log.info("spray %d: used, allowed", useSprayRequest.getSprayId());
    }

    @Overwrite
    public void updateEquippedSprays(RpcController rpcController, UpdateEquippedSpraysRequest updateEquippedSpraysRequest, RpcCallback<UpdateEquippedSpraysResponse> rpcCallback) {

        FileUtils.writeEquippedSprays(updateEquippedSpraysRequest.getEquippedSpraysList());
        log.info("equipped sprays: %d saved", updateEquippedSpraysRequest.getEquippedSpraysCount());
    }
}

