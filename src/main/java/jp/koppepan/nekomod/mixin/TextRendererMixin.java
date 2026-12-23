package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.util.DrawContext;
import jp.koppepan.nekomod.util.Fonts;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.text.OrderedText;
import net.minecraft.util.math.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Fontモジュールのfont設定(CustomFontRenderer)を、NekoMod自前のUIだけでなく
 * バニラのテキスト描画全般(アイテム名・メインメニューのボタン・ボスバー・タイトル等)にも
 * 適用する。1.18.2のTextRendererは公開draw/drawWithShadow(String/Text/OrderedText)が
 * 全て非公開draw(String/OrderedText, float, float, int, Matrix4f, boolean)に集約されるため、
 * この2箇所をキャンセルして差し替えるだけで全経路をカバーできる
 * (26.4版GuiGraphicsExtractorTextMixin / RenderingTextCollectorMixin /
 * GuiTextRenderStateAccessorの1.18.2相当。ワールド内の名札等、VertexConsumerProviderを
 * 取る別オーバーロードは対象外で、26.4版のGUI限定という範囲と揃えている)。
 *
 * Fonts.drawVanilla()は共有DrawContextをwrap()し直すため、自前画面の描画中に
 * バニラ部品の文字を横取りしても描画状態が壊れないよう、呼び出し前後で退避・復元する。
 */
@Mixin(TextRenderer.class)
public class TextRendererMixin {

    @Inject(method = "draw(Ljava/lang/String;FFILnet/minecraft/util/math/Matrix4f;ZZ)I",
            at = @At("HEAD"), cancellable = true)
    private void nekomod$onDrawString(String text, float x, float y, int color, Matrix4f matrix,
                                      boolean shadow, boolean mirror, CallbackInfoReturnable<Integer> cir) {
        if (text == null || !Fonts.customEnabled()) return;
        DrawContext.SavedState saved = DrawContext.saveState();
        try {
            cir.setReturnValue(Fonts.drawVanilla(text, x, y, color, matrix, shadow));
        } finally {
            DrawContext.restoreState(saved);
        }
    }

    @Inject(method = "draw(Lnet/minecraft/text/OrderedText;FFILnet/minecraft/util/math/Matrix4f;Z)I",
            at = @At("HEAD"), cancellable = true)
    private void nekomod$onDrawOrderedText(OrderedText text, float x, float y, int color, Matrix4f matrix,
                                           boolean shadow, CallbackInfoReturnable<Integer> cir) {
        if (text == null || !Fonts.customEnabled()) return;
        DrawContext.SavedState saved = DrawContext.saveState();
        try {
            cir.setReturnValue(Fonts.drawVanilla(text, x, y, color, matrix, shadow));
        } finally {
            DrawContext.restoreState(saved);
        }
    }
}
