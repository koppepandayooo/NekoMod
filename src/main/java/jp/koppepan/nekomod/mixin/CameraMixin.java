package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.render.Zoom;
import jp.koppepan.nekomod.manager.ModuleManager;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Zoom用。ワールドFOVの計算結果を毎フレーム滑らかに差し替える(HUD FOVは対象外)。 */
@Mixin(Camera.class)
public abstract class CameraMixin {

    @Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
    private void nekomod$zoomFov(float partialTicks, CallbackInfoReturnable<Float> cir) {
        Module module = ModuleManager.INSTANCE.getModuleByName("Zoom");
        if (module instanceof Zoom zoom) {
            cir.setReturnValue(zoom.applyFov(cir.getReturnValue()));
        }
    }
}
