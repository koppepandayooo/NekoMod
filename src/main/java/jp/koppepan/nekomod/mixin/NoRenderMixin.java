package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.features.modules.render.NoRender;
import jp.koppepan.nekomod.manager.ModuleManager;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * NoRenderモジュール用。カメラオーバーレイ・睡眠暗転・ポーションアイコンの描画を止める。
 * 26.4版ではカメラオーバーレイがextractCameraOverlays1箇所に集約されていたが、1.18.2では
 * renderOverlay(かぼちゃ・粉雪・凍結等)/renderSpyglassOverlay/renderPortalOverlay/
 * renderVignetteOverlayに分かれているため、それぞれ止める。
 * 睡眠暗転は専用メソッドが無くrender()内の全画面fill1箇所だけなので、その呼び出しを差し替える。
 * なおmixins.jsonではHudParallaxMixinより前に置くこと(HEADでキャンセルする側が先に走らないと、
 * Parallaxのpushだけされてpopされない行列漏れになる)。
 */
@Mixin(InGameHud.class)
public class NoRenderMixin {

    private static NoRender nekomod$noRender() {
        return (NoRender) ModuleManager.INSTANCE.getModuleByName("NoRender");
    }

    private static boolean nekomod$hidingCameraOverlays() {
        NoRender module = nekomod$noRender();
        return module != null && module.isHidingCameraOverlays();
    }

    @Inject(method = "renderOverlay", at = @At("HEAD"), cancellable = true)
    private void nekomod$hideOverlay(Identifier texture, float opacity, CallbackInfo ci) {
        if (nekomod$hidingCameraOverlays()) ci.cancel();
    }

    @Inject(method = "renderSpyglassOverlay", at = @At("HEAD"), cancellable = true)
    private void nekomod$hideSpyglassOverlay(float scale, CallbackInfo ci) {
        if (nekomod$hidingCameraOverlays()) ci.cancel();
    }

    @Inject(method = "renderPortalOverlay", at = @At("HEAD"), cancellable = true)
    private void nekomod$hidePortalOverlay(float nauseaStrength, CallbackInfo ci) {
        if (nekomod$hidingCameraOverlays()) ci.cancel();
    }

    @Inject(method = "renderVignetteOverlay", at = @At("HEAD"), cancellable = true)
    private void nekomod$hideVignetteOverlay(Entity entity, CallbackInfo ci) {
        if (nekomod$hidingCameraOverlays()) ci.cancel();
    }

    @Redirect(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/hud/InGameHud;fill(Lnet/minecraft/client/util/math/MatrixStack;IIIII)V"))
    private void nekomod$hideSleepOverlay(MatrixStack matrices, int x1, int y1, int x2, int y2, int color) {
        NoRender module = nekomod$noRender();
        if (module != null && module.isHidingSleepOverlay()) return;
        DrawableHelper.fill(matrices, x1, y1, x2, y2, color);
    }

    @Inject(method = "renderStatusEffectOverlay", at = @At("HEAD"), cancellable = true)
    private void nekomod$hidePotionIcons(MatrixStack matrices, CallbackInfo ci) {
        NoRender module = nekomod$noRender();
        if (module != null && module.isHidingPotionIcons()) ci.cancel();
    }
}
