package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.client.Interface;
import jp.koppepan.nekomod.manager.ModuleManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Hud.class)
public class InGameHudMixin {

    // Interface.uiAnimation: ホットバーの選択枠(HOTBAR_SELECTION_TEXTURE)描画をリダイレクトし、
    // x座標を選択中スロットへ瞬時にジャンプさせず滑らかに追従させる。renderHotbar()内で
    // drawGuiTexture(pipeline, id, x, y, w, h)は5回呼ばれる(背景/選択枠/オフハンド左/右/
    // 攻撃インジケータ背景の順)が、選択枠はそのうち2回目(ordinal=1)。xから
    // 「selectedSlot分のオフセット」を逆算して除いた基準x(centerX-91-1、ウィンドウ幅変化にも
    // 追従)にアニメーション後のオフセットを足し直す。
    private static float nekomod$animatedSlot = -1f;
    private static long nekomod$lastFrameTime = System.currentTimeMillis();

    @Redirect(method = "extractItemHotbar", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIII)V", ordinal = 1))
    private void nekomod$slideHotbarSelection(GuiGraphicsExtractor context, GuiPipeline pipeline, Identifier texture, int x, int y, int width, int height) {
        Module m = ModuleManager.INSTANCE.getModuleByName("Interface");
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (!(m instanceof Interface iface) || !iface.uiAnimation.getValue() || player == null) {
            context.blitSprite(pipeline, texture, x, y, width, height);
            return;
        }

        int selectedSlot = player.getInventory().getSelectedSlot();
        long now = System.currentTimeMillis();
        float delta = (now - nekomod$lastFrameTime) / 1000f;
        nekomod$lastFrameTime = now;
        if (delta > 0.1f) delta = 0.1f;

        if (nekomod$animatedSlot < 0f) nekomod$animatedSlot = selectedSlot; // 初回は即座に合わせる

        nekomod$animatedSlot += (selectedSlot - nekomod$animatedSlot) * Math.min(1f, 20f * delta);
        if (Math.abs(nekomod$animatedSlot - selectedSlot) < 0.02f) nekomod$animatedSlot = selectedSlot;

        int baseX = x - selectedSlot * 20;
        int animatedX = baseX + Math.round(nekomod$animatedSlot * 20f);
        context.blitSprite(pipeline, texture, animatedX, y, width, height);
    }
}
