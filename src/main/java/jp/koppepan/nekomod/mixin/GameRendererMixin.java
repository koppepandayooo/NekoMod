package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.render.Zoom;
import jp.koppepan.nekomod.manager.ModuleManager;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Zoom用。ワールドFOVの計算結果を毎フレーム滑らかに差し替える。
 * 26.4版CameraMixin(Camera#calculateFov)の1.18.2相当(GameRenderer#getFov)。
 * changingFov=falseの呼び出し(手の描画用FOV)は対象外にして、手までズームしないようにする。
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {

    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void nekomod$zoomFov(Camera camera, float tickDelta, boolean changingFov,
                                 CallbackInfoReturnable<Double> cir) {
        if (!changingFov) return;
        Module module = ModuleManager.INSTANCE.getModuleByName("Zoom");
        if (module instanceof Zoom zoom) {
            cir.setReturnValue((double) zoom.applyFov(cir.getReturnValue().floatValue()));
        }
    }
}
