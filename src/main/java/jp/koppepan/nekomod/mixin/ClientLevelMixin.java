package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.features.modules.render.NoRender;
import jp.koppepan.nekomod.manager.ModuleManager;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** NoRender.blockBreak: ブロック破壊時と採掘中の破片パーティクルを止める(音は残る)。 */
@Mixin(ClientLevel.class)
public class ClientLevelMixin {

    private static boolean nekomod$isHidingBlockBreak() {
        NoRender module = (NoRender) ModuleManager.INSTANCE.getModuleByName("NoRender");
        return module != null && module.isHidingBlockBreak();
    }

    @Inject(method = "addDestroyBlockEffect", at = @At("HEAD"), cancellable = true)
    private void nekomod$onAddDestroyBlockEffect(BlockPos pos, BlockState state, CallbackInfo ci) {
        if (nekomod$isHidingBlockBreak()) ci.cancel();
    }

    @Inject(method = "addBreakingParticles", at = @At("HEAD"), cancellable = true)
    private void nekomod$onAddBreakingParticles(BlockPos pos, Direction direction, BlockState blockState, CallbackInfo ci) {
        if (nekomod$isHidingBlockBreak()) ci.cancel();
    }
}
