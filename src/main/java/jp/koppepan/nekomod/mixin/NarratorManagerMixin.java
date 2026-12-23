package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.client.Interface;
import jp.koppepan.nekomod.manager.ModuleManager;
import net.minecraft.client.util.NarratorManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * InterfaceのdisableNarratorがONの間、ナレーターの発話そのものを止める。
 * 設定値をOFFへ戻すだけ(Interface#onTick)だと、Ctrl+Bで再有効化されて
 * 読み上げられてしまうため、isActive()と発話の入口でも止める。
 * 26.4版GameNarratorMixinの1.18.2相当。
 */
@Mixin(NarratorManager.class)
public class NarratorManagerMixin {

    @Unique
    private static boolean nekomod$narratorDisabled() {
        Module module = ModuleManager.INSTANCE.getModuleByName("Interface");
        return module instanceof Interface iface && iface.disableNarrator.getValue();
    }

    // Ctrl+Bの分岐はisActive()を見ているので、falseを返せば再有効化ごと止まる。
    @Inject(method = "isActive", at = @At("RETURN"), cancellable = true)
    private void nekomod$blockWhenDisabled(CallbackInfoReturnable<Boolean> cir) {
        if (nekomod$narratorDisabled()) cir.setReturnValue(false);
    }

    @Inject(method = "narrate(Ljava/lang/String;)V", at = @At("HEAD"), cancellable = true)
    private void nekomod$blockNarration(String message, CallbackInfo ci) {
        if (nekomod$narratorDisabled()) ci.cancel();
    }
}
