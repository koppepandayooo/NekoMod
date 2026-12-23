package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.features.modules.render.NoRender;
import jp.koppepan.nekomod.manager.ModuleManager;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.environment.AtmosphericFogEnvironment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * NoRender.fog: 霧の開始・終了位置を視界のずっと奥に追いやって実質見えなくする。
 * 一般的な環境霧(AtmosphericFogEnvironment)のみ対象(溶岩/水中/粉雪等は対象外)。
 */
@Mixin(AtmosphericFogEnvironment.class)
public class AtmosphericFogEnvironmentMixin {

    @Inject(method = "setupFog", at = @At("TAIL"))
    private void nekomod$hideFog(FogData fogData, Camera camera, ClientLevel level, float viewDistance,
                                  DeltaTracker deltaTracker, CallbackInfo ci) {
        NoRender module = (NoRender) ModuleManager.INSTANCE.getModuleByName("NoRender");
        if (module != null && module.isHidingFog()) {
            fogData.renderDistanceStart = viewDistance * 4.0f;
            fogData.renderDistanceEnd = viewDistance * 4.2f;
            fogData.environmentalStart = viewDistance * 4.0f;
            fogData.environmentalEnd = viewDistance * 4.2f;
        }
    }
}
