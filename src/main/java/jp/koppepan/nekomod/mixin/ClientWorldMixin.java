package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.features.modules.seichi.BreakTimer;
import net.minecraft.block.BlockState;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 採掘対象ブロックが固体→空気に変わった瞬間をBreakTimerへ知らせる。
 * (即壊しでクライアント側のbreakBlockが完了しないケースを拾うため)
 */
@Mixin(ClientWorld.class)
public class ClientWorldMixin {

    @Inject(method = "setBlockStateWithoutNeighborUpdates(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/BlockState;)V",
            at = @At("HEAD"))
    private void nekomod$onSetBlockState(BlockPos pos, BlockState state, CallbackInfo ci) {
        if (BreakTimer.instance == null || !state.isAir()) return;
        ClientWorld world = (ClientWorld) (Object) this;
        if (!world.getBlockState(pos).isAir()) {
            BreakTimer.instance.onBlockTurnedToAir(pos.toImmutable());
        }
    }
}
