package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.client.Interface;
import jp.koppepan.nekomod.manager.ModuleManager;
import net.minecraft.client.GameNarrator;
import net.minecraft.client.NarratorStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * InterfaceのdisableNarratorがONの間、ナレーターの発話そのものを止める。
 * 設定値をOFFへ戻すだけ(Interface#onTick)だと、Ctrl+Bを押した瞬間に
 * updateNarratorStatusが「ナレーター: すべて」等を読み上げてしまうため、
 * 発話の入口でも止める。26.3以降、発話はnarrateMessageへ集約されている
 * (旧sayChat/sayNowはsayChatQueued/saySystemNow等へ改名済み)。
 */
@Mixin(GameNarrator.class)
public class GameNarratorMixin {

    @Unique
    private static boolean nekomod$narratorDisabled() {
        Module module = ModuleManager.INSTANCE.getModuleByName("Interface");
        return module instanceof Interface iface && iface.disableNarrator.getValue();
    }

    @Inject(method = "updateNarratorStatus", at = @At("HEAD"), cancellable = true)
    private void nekomod$blockStatusAnnouncement(NarratorStatus status, CallbackInfo ci) {
        if (nekomod$narratorDisabled()) ci.cancel();
    }

    @Inject(method = "narrateMessage", at = @At("HEAD"), cancellable = true)
    private void nekomod$blockNarration(String message, boolean interrupt, CallbackInfo ci) {
        if (nekomod$narratorDisabled()) ci.cancel();
    }
}
