package jp.koppepan.nekomod.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.render.BlockHighlight;
import jp.koppepan.nekomod.features.modules.render.BreadCrumbs;
import jp.koppepan.nekomod.manager.ModuleManager;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {

    @Inject(method = "submitFeatures", at = @At("TAIL"))
    private void nekomod$submitBreadCrumbs(LevelRenderState state, SubmitNodeCollector queue,
                                           boolean renderBlockOutline, CallbackInfo ci) {
        Module module = ModuleManager.INSTANCE.getModuleByName("BreadCrumbs");
        if (module instanceof BreadCrumbs bread && bread.isEnabled()) {
            bread.submit(state, queue);
        }
    }

    /** BlockHighlight有効時はバニラ枠線の送信を丸ごと置き換える。 */
    @Inject(method = "submitBlockOutline", at = @At("HEAD"), cancellable = true)
    private void nekomod$replaceBlockOutline(PoseStack poseStack, SubmitNodeCollector queue,
                                             LevelRenderState state, CallbackInfo ci) {
        Module module = ModuleManager.INSTANCE.getModuleByName("BlockHighlight");
        if (!(module instanceof BlockHighlight highlight) || !highlight.isEnabled()) return;

        highlight.submit(state, queue);
        ci.cancel();
    }
}
