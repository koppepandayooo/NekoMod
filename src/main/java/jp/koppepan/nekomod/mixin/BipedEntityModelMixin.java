package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.util.ScalableModelPart;
import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.render.PlayerModel;
import jp.koppepan.nekomod.manager.ModuleManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * PlayerModelの頭スケールとスニーク姿勢。対象はTarget設定で決まる。
 * 26.4版HumanoidModelMixin(頭スケール)とAvatarRendererMixin(スニーク姿勢)の1.18.2相当。
 * ModelPartのスケールは共有モデルに残るため、対象外でも毎フレーム1.0を書き戻す。
 */
@Mixin(BipedEntityModel.class)
public class BipedEntityModelMixin {

    @Shadow public ModelPart head;
    @Shadow public ModelPart hat;

    @Inject(method = "setAngles(Lnet/minecraft/entity/LivingEntity;FFFFF)V", at = @At("HEAD"))
    private void nekomod$applyPlayerModel(LivingEntity entity, float limbAngle, float limbDistance,
                                          float animationProgress, float headYaw, float headPitch, CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        boolean self = entity == client.player;
        float headScale = 1.0f;

        Module m = ModuleManager.INSTANCE.getModuleByName("PlayerModel");
        if (m instanceof PlayerModel playerModel && playerModel.isEnabled()
                && entity instanceof PlayerEntity && playerModel.appliesTo(self)) {
            headScale = playerModel.headScale.getValue() / 100.0f;
            // 一人称の自分の腕描画にスニーク姿勢が漏れないよう、その場合は姿勢を付けない
            boolean firstPersonSelf = self && client.options.getPerspective().isFirstPerson();
            if (playerModel.sneakPose.getValue() && !firstPersonSelf) {
                ((BipedEntityModel<?>) (Object) this).sneaking = true;
            }
        }

        ((ScalableModelPart) (Object) head).nekomod$setScale(headScale);
        ((ScalableModelPart) (Object) hat).nekomod$setScale(headScale);
    }
}
