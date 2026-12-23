package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.features.modules.render.NoRender;
import jp.koppepan.nekomod.manager.ModuleManager;
import net.minecraft.client.gui.hud.BossBarHud;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** NoRender.bossbar: ボスバーの描画をまとめてカット。 */
@Mixin(BossBarHud.class)
public class BossBarHudMixin {

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void nekomod$hideBossbar(MatrixStack matrices, CallbackInfo ci) {
        NoRender module = (NoRender) ModuleManager.INSTANCE.getModuleByName("NoRender");
        if (module != null && module.isHidingBossbar()) ci.cancel();
    }
}
