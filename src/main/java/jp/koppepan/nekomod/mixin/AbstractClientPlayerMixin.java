package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.render.Cape;
import jp.koppepan.nekomod.features.modules.render.SkinChanger;
import jp.koppepan.nekomod.manager.ModuleManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** SkinChanger: 自分のプレイヤーのスキンだけを差し替える(体・インベントリ・PlayerViewer共通)。 */
@Mixin(AbstractClientPlayer.class)
public class AbstractClientPlayerMixin {

    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
    private void nekomod$applySkinChanger(CallbackInfoReturnable<PlayerSkin> cir) {
        if ((Object) this != Minecraft.getInstance().player) return;
        Module m = ModuleManager.INSTANCE.getModuleByName("SkinChanger");
        if (m instanceof SkinChanger skinChanger && skinChanger.isEnabled()) {
            cir.setReturnValue(skinChanger.applyTo(cir.getReturnValue()));
        }
        Module c = ModuleManager.INSTANCE.getModuleByName("Cape");
        if (c instanceof Cape cape && cape.isEnabled()) {
            cir.setReturnValue(cape.applyTo(cir.getReturnValue()));
        }
    }
}
