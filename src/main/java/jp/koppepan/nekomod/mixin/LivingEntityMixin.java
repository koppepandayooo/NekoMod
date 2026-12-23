package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.features.modules.render.NoRender;
import jp.koppepan.nekomod.manager.ModuleManager;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * NoRender.potionParticles: 状態異常中に体から出る渦巻きパーティクルだけ止める(効果自体は残る)。
 * NoRender.eating: 食べる/飲むときに散るパーティクルだけ止める(音やモーションは残る)。
 * 26.4版では後者はConsumableMixinだったが、1.18.2では生成元がLivingEntity側にあるためここへ統合した。
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {

    @Redirect(method = "tickStatusEffects", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;addParticle(Lnet/minecraft/particle/ParticleEffect;DDDDDD)V"))
    private void nekomod$redirectPotionSwirlParticle(World world, ParticleEffect options,
                                                     double x, double y, double z, double vx, double vy, double vz) {
        NoRender module = (NoRender) ModuleManager.INSTANCE.getModuleByName("NoRender");
        if (module != null && module.isHidingPotionParticles()) return;
        world.addParticle(options, x, y, z, vx, vy, vz);
    }

    // spawnItemParticlesは防具破損時のパーティクルとも共用なので、食べる/飲む側の
    // 呼び出し(spawnConsumptionEffects内)だけを止める。
    @Invoker("spawnItemParticles")
    public abstract void nekomod$invokeSpawnItemParticles(ItemStack stack, int count);

    @Redirect(method = "spawnConsumptionEffects",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/LivingEntity;spawnItemParticles(Lnet/minecraft/item/ItemStack;I)V"))
    private void nekomod$hideConsumptionParticles(LivingEntity instance, ItemStack stack, int count) {
        NoRender module = (NoRender) ModuleManager.INSTANCE.getModuleByName("NoRender");
        if (module != null && module.isHidingEating()) return;
        nekomod$invokeSpawnItemParticles(stack, count);
    }
}
