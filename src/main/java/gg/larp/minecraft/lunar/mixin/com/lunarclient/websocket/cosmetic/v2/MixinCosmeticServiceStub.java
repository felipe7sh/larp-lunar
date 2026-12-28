package gg.larp.minecraft.lunar.mixin.com.lunarclient.websocket.cosmetic.v2;

import com.google.protobuf.RpcCallback;
import com.google.protobuf.RpcController;
import com.google.protobuf.Timestamp;
import com.lunarclient.common.v1.Color;
import com.lunarclient.websocket.cosmetic.v2.CosmeticService;
import com.lunarclient.websocket.cosmetic.v2.CreateOutfitRequest;
import com.lunarclient.websocket.cosmetic.v2.CreateOutfitResponse;
import com.lunarclient.websocket.cosmetic.v2.DeleteOutfitRequest;
import com.lunarclient.websocket.cosmetic.v2.DeleteOutfitResponse;
import com.lunarclient.websocket.cosmetic.v2.LoginRequest;
import com.lunarclient.websocket.cosmetic.v2.LoginResponse;
import com.lunarclient.websocket.cosmetic.v2.Outfit;
import com.lunarclient.websocket.cosmetic.v2.OutfitTree;
import com.lunarclient.websocket.cosmetic.v2.SelectOutfitRequest;
import com.lunarclient.websocket.cosmetic.v2.SelectOutfitResponse;
import com.lunarclient.websocket.cosmetic.v2.UpdateLogoColorRequest;
import com.lunarclient.websocket.cosmetic.v2.UpdateLogoColorResponse;
import com.lunarclient.websocket.cosmetic.v2.UpdateLunarPlusColorRequest;
import com.lunarclient.websocket.cosmetic.v2.UpdateLunarPlusColorResponse;
import com.lunarclient.websocket.cosmetic.v2.UpdateOutfitRequest;
import com.lunarclient.websocket.cosmetic.v2.UpdateOutfitResponse;
import gg.larp.minecraft.lunar.util.FileUtils;
import gg.larp.minecraft.lunar.util.LunarPlus;
import gg.larp.minecraft.lunar.util.Replies;
import gg.larp.minecraft.lunar.util.StaffMods;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;

import java.util.List;

import static gg.larp.minecraft.lunar.util.ServiceLog.log;

@Mixin(value = CosmeticService.Stub.class, remap = false)
public class MixinCosmeticServiceStub {
    @Overwrite
    public void login(RpcController rpcController, LoginRequest loginRequest, RpcCallback<LoginResponse> rpcCallback) {
        StaffMods.unlock();

        List<Outfit> outfits = FileUtils.readOutfits();
        OutfitTree outfitTree = FileUtils.readOutfitTree(outfits);
        Color logoColor = FileUtils.readLogoColor();
        UpdateLunarPlusColorRequest lunarPlus = FileUtils.readLunarPlus();

        LoginResponse response = LoginResponse.newBuilder()
                .setHasAllCosmeticsFlag(true)
                .setArtistTools(true)
                .addAllOutfits(outfits)
                .setOutfitTree(outfitTree)

                .setLogoColor(logoColor)
                .setSelectedLogoColor(logoColor)
                .addAllAvailableLogoColors(LunarPlus.LOGO_COLORS)

                .setPlusColor(lunarPlus.getPlusColor())
                .setPlusHidden(lunarPlus.getPlusHidden())
                .addAllAvailableLunarPlusColors(LunarPlus.PLUS_COLORS)
                .build();

        Replies.reply(rpcCallback, response);
        log.info("cosmetics login: unlocked all, artist tools on, lunar+ %s%s, logo %s, restored %d outfit(s)",
                LunarPlus.hex(lunarPlus.getPlusColor().getColor()), lunarPlus.getPlusHidden() ? " (hidden)" : "",
                LunarPlus.hex(logoColor.getColor()), outfits.size());

    }

