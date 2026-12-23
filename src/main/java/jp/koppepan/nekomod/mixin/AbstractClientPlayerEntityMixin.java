package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.render.Cape;
import jp.koppepan.nekomod.features.modules.render.SkinChanger;
import jp.koppepan.nekomod.manager.ModuleManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * SkinChangerの体側の差し替え。自分自身の時だけ、スキン/マント/エリトラ/腕の太さを
 * 読み込み済みスキンのものへ差し替える(自分の画面だけ)。Tab一覧の顔は
 * PlayerListEntryMixin側で差し替える。
 */
@Mixin(AbstractClientPlayerEntity.class)
public class AbstractClientPlayerEntityMixin {

    @Unique
    private SkinChanger nekomod$skinChanger() {
        if ((Object) this != MinecraftClient.getInstance().player) return null;
        Module m = ModuleManager.INSTANCE.getModuleByName("SkinChanger");
        return (m instanceof SkinChanger skinChanger) ? skinChanger : null;
    }

    @Inject(method = "getSkinTexture", at = @At("RETURN"), cancellable = true)
    private void nekomod$skinTexture(CallbackInfoReturnable<Identifier> cir) {
        SkinChanger skinChanger = nekomod$skinChanger();
        if (skinChanger != null) cir.setReturnValue(skinChanger.applySkin(cir.getReturnValue()));
    }

    @Unique
    private Cape nekomod$cape() {
        if ((Object) this != MinecraftClient.getInstance().player) return null;
        Module m = ModuleManager.INSTANCE.getModuleByName("Cape");
        return (m instanceof Cape cape) ? cape : null;
    }

    @Inject(method = "getCapeTexture", at = @At("RETURN"), cancellable = true)
    private void nekomod$capeTexture(CallbackInfoReturnable<Identifier> cir) {
        SkinChanger skinChanger = nekomod$skinChanger();
        if (skinChanger != null) cir.setReturnValue(skinChanger.applyCape(cir.getReturnValue()));
        Cape cape = nekomod$cape();
        if (cape != null) cir.setReturnValue(cape.applyCape(cir.getReturnValue()));
    }

    @Inject(method = "getElytraTexture", at = @At("RETURN"), cancellable = true)
    private void nekomod$elytraTexture(CallbackInfoReturnable<Identifier> cir) {
        SkinChanger skinChanger = nekomod$skinChanger();
        if (skinChanger != null) cir.setReturnValue(skinChanger.applyCape(cir.getReturnValue()));
        Cape cape = nekomod$cape();
        if (cape != null) cir.setReturnValue(cape.applyCape(cir.getReturnValue()));
    }

    @Inject(method = "getModel", at = @At("RETURN"), cancellable = true)
    private void nekomod$model(CallbackInfoReturnable<String> cir) {
        SkinChanger skinChanger = nekomod$skinChanger();
        if (skinChanger != null) cir.setReturnValue(skinChanger.applyModel(cir.getReturnValue()));
    }

    // KeepCapeがOFFの時、元のスキンにマントが無くても取得したマントを描画させる
    // (逆に取得したスキンにマントが無ければ、元のマントも描画させない)。
    @Inject(method = "canRenderCapeTexture", at = @At("RETURN"), cancellable = true)
    private void nekomod$canRenderCape(CallbackInfoReturnable<Boolean> cir) {
        Cape cape = nekomod$cape();
        if (cape != null && cape.capeRenderOverride() != null) {
            cir.setReturnValue(!((AbstractClientPlayerEntity) (Object) this).isInvisible());
            return;
        }
        SkinChanger skinChanger = nekomod$skinChanger();
        if (skinChanger == null) return;
        Boolean override = skinChanger.capeRenderOverride();
        if (override != null) {
            cir.setReturnValue(override && !((AbstractClientPlayerEntity) (Object) this).isInvisible());
        }
    }

    @Inject(method = "canRenderElytraTexture", at = @At("RETURN"), cancellable = true)
    private void nekomod$canRenderElytra(CallbackInfoReturnable<Boolean> cir) {
        Cape cape = nekomod$cape();
        if (cape != null && cape.capeRenderOverride() != null) {
            cir.setReturnValue(true);
            return;
        }
        SkinChanger skinChanger = nekomod$skinChanger();
        if (skinChanger == null) return;
        Boolean override = skinChanger.capeRenderOverride();
        if (override != null) cir.setReturnValue(override);
    }
}
