package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.features.gui.HudEditorScreen;
import jp.koppepan.nekomod.util.DrawContext;
import jp.koppepan.nekomod.util.HudParallax;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * HUDモジュールのParallax(HudParallax参照)。毎フレームのずれの計算はここ(InGameHud#renderの先頭、
 * NekoModのHUDを描くHudRenderCallbackもこのrenderの中で呼ばれる)で1回行う。Override設定がONの時は、バニラのHUD
 * (ホットバー・体力・チャット・ボスバー等)もrender全体ごとずらす。ただし照準(ずれると狙いが合わなくなる)と
 * 睡眠中の暗転(render内で直接fillしている全画面の塗り)は打ち消して固定のまま。
 *
 * 画面全体を覆う表示(かぼちゃ・粉雪・ポータル・望遠鏡・ビネット)は、1.18.2では各メソッドが
 * 自前のMatrixStackを作って描くため、renderのMatrixStackをずらしても最初からずれない
 * (26.4版のような打ち消しは不要)。
 */
@Mixin(InGameHud.class)
public class HudParallaxMixin {

    @Unique private static boolean nekomod$renderPushed;
    @Unique private static boolean nekomod$fixedPushed;

    @Inject(method = "render", at = @At("HEAD"))
    private void nekomod$beginParallax(MatrixStack matrices, float tickDelta, CallbackInfo ci) {
        HudParallax.update(MinecraftClient.getInstance().currentScreen instanceof HudEditorScreen);
        nekomod$renderPushed = HudParallax.pushVanilla(DrawContext.wrap(matrices, 0, 0, tickDelta));
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void nekomod$endParallax(MatrixStack matrices, float tickDelta, CallbackInfo ci) {
        // 共有DrawContextは途中でwrapし直されている可能性があるため、pop前にこのmatricesで包み直す
        HudParallax.pop(DrawContext.wrap(matrices, 0, 0, tickDelta), nekomod$renderPushed);
        nekomod$renderPushed = false;
    }

    // ---- 固定のままにする物(Override中だけ、ずれを打ち消す) ----

    @Inject(method = "renderCrosshair", at = @At("HEAD"))
    private void nekomod$crosshairBegin(MatrixStack matrices, CallbackInfo ci) {
        nekomod$fixedPushed = HudParallax.pushFixed(DrawContext.wrap(matrices, 0, 0, 0f));
    }

    @Inject(method = "renderCrosshair", at = @At("RETURN"))
    private void nekomod$crosshairEnd(MatrixStack matrices, CallbackInfo ci) {
        HudParallax.pop(DrawContext.wrap(matrices, 0, 0, 0f), nekomod$fixedPushed);
        nekomod$fixedPushed = false;
    }

    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/hud/InGameHud;fill(Lnet/minecraft/client/util/math/MatrixStack;IIIII)V"))
    private void nekomod$sleepBegin(MatrixStack matrices, float tickDelta, CallbackInfo ci) {
        nekomod$fixedPushed = HudParallax.pushFixed(DrawContext.wrap(matrices, 0, 0, tickDelta));
    }

    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/hud/InGameHud;fill(Lnet/minecraft/client/util/math/MatrixStack;IIIII)V",
            shift = At.Shift.AFTER))
    private void nekomod$sleepEnd(MatrixStack matrices, float tickDelta, CallbackInfo ci) {
        HudParallax.pop(DrawContext.wrap(matrices, 0, 0, tickDelta), nekomod$fixedPushed);
        nekomod$fixedPushed = false;
    }
}
