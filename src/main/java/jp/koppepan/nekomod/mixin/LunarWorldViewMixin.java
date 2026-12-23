package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.render.Ambience;
import jp.koppepan.nekomod.manager.ModuleManager;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.LunarWorldView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Ambienceの時刻固定(空の角度)。getSkyAngleはWorldではなく
 * LunarWorldViewインターフェースのdefaultメソッドで、内部時刻を直接読むため
 * ClientWorldTimeMixin(getTimeOfDay)だけでは空が変わらない。こちらも差し替える。
 */
@Mixin(LunarWorldView.class)
public interface LunarWorldViewMixin {

    @Inject(method = "getSkyAngle", at = @At("RETURN"), cancellable = true)
    default void nekomod$overrideSkyAngle(float tickDelta, CallbackInfoReturnable<Float> cir) {
        if (!((Object) this instanceof ClientWorld)) return;
        Module m = ModuleManager.INSTANCE.getModuleByName("Ambience");
        if (!(m instanceof Ambience ambience) || !ambience.isTimeOverrideEnabled()) return;

        float f = (float) MathHelper.fractionalPart((ambience.getTimeTicks() + tickDelta) / 24000.0 - 0.25);
        float g = 0.5f - MathHelper.cos(f * (float) Math.PI) / 2.0f;
        cir.setReturnValue((f * 2.0f + g) / 3.0f);
    }
}
