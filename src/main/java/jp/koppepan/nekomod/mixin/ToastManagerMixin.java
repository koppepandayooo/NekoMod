package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.features.modules.render.NoRender;
import jp.koppepan.nekomod.manager.ModuleManager;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** NoRender.toast: addToast()自体をキャンセルして表示も音も出さない。 */
@Mixin(ToastManager.class)
public class ToastManagerMixin {

    @Inject(method = "addToast", at = @At("HEAD"), cancellable = true)
    private void nekomod$suppressToast(Toast toast, CallbackInfo ci) {
        NoRender module = (NoRender) ModuleManager.INSTANCE.getModuleByName("NoRender");
        if (module != null && module.isHidingToast()) ci.cancel();
    }
}
