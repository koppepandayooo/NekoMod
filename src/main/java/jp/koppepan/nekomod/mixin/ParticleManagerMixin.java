package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.features.modules.render.NoRender;
import jp.koppepan.nekomod.manager.ModuleManager;
import net.minecraft.block.BlockState;
import net.minecraft.client.particle.ParticleManager;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * NoRender.blockBreak: ブロック破壊時と採掘中の破片パーティクルを止める(音は残る)。
 * 26.4版ClientLevelMixinの1.18.2相当(破片生成はParticleManager側にある)。
 */
@Mixin(ParticleManager.class)
public class ParticleManagerMixin {

    private static boolean nekomod$isHidingBlockBreak() {
        NoRender module = (NoRender) ModuleManager.INSTANCE.getModuleByName("NoRender");
        return module != null && module.isHidingBlockBreak();
    }

    @Inject(method = "addBlockBreakParticles", at = @At("HEAD"), cancellable = true)
    private void nekomod$onAddBlockBreakParticles(BlockPos pos, BlockState state, CallbackInfo ci) {
        if (nekomod$isHidingBlockBreak()) ci.cancel();
    }

    @Inject(method = "addBlockBreakingParticles", at = @At("HEAD"), cancellable = true)
    private void nekomod$onAddBlockBreakingParticles(BlockPos pos, Direction direction, CallbackInfo ci) {
        if (nekomod$isHidingBlockBreak()) ci.cancel();
    }
}
