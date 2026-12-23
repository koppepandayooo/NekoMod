package jp.koppepan.nekomod.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import jp.koppepan.nekomod.features.modules.render.NoRender;
import jp.koppepan.nekomod.manager.ModuleManager;
import net.minecraft.client.render.BackgroundRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.CameraSubmersionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * NoRender.fog: 霧の開始・終了位置を視界のずっと奥に追いやって実質見えなくする。
 * 一般的な環境霧のみ対象(溶岩/水中/粉雪・ネザー等のthick fogは対象外)。
 * 26.4版AtmosphericFogEnvironmentMixinの1.18.2相当(BackgroundRenderer#applyFog)。
 */
@Mixin(BackgroundRenderer.class)
public class BackgroundRendererMixin {

    @Inject(method = "applyFog", at = @At("TAIL"))
    private static void nekomod$hideFog(Camera camera, BackgroundRenderer.FogType fogType, float viewDistance,
                                        boolean thickFog, CallbackInfo ci) {
        if (thickFog || camera.getSubmersionType() != CameraSubmersionType.NONE) return;
        NoRender module = (NoRender) ModuleManager.INSTANCE.getModuleByName("NoRender");
        if (module != null && module.isHidingFog()) {
            RenderSystem.setShaderFogStart(viewDistance * 4.0f);
            RenderSystem.setShaderFogEnd(viewDistance * 4.2f);
        }
    }
}
