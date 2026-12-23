package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.render.Ambience;
import jp.koppepan.nekomod.features.modules.render.NoRender;
import jp.koppepan.nekomod.manager.ModuleManager;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * NoRender.weather: 降っている雨/雪の描画を止める。
 * Ambience: 降水量/種類の判定はWorldRenderer#renderWeather内で行われるので、
 * getRainGradient / Biome#getPrecipitation / getTopY の呼び出しをここで
 * リダイレクトして見た目だけ差し替える。クライアント専用クラスなので、
 * 実際の天候ロジックには影響しない。
 */
@Mixin(WorldRenderer.class)
public class WeatherRenderingMixin {

    private static Ambience ambienceModule() {
        Module m = ModuleManager.INSTANCE.getModuleByName("Ambience");
        return (m instanceof Ambience) ? (Ambience) m : null;
    }

    // Ambienceが有効な間はそちらの演出を優先し、NoRender.weatherで消させない。
    @Inject(method = "renderWeather", at = @At("HEAD"), cancellable = true)
    private void nekomod$hideWeather(LightmapTextureManager manager, float tickDelta,
                                     double cameraX, double cameraY, double cameraZ, CallbackInfo ci) {
        Ambience ambience = ambienceModule();
        if (ambience != null && ambience.isWeatherOverrideEnabled()) return;

        Module m = ModuleManager.INSTANCE.getModuleByName("NoRender");
        if (m instanceof NoRender noRender && noRender.isHidingWeather()) ci.cancel();
    }

    @Redirect(method = "renderWeather", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/world/ClientWorld;getRainGradient(F)F"))
    private float nekomod$rainGradient(ClientWorld world, float tickDelta) {
        Ambience ambience = ambienceModule();
        return (ambience != null && ambience.isWeatherOverrideEnabled()) ? ambience.intensity() : world.getRainGradient(tickDelta);
    }

    @Redirect(method = "renderWeather", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/biome/Biome;getPrecipitation()Lnet/minecraft/world/biome/Biome$Precipitation;"))
    private Biome.Precipitation nekomod$precipitation(Biome biome) {
        Ambience ambience = ambienceModule();
        if (ambience != null && ambience.isWeatherOverrideEnabled()) {
            return ambience.isSnowMode() ? Biome.Precipitation.SNOW : Biome.Precipitation.RAIN;
        }
        return biome.getPrecipitation();
    }

    // 実際に雨か雪かは気温チェック(doesNotSnow)で決まるので、こちらも合わせる。
    @Redirect(method = "renderWeather", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/biome/Biome;doesNotSnow(Lnet/minecraft/util/math/BlockPos;)Z"))
    private boolean nekomod$doesNotSnow(Biome biome, BlockPos pos) {
        Ambience ambience = ambienceModule();
        if (ambience != null && ambience.isWeatherOverrideEnabled()) {
            return !ambience.isSnowMode();
        }
        return biome.doesNotSnow(pos);
    }

    // 屋根の下でも降らせるため、頭上に遮るブロックがある列だけtopYをカメラの高さまで下げる。
    // (単純に最大高度を返すと開始Y=終了Yに潰れて何も描画されなくなる)
    @Redirect(method = "renderWeather", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;getTopY(Lnet/minecraft/world/Heightmap$Type;II)I"))
    private int nekomod$topY(World world, Heightmap.Type type, int x, int z,
                             LightmapTextureManager manager, float tickDelta,
                             double cameraX, double cameraY, double cameraZ) {
        int topY = world.getTopY(type, x, z);
        Ambience ambience = ambienceModule();
        if (ambience != null && ambience.isWeatherOverrideEnabled()) {
            return Math.min(topY, MathHelper.floor(cameraY));
        }
        return topY;
    }
}
