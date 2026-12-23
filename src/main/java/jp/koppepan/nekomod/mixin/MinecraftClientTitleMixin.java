package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.util.WindowTitle;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * getWindowTitle()はバニラ本体もsetScreen()やワールド参加/離脱のたびにupdateWindowTitle()経由で
 * 自動的に呼んでおり、その戻り値でウィンドウタイトルを上書きしてくる。WindowTitleユーティリティ側で
 * 毎tick Window#setTitle() を直接叩くだけだと、これらのタイミングで一瞬バニラのタイトルに
 * 戻ってからこちらが直すまでチラつく。ここでgetWindowTitle()自体の戻り値を差し替えることで、
 * バニラ側の自動呼び出しも含めて常にこちらの文字列が使われるようにする。
 */
@Mixin(MinecraftClient.class)
public class MinecraftClientTitleMixin {

    @Inject(method = "getWindowTitle", at = @At("RETURN"), cancellable = true)
    private void nekomod$onGetWindowTitle(CallbackInfoReturnable<String> cir) {
        String title = WindowTitle.computeTitle();
        if (title != null) {
            cir.setReturnValue(title);
        }
    }
}
