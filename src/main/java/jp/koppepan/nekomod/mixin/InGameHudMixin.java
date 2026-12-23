package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.client.Chat;
import jp.koppepan.nekomod.features.modules.client.Interface;
import jp.koppepan.nekomod.manager.ModuleManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.MessageType;
import net.minecraft.text.LiteralText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.UUID;

@Mixin(InGameHud.class)
public class InGameHudMixin {

    // Interface.uiAnimation: ホットバーの選択枠(WIDGETS_TEXTURE内、u=0,v=22の24x22矩形)描画を
    // リダイレクトし、x座標を選択中スロットへ瞬時にジャンプさせず滑らかに追従させる。
    // renderHotbar()内でdrawTexture(matrices,x,y,u,v,w,h)は4回呼ばれる(背景/選択枠/オフハンド左/右
    // の順)が、選択枠はそのうち2回目(ordinal=1)。xから「selectedSlot分のオフセット」を逆算して
    // 除いた基準x(centerX-91-1、ウィンドウ幅変化にも追従)にアニメーション後のオフセットを
    // 足し直す。
    private static float nekomod$animatedSlot = -1f;
    private static long nekomod$lastFrameTime = System.currentTimeMillis();

    @Redirect(method = "renderHotbar", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/hud/InGameHud;drawTexture(Lnet/minecraft/client/util/math/MatrixStack;IIIIII)V", ordinal = 1))
    private void nekomod$slideHotbarSelection(InGameHud instance, MatrixStack matrices, int x, int y, int u, int v, int width, int height) {
        Module m = ModuleManager.INSTANCE.getModuleByName("Interface");
        MinecraftClient client = MinecraftClient.getInstance();
        PlayerEntity player = client.player;
        if (!(m instanceof Interface iface) || !iface.uiAnimation.getValue() || player == null) {
            instance.drawTexture(matrices, x, y, u, v, width, height);
            return;
        }

        int selectedSlot = player.getInventory().selectedSlot;
        long now = System.currentTimeMillis();
        float delta = (now - nekomod$lastFrameTime) / 1000f;
        nekomod$lastFrameTime = now;
        if (delta > 0.1f) delta = 0.1f;

        if (nekomod$animatedSlot < 0f) nekomod$animatedSlot = selectedSlot; // 初回は即座に合わせる

        nekomod$animatedSlot += (selectedSlot - nekomod$animatedSlot) * Math.min(1f, 20f * delta);
        if (Math.abs(nekomod$animatedSlot - selectedSlot) < 0.02f) nekomod$animatedSlot = selectedSlot;

        int baseX = x - selectedSlot * 20;
        int animatedX = baseX + Math.round(nekomod$animatedSlot * 20f);
        instance.drawTexture(matrices, animatedX, y, u, v, width, height);
    }

    // Chat.timestamps: プレイヤーの発言(MessageType.CHAT)の先頭に<HH:mm>をグレーで付ける。
    // 発言の種類が分かるのはこの入り口だけなので(ChatHud#addMessageに届いた時点では種類の情報が無い)、
    // ここで付け直して呼び直す。26.4版ではChatHudMixin側にあった処理。
    @Unique
    private boolean nekomod$addingTimestamp = false;

    @Inject(method = "addChatMessage", at = @At("HEAD"), cancellable = true)
    private void nekomod$addTimestamp(MessageType type, Text message, UUID sender, CallbackInfo ci) {
        if (nekomod$addingTimestamp || type != MessageType.CHAT) return;
        Module m = ModuleManager.INSTANCE.getModuleByName("Chat");
        if (!(m instanceof Chat chat) || !chat.isTimestampsEnabled()) return;
        ci.cancel();
        java.time.LocalTime now = java.time.LocalTime.now();
        Text stamped = new LiteralText("")
                .append(new LiteralText(String.format("<%02d:%02d> ", now.getHour(), now.getMinute())).formatted(Formatting.GRAY))
                .append(message);
        nekomod$addingTimestamp = true;
        try {
            ((InGameHud) (Object) this).addChatMessage(type, stamped, sender);
        } finally {
            nekomod$addingTimestamp = false;
        }
    }
}