    @Overwrite
    public void createOutfit(RpcController rpcController, CreateOutfitRequest createOutfitRequest, RpcCallback<CreateOutfitResponse> rpcCallback) {
        long now = System.currentTimeMillis();
        Timestamp timestamp = Timestamp.newBuilder()
                .setSeconds(now / 1000)
                .setNanos((int) (now % 1000) * 1000000)
                .build();

        Outfit outfit = Outfit.newBuilder()
                .setId(FileUtils.randomUuid())
                .setName(createOutfitRequest.getName())
                .setCreatedAt(timestamp)
                .setUpdatedAt(timestamp)
                .build();

        List<Outfit> outfits = FileUtils.readOutfits();
        outfits.add(outfit);
        FileUtils.writeOutfits(outfits);
        log.info("outfit '%s': created, %d outfit(s) saved", outfit.getName(), outfits.size());

        CreateOutfitResponse response = CreateOutfitResponse.newBuilder()
                .setStatus(CreateOutfitResponse.Status.STATUS_OK)
                .setOutfit(outfit)
                .build();

        Replies.reply(rpcCallback, response);
    }

    @Overwrite
    public void updateOutfit(RpcController rpcController, UpdateOutfitRequest updateOutfitRequest, RpcCallback<UpdateOutfitResponse> rpcCallback) {
        Outfit outfit = updateOutfitRequest.getOutfit();

        List<Outfit> outfits = FileUtils.readOutfits();
        boolean replaced = false;
        for (int i = 0; i < outfits.size(); i++) {
            if (outfits.get(i).getId().equals(outfit.getId())) {
                outfits.set(i, outfit);
                replaced = true;
            }
        }
        if (!replaced) {
            outfits.add(outfit);
        }

        FileUtils.writeOutfits(outfits);
        log.info("outfit '%s': %s with %d cosmetic(s), saved", outfit.getName(), replaced ? "updated" : "added", outfit.getCosmeticsCount());
    }

    @Overwrite
    public void deleteOutfit(RpcController rpcController, DeleteOutfitRequest deleteOutfitRequest, RpcCallback<DeleteOutfitResponse> rpcCallback) {

        List<Outfit> outfits = FileUtils.readOutfits();
        OutfitTree outfitTree = FileUtils.readOutfitTree(outfits);
        String deleted = null;
        for (int i = outfits.size() - 1; i >= 0; i--) {
            if (outfits.get(i).getId().equals(deleteOutfitRequest.getOutfitId())) {
                deleted = outfits.remove(i).getName();
            }
        }
        FileUtils.writeOutfits(outfits);
        FileUtils.writeOutfitTree(FileUtils.fixOutfitTree(outfitTree, outfits));
        if (deleted == null)
            log.warn("outfit delete: not among the %d saved outfit(s), nothing deleted", outfits.size());
        else log.info("outfit '%s': deleted, %d outfit(s) left", deleted, outfits.size());

        DeleteOutfitResponse response = DeleteOutfitResponse.newBuilder()
                .setStatus(DeleteOutfitResponse.Status.STATUS_OK)
                .build();

        Replies.reply(rpcCallback, response);
    }

    @Overwrite
    public void selectOutfit(RpcController rpcController, SelectOutfitRequest selectOutfitRequest, RpcCallback<SelectOutfitResponse> rpcCallback) {

        FileUtils.writeOutfitTree(selectOutfitRequest.getOutfitTree());
        log.info("outfit selection: saved");

        SelectOutfitResponse response = SelectOutfitResponse.newBuilder()
                .setStatus(SelectOutfitResponse.Status.STATUS_OK)
                .build();

        Replies.reply(rpcCallback, response);
    }

    @Overwrite
    public void updateLogoColor(RpcController rpcController, UpdateLogoColorRequest updateLogoColorRequest, RpcCallback<UpdateLogoColorResponse> rpcCallback) {

        FileUtils.writeLogoColor(updateLogoColorRequest.getLogoColor());
        log.info("logo color %s: equipped, saved", LunarPlus.hex(updateLogoColorRequest.getLogoColor().getColor()));
    }

    @Overwrite
    public void updateLunarPlusColor(RpcController rpcController, UpdateLunarPlusColorRequest updateLunarPlusColorRequest, RpcCallback<UpdateLunarPlusColorResponse> rpcCallback) {

        FileUtils.writeLunarPlus(updateLunarPlusColorRequest);
        if (updateLunarPlusColorRequest.getPlusHidden()) log.info("lunar+ plus: hidden, saved");
        else log.info("lunar+ color %s: equipped, saved", LunarPlus.hex(updateLunarPlusColorRequest.getPlusColor().getColor()));
    }
}

