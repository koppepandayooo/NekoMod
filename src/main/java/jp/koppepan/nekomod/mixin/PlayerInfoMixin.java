package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.render.SkinChanger;
import jp.koppepan.nekomod.manager.ModuleManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** SkinChanger: Tab一覧で自分の顔も差し替える。 */
@Mixin(PlayerInfo.class)
public class PlayerInfoMixin {

    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
    private void nekomod$applySkinChanger(CallbackInfoReturnable<PlayerSkin> cir) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        PlayerInfo self = (PlayerInfo) (Object) this;
        if (!self.getProfile().id().equals(mc.player.getUUID())) return;
        Module m = ModuleManager.INSTANCE.getModuleByName("SkinChanger");
        if (m instanceof SkinChanger skinChanger && skinChanger.isEnabled()) {
            cir.setReturnValue(skinChanger.applyTo(cir.getReturnValue()));
        }
    }
}
