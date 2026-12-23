package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.util.Fonts;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.text.OrderedText;
import net.minecraft.text.StringVisitable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * バニラの位置決め計算(中央寄せ・コマンド予測のゴースト文字・入力欄のカーソル位置等)は
 * すべてTextRenderer#getWidth(...)の戻り値を基準にしている。カスタムフォント有効時は実際に描画される
 * グリフ幅もカスタムフォント基準に変わるため、getWidth()自体もここで合わせて差し替えないと、
 * 「配置はバニラフォント基準、見た目はカスタムフォント基準」でズレが出る
 * (コマンド予測の位置ズレ・文字間の隙間として実機で確認済み)。
 */
@Mixin(TextRenderer.class)
public class FontWidthMixin {

    @Inject(method = "getWidth(Ljava/lang/String;)I", at = @At("HEAD"), cancellable = true)
    private void nekomod$widthString(String str, CallbackInfoReturnable<Integer> cir) {
        if (Fonts.customEnabled()) cir.setReturnValue(Fonts.customWidth(str));
    }

    @Inject(method = "getWidth(Lnet/minecraft/text/StringVisitable;)I", at = @At("HEAD"), cancellable = true)
    private void nekomod$widthStringVisitable(StringVisitable text, CallbackInfoReturnable<Integer> cir) {
        if (Fonts.customEnabled()) cir.setReturnValue(Fonts.customWidth(text));
    }

    @Inject(method = "getWidth(Lnet/minecraft/text/OrderedText;)I", at = @At("HEAD"), cancellable = true)
    private void nekomod$widthOrderedText(OrderedText text, CallbackInfoReturnable<Integer> cir) {
        if (Fonts.customEnabled()) cir.setReturnValue(Fonts.customWidth(text));
    }
}
