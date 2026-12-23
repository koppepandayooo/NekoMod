package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.util.Fonts;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Fontモジュールのfont設定(CustomFontRenderer)を、NekoMod自前のUIだけでなく
 * バニラのテキスト描画全般(アイテム名・メインメニューのボタン・ボスバー・タイトル等)にも
 * 適用する。GuiGraphicsExtractor#text(...)のString/Component版オーバーロードは実ソース上
 * 全てFormattedCharSequence版(このメソッド)に集約されるため、ここ1箇所をキャンセルして
 * 差し替えるだけで全経路をカバーできる。
 *
 * 既知の制限: バニラのcenteredText()系やボタンの中央寄せは`Font#width()`(バニラのフォント
 * 幅計算)でx座標を決めてから`text()`を呼ぶため、ここで実際に描画する幅(カスタムフォントの
 * グリフ幅)とズレることがある。`Font#width()`自体を差し替えるにはバニラのグリフ計測系全体を
 * 置き換える必要があり影響範囲が大きすぎるため、v1では見た目のズレは許容する。
 */
@Mixin(GuiGraphicsExtractor.class)
public class GuiGraphicsExtractorTextMixin {

    @Inject(method = "text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)V",
            at = @At("HEAD"), cancellable = true)
    private void nekomod$onDrawText(Font font, FormattedCharSequence str, int x, int y, int color, boolean dropShadow, CallbackInfo ci) {
        if (!Fonts.customEnabled()) return;
        ci.cancel();
        if (ARGB.alpha(color) == 0) return;
        GuiGraphicsExtractor self = (GuiGraphicsExtractor) (Object) this;
        Fonts.drawFormatted(self, str, x, y, color, dropShadow);
    }
}
