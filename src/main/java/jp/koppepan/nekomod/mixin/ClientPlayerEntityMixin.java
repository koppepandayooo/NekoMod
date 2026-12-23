package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.features.modules.seichi.InvMove;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** InvMove: 移動入力が読まれる直前に物理キー状態を反映する。 */
@Mixin(ClientPlayerEntity.class)
public class ClientPlayerEntityMixin {

    @Inject(method = "tickMovement", at = @At("HEAD"))
    private void nekomod$onTickMovement(CallbackInfo ci) {
        if (InvMove.instance != null) InvMove.instance.updateKeys();
    }
}
