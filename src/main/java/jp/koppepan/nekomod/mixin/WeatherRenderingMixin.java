package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.render.Ambience;
import jp.koppepan.nekomod.features.modules.render.NoRender;
import jp.koppepan.nekomod.manager.ModuleManager;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * NoRender.weather: 降っている雨/雪の描画を止める。
 * Ambience: 降水量/種類の判定はこのクラス内で行われるので、getRainLevel /
 * getPrecipitationAt の呼び出しをここでリダイレクトして見た目だけ差し替える。
 * クライアント専用クラスなので、実際の天候ロジックには影響しない。
 */
@Mixin(WeatherEffectRenderer.class)
public class WeatherRenderingMixin {

    private static Ambience ambienceModule() {
        Module m = ModuleManager.INSTANCE.getModuleByName("Ambience");
        return (m instanceof Ambience) ? (Ambience) m : null;
    }

    // Ambienceが有効な間はそちらの演出を優先し、NoRender.weatherで消させない。
    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void nekomod$hideWeather(ClientLevel level, float tickDelta, Vec3 pos, WeatherRenderState state, CallbackInfo ci) {
        Ambience ambience = ambienceModule();
        if (ambience != null && ambience.isWeatherOverrideEnabled()) return;

        Module m = ModuleManager.INSTANCE.getModuleByName("NoRender");
        if (m instanceof NoRender noRender && noRender.isHidingWeather()) ci.cancel();
    }

    @Redirect(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;getRainLevel(F)F"))
    private float nekomod$rainLevel(ClientLevel world, float tickDelta) {
        Ambience ambience = ambienceModule();
        return (ambience != null && ambience.isWeatherOverrideEnabled()) ? ambience.intensity() : world.getRainLevel(tickDelta);
    }

    @Redirect(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;getPrecipitationAt(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/biome/Biome$Precipitation;"))
    private Biome.Precipitation nekomod$precipitation(ClientLevel world, BlockPos pos) {
        Ambience ambience = ambienceModule();
        if (ambience != null && ambience.isWeatherOverrideEnabled()) {
            return ambience.isSnowMode() ? Biome.Precipitation.SNOW : Biome.Precipitation.RAIN;
        }
        return world.getPrecipitationAt(pos);
    }

    // 屋根の下でも降らせるため、頭上に遮るブロックがある列だけtopYをカメラの高さまで下げる。
    // (単純に最大高度を返すと開始Y=終了Yに潰れて何も描画されなくなる)
    @Redirect(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;getHeight(Lnet/minecraft/world/level/levelgen/Heightmap$Types;II)I"))
    private int nekomod$topY(ClientLevel world, Heightmap.Types type, int x, int z,
                             ClientLevel enclosingWorld, float tickDelta, Vec3 pos, WeatherRenderState state) {
        int topY = world.getHeight(type, x, z);
        Ambience ambience = ambienceModule();
        if (ambience != null && ambience.isWeatherOverrideEnabled()) {
            return Math.min(topY, Mth.floor(pos.y));
        }
        return topY;
    }
}
