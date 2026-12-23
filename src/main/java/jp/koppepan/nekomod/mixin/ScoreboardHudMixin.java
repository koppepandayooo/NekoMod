package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.client.HudModule;
import jp.koppepan.nekomod.features.modules.hud.Scoreboard;
import jp.koppepan.nekomod.manager.ModuleManager;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.scoreboard.ScoreboardObjective;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Scoreboardモジュール有効時はバニラのサイドバーを止める(自前描画と二重に出ないように)。 */
@Mixin(InGameHud.class)
public class ScoreboardHudMixin {

    @Inject(method = "renderScoreboardSidebar", at = @At("HEAD"), cancellable = true)
    private void nekomod$skipVanillaSidebar(MatrixStack matrices, ScoreboardObjective objective, CallbackInfo ci) {
        Module m = ModuleManager.INSTANCE.getModuleByName("Scoreboard");
        if (m instanceof Scoreboard && m.isEnabled() && HudModule.allowsRender(m)) ci.cancel();
    }
}
