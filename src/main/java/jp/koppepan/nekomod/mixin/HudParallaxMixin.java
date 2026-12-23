package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.features.gui.HudEditorScreen;
import jp.koppepan.nekomod.util.HudParallax;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * HUDモジュールのParallax(HudParallax参照)。毎フレームのずれの計算はここ(Hud#extractRenderStateの先頭、
 * NekoModのHUDを描くHudElementRegistryの要素もこの中で呼ばれる)で1回行う。Override設定がONの時は、バニラのHUD
 * (ホットバー・体力・チャット・ボスバー等)もextractRenderState全体ごとずらす。ただし照準(ずれると狙いが合わなくなる)、
 * 画面全体を覆う表示(extractCameraOverlays: かぼちゃ・粉雪・ポータル・望遠鏡・ビネット等、ずれると端に隙間が見える)、
 * 睡眠中の暗転(extractSleepOverlay)は打ち消して固定のまま。
 */
@Mixin(Hud.class)
public class HudParallaxMixin {

    @Unique private static boolean nekomod$renderPushed;
    @Unique private static boolean nekomod$fixedPushed;

    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void nekomod$beginParallax(GuiGraphicsExtractor context, CallbackInfo ci) {
        HudParallax.update(Minecraft.getInstance().gui.screen() instanceof HudEditorScreen);
        nekomod$renderPushed = HudParallax.pushVanilla(context);
    }

    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void nekomod$endParallax(GuiGraphicsExtractor context, CallbackInfo ci) {
        HudParallax.pop(context, nekomod$renderPushed);
        nekomod$renderPushed = false;
    }

    // ---- 固定のままにする物(Override中だけ、ずれを打ち消す) ----

    @Inject(method = "extractCrosshair", at = @At("HEAD"))
    private void nekomod$crosshairBegin(GuiGraphicsExtractor context, CallbackInfo ci) {
        nekomod$fixedPushed = HudParallax.pushFixed(context);
    }

    @Inject(method = "extractCrosshair", at = @At("RETURN"))
    private void nekomod$crosshairEnd(GuiGraphicsExtractor context, CallbackInfo ci) {
        HudParallax.pop(context, nekomod$fixedPushed);
        nekomod$fixedPushed = false;
    }

    @Inject(method = "extractCameraOverlays", at = @At("HEAD"))
    private void nekomod$overlaysBegin(GuiGraphicsExtractor context, CallbackInfo ci) {
        nekomod$fixedPushed = HudParallax.pushFixed(context);
    }

    @Inject(method = "extractCameraOverlays", at = @At("RETURN"))
    private void nekomod$overlaysEnd(GuiGraphicsExtractor context, CallbackInfo ci) {
        HudParallax.pop(context, nekomod$fixedPushed);
        nekomod$fixedPushed = false;
    }

    @Inject(method = "extractSleepOverlay", at = @At("HEAD"))
    private void nekomod$sleepBegin(GuiGraphicsExtractor context, CallbackInfo ci) {
        nekomod$fixedPushed = HudParallax.pushFixed(context);
    }

    @Inject(method = "extractSleepOverlay", at = @At("RETURN"))
    private void nekomod$sleepEnd(GuiGraphicsExtractor context, CallbackInfo ci) {
        HudParallax.pop(context, nekomod$fixedPushed);
        nekomod$fixedPushed = false;
    }
}
