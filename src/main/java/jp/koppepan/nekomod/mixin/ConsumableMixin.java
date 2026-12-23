package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.features.modules.render.NoRender;
import jp.koppepan.nekomod.manager.ModuleManager;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Consumable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** NoRender.eating: 食べる/飲むときに散るパーティクルだけ止める(音やモーションは残る)。 */
@Mixin(Consumable.class)
public class ConsumableMixin {

    @Redirect(
            method = "emitParticlesAndSounds",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;spawnItemParticles(Lnet/minecraft/world/item/ItemStack;I)V")
    )
    private void nekomod$redirectSpawnConsumptionParticles(LivingEntity entity, ItemStack stack, int count) {
        NoRender module = (NoRender) ModuleManager.INSTANCE.getModuleByName("NoRender");
        if (module != null && module.isHidingEating()) return;
        entity.spawnItemParticles(stack, count);
    }
}
