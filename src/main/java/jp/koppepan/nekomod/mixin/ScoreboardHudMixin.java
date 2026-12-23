package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.client.HudModule;
import jp.koppepan.nekomod.features.modules.hud.Scoreboard;
import jp.koppepan.nekomod.manager.ModuleManager;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Scoreboardモジュール有効時はバニラのサイドバーを止める(自前描画と二重に出ないように)。 */
@Mixin(Hud.class)
public class ScoreboardHudMixin {

    @Inject(method = "extractScoreboardSidebar", at = @At("HEAD"), cancellable = true)
    private void nekomod$skipVanillaSidebar(GuiGraphicsExtractor context, CallbackInfo ci) {
        Module m = ModuleManager.INSTANCE.getModuleByName("Scoreboard");
        if (m instanceof Scoreboard && m.isEnabled() && HudModule.allowsRender(m)) ci.cancel();
    }
}
