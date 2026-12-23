package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.features.modules.render.NoRender;
import jp.koppepan.nekomod.manager.ModuleManager;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** NoRenderモジュール用。カメラオーバーレイ・睡眠暗転・ポーションアイコンの描画を止める。 */
@Mixin(Hud.class)
public class NoRenderMixin {

    private static NoRender nekomod$noRender() {
        return (NoRender) ModuleManager.INSTANCE.getModuleByName("NoRender");
    }

    @Inject(method = "extractCameraOverlays", at = @At("HEAD"), cancellable = true)
    private void nekomod$hideCameraOverlays(GuiGraphicsExtractor context, CallbackInfo ci) {
        NoRender module = nekomod$noRender();
        if (module != null && module.isHidingCameraOverlays()) ci.cancel();
    }

    @Inject(method = "extractSleepOverlay", at = @At("HEAD"), cancellable = true)
    private void nekomod$hideSleepOverlay(GuiGraphicsExtractor context, CallbackInfo ci) {
        NoRender module = nekomod$noRender();
        if (module != null && module.isHidingSleepOverlay()) ci.cancel();
    }

    // 26.4ではDeltaTracker引数が消え、GuiGraphicsExtractorのみになった
    @Inject(method = "extractEffects", at = @At("HEAD"), cancellable = true)
    private void nekomod$hidePotionIcons(GuiGraphicsExtractor context, CallbackInfo ci) {
        NoRender module = nekomod$noRender();
        if (module != null && module.isHidingPotionIcons()) ci.cancel();
    }
}
