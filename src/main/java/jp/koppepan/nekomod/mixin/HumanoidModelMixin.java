package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.render.PlayerModel;
import jp.koppepan.nekomod.manager.ModuleManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * PlayerModelの頭スケール。対象はTarget設定で決まる(自分判定はAvatarRenderState.id)。
 * ModelPartのスケールは共有モデルに残るため、対象外でも毎フレーム1.0を書き戻す。
 */
@Mixin(HumanoidModel.class)
public class HumanoidModelMixin {

    @Shadow public ModelPart head;

    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
    private void nekomod$scaleHead(HumanoidRenderState state, CallbackInfo ci) {
        float scale = 1.0f;
        Module m = ModuleManager.INSTANCE.getModuleByName("PlayerModel");
        if (m instanceof PlayerModel playerModel && playerModel.isEnabled()
                && state instanceof AvatarRenderState avatarState
                && playerModel.appliesTo(Minecraft.getInstance().player != null
                        && avatarState.id == Minecraft.getInstance().player.getId())) {
            scale = playerModel.headScale.getValue() / 100.0f;
        }
        head.xScale = scale;
        head.yScale = scale;
        head.zScale = scale;
    }
}
