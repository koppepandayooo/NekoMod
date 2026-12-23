package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.util.Fonts;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.GuiTextRenderState;
import org.joml.Matrix3x2fStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * GuiGraphicsExtractor$RenderingTextCollector: チャット・ボタン等、ホバー/クリック判定付きの
 * テキストが最終的に描画登録される経路(GuiGraphicsExtractorTextMixinがフックしているtext()とは
 * 別系統、実ソースで確認済み)。addText()呼び出しだけを差し替えることで、直後の
 * findElementUnderCursor()によるホバー/クリック判定(バニラのGuiTextRenderStateをそのまま使う)
 * には手を付けずに、見た目の描画だけカスタムフォントに切り替える。
 *
 * このテキストが持つ座標変換(pose)とクリップ矩形(scissor)は、graphics側の現在のposeとは別物で、
 * バニラは描画時にGuiTextRenderState側のものを使う。スプラッシュ(メインメニューの黄色い斜めの文字)は
 * Parametersに専用のposeを載せて渡すため、graphicsの現在のposeで描くと画面の角(0,0付近)に出てしまう。
 * そのため描画の間だけgraphicsのposeをこのstateのposeへ差し替え、クリップ矩形も反映する。
 */
@Mixin(targets = "net.minecraft.client.gui.GuiGraphicsExtractor$RenderingTextCollector")
public class RenderingTextCollectorMixin {

    @Shadow
    @Final
    GuiGraphicsExtractor this$0;

    @Redirect(method = "accept(Lnet/minecraft/client/gui/TextAlignment;IILnet/minecraft/client/gui/ActiveTextCollector$Parameters;Lnet/minecraft/util/FormattedCharSequence;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/state/gui/GuiRenderState;addText(Lnet/minecraft/client/renderer/state/gui/GuiTextRenderState;)V"))
    private void nekomod$onAddText(GuiRenderState guiRenderState, GuiTextRenderState renderState) {
        if (!Fonts.customEnabled()) {
            guiRenderState.addText(renderState);
            return;
        }
        GuiTextRenderStateAccessor accessor = (GuiTextRenderStateAccessor) (Object) renderState;
        GuiGraphicsExtractor graphics = this.this$0;
        Matrix3x2fStack pose = graphics.pose();
        ScreenRectangle scissor = renderState.scissor;

        pose.pushMatrix();
        try {
            if (scissor != null) {
                // enableScissor()は渡した矩形を現在のposeで変換してしまうが、stateのscissorは既に絶対座標なので、
                // 恒等行列にしている間に積む。
                pose.identity();
                graphics.enableScissor(scissor.left(), scissor.top(), scissor.right(), scissor.bottom());
            }
            pose.set(renderState.pose);
            Fonts.drawFormatted(graphics, accessor.nekomod$getText(), accessor.nekomod$getX(), accessor.nekomod$getY(),
                    accessor.nekomod$getColor(), accessor.nekomod$getDropShadow());
        } finally {
            if (scissor != null) graphics.disableScissor();
            pose.popMatrix();
        }
    }
}
