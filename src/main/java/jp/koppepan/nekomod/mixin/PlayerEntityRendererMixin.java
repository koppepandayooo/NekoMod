package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.render.PlayerModel;
import jp.koppepan.nekomod.manager.ModuleManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * PlayerModelの全体スケール。対象はTarget設定で決まる。
 * 26.4版AvatarRendererMixinの1.18.2相当。PlayerEntityRenderer#scale()はモデル描画直前に
 * 呼ばれる全体スケール用のフック(バニラは0.9375倍)なので、その後に倍率を重ねる。
 * 名札・影・当たり判定の見た目は26.4版と違いスケールしない(モデルだけ)。
 */
@Mixin(PlayerEntityRenderer.class)
public class PlayerEntityRendererMixin {

    @Inject(method = "scale(Lnet/minecraft/client/network/AbstractClientPlayerEntity;Lnet/minecraft/client/util/math/MatrixStack;F)V",
            at = @At("RETURN"))
    private void nekomod$applyPlayerModel(AbstractClientPlayerEntity entity, MatrixStack matrices,
                                          float amount, CallbackInfo ci) {
        Module m = ModuleManager.INSTANCE.getModuleByName("PlayerModel");
        if (!(m instanceof PlayerModel playerModel) || !playerModel.isEnabled()) return;
        boolean self = entity == MinecraftClient.getInstance().player;
        if (!playerModel.appliesTo(self)) return;

        float scale = playerModel.skinScale.getValue() / 100.0f;
        if (scale != 1.0f) {
            matrices.scale(scale, scale, scale);
        }
    }
}
