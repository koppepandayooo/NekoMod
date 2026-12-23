package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.render.PlayerModel;
import jp.koppepan.nekomod.manager.ModuleManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** PlayerModelの全体スケールとスニーク姿勢。対象はTarget設定で決まる。 */
@Mixin(AvatarRenderer.class)
public class AvatarRendererMixin {

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V", at = @At("TAIL"))
    private void nekomod$applyPlayerModel(Avatar entity, AvatarRenderState state, float tickDelta, CallbackInfo ci) {
        Module m = ModuleManager.INSTANCE.getModuleByName("PlayerModel");
        if (!(m instanceof PlayerModel playerModel) || !playerModel.isEnabled()) return;
        boolean self = Minecraft.getInstance().player != null
                && entity.getId() == Minecraft.getInstance().player.getId();
        if (!playerModel.appliesTo(self)) return;

        float scale = playerModel.skinScale.getValue() / 100.0F;
        if (scale != 1.0F) {
            state.scale *= scale;
            state.boundingBoxWidth *= scale;
            state.boundingBoxHeight *= scale;
            state.eyeHeight *= scale;
            if (state.nameTagAttachment != null) state.nameTagAttachment = state.nameTagAttachment.scale(scale);
        }
        if (playerModel.sneakPose.getValue()) {
            state.isCrouching = true;
        }
    }
}
