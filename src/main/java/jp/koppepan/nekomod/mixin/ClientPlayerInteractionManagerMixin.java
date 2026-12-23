package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.features.modules.seichi.AutoSwitch;
import jp.koppepan.nekomod.features.modules.seichi.BreakTimer;
import jp.koppepan.nekomod.features.modules.seichi.InvMove;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientPlayerInteractionManager.class)
public class ClientPlayerInteractionManagerMixin {

    @Inject(method = "attackBlock", at = @At("HEAD"))
    private void nekomod$onAttackBlock(BlockPos pos, Direction direction, CallbackInfoReturnable<Boolean> cir) {
        if (AutoSwitch.instance != null) AutoSwitch.instance.onAttackBlock(pos);
        if (BreakTimer.instance != null) BreakTimer.instance.onTargetPos(pos.toImmutable());
    }

    @Inject(method = "updateBlockBreakingProgress", at = @At("HEAD"))
    private void nekomod$onUpdateBreaking(BlockPos pos, Direction direction, CallbackInfoReturnable<Boolean> cir) {
        if (BreakTimer.instance != null) BreakTimer.instance.onTargetPos(pos.toImmutable());
    }

    @Inject(method = "breakBlock", at = @At("RETURN"))
    private void nekomod$onBreakBlock(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValue() && BreakTimer.instance != null) BreakTimer.instance.onBlockBroken();
    }

    @Inject(method = "attackEntity", at = @At("HEAD"))
    private void nekomod$onAttackEntity(PlayerEntity player, Entity target, CallbackInfo ci) {
        if (AutoSwitch.instance != null) AutoSwitch.instance.onAttackEntity(target);
    }
}
