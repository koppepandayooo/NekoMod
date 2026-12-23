package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.features.modules.render.NoRender;
import jp.koppepan.nekomod.manager.ModuleManager;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** NoRender.potionParticles: 状態異常中に体から出る渦巻きパーティクルだけ止める(効果自体は残る)。 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {

    @Redirect(method = "tickEffects", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"))
    private void nekomod$redirectPotionSwirlParticle(Level level, ParticleOptions options,
                                                      double x, double y, double z, double vx, double vy, double vz) {
        NoRender module = (NoRender) ModuleManager.INSTANCE.getModuleByName("NoRender");
        if (module != null && module.isHidingPotionParticles()) return;
        level.addParticle(options, x, y, z, vx, vy, vz);
    }
}
