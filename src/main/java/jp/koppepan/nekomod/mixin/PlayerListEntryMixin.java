package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.render.SkinChanger;
import jp.koppepan.nekomod.manager.ModuleManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * SkinChangerのTab一覧側の差し替え。自分のUUIDのエントリだけ、顔(スキン)と
 * マント/腕の太さを読み込み済みスキンのものへ差し替える(自分の画面だけ)。
 * 体側はAbstractClientPlayerEntityMixinで差し替える。
 */
@Mixin(PlayerListEntry.class)
public class PlayerListEntryMixin {

    @Unique
    private SkinChanger nekomod$skinChanger() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return null;
        PlayerListEntry self = (PlayerListEntry) (Object) this;
        if (!self.getProfile().getId().equals(client.player.getUuid())) return null;
        Module m = ModuleManager.INSTANCE.getModuleByName("SkinChanger");
        return (m instanceof SkinChanger skinChanger) ? skinChanger : null;
    }

    @Inject(method = "getSkinTexture", at = @At("RETURN"), cancellable = true)
    private void nekomod$skinTexture(CallbackInfoReturnable<Identifier> cir) {
        SkinChanger skinChanger = nekomod$skinChanger();
        if (skinChanger != null) cir.setReturnValue(skinChanger.applySkin(cir.getReturnValue()));
    }

    @Inject(method = "getCapeTexture", at = @At("RETURN"), cancellable = true)
    private void nekomod$capeTexture(CallbackInfoReturnable<Identifier> cir) {
        SkinChanger skinChanger = nekomod$skinChanger();
        if (skinChanger != null) cir.setReturnValue(skinChanger.applyCape(cir.getReturnValue()));
    }

    @Inject(method = "getElytraTexture", at = @At("RETURN"), cancellable = true)
    private void nekomod$elytraTexture(CallbackInfoReturnable<Identifier> cir) {
        SkinChanger skinChanger = nekomod$skinChanger();
        if (skinChanger != null) cir.setReturnValue(skinChanger.applyCape(cir.getReturnValue()));
    }

    @Inject(method = "getModel", at = @At("RETURN"), cancellable = true)
    private void nekomod$model(CallbackInfoReturnable<String> cir) {
        SkinChanger skinChanger = nekomod$skinChanger();
        if (skinChanger != null) cir.setReturnValue(skinChanger.applyModel(cir.getReturnValue()));
    }
}
