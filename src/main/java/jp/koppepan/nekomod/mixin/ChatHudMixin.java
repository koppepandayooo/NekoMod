package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.client.Chat;
import jp.koppepan.nekomod.manager.ModuleManager;
import jp.koppepan.nekomod.manager.NotificationManager;
import net.minecraft.ChatFormatting;
import net.minecraft.client.multiplayer.chat.GuiMessageSource;
import net.minecraft.network.chat.MessageSignature;
import jp.koppepan.nekomod.util.ChatHudExt;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * チャット欄に出すMod通知(NotificationManager)を単一行に保つためのMixin。
 * 旧通知行の削除(nekomod$removeMostRecentByContent、ChatHudExt経由)と、
 * 通知行の色を毎フレーム最新のアクセント色へ追従させる処理だけを持つ。
 */
@Mixin(ChatComponent.class)
public abstract class ChatHudMixin implements ChatHudExt {

    @Shadow @Final private List<GuiMessage> allMessages;
    @Shadow @Final private List<GuiMessage.Line> trimmedMessages;
    // スクロール量(0=最下部)。上へスクロール中は新着アニメーションを出さない判定に使う。
    @Shadow private int chatScrollbarPos;

    // --- 新着アニメーション(Chat.animation) ---
    // メッセージ追加時に1行分だけ下へずらしておき、描画のたびに0へ指数減衰させることで、
    // チャット全体が下から滑らかに押し上がって見える。連続投稿でも最大3行分までしか溜めない。
    private float nekomod$chatAnimOffset = 0f;
    private long nekomod$chatAnimLastTime = System.currentTimeMillis();
    private boolean nekomod$chatAnimPushed = false;

    private float nekomod$chatLineHeight() {
        // バニラの1行の高さ: フォント高さ9にchatLineSpacingの余白を足したもの。
        double spacing = Minecraft.getInstance().options.chatLineSpacing().get();
        return (float) (9.0 * (1.0 + spacing));
    }

    @Override
    public void nekomod$removeMostRecentByContent(Component content) {
        if (content == null) return;
        // 履歴の先頭(=最新)から末尾へ走査して、contentが参照一致する行を最初の1つだけ消す。
        // 以前は先頭行(messages[0])しか確認していなかったため、Mod通知を出した後に他人の
        // チャットが1行でも挟まると旧通知がmessages[1]以降へ押し下げられ、先頭一致に失敗して
        // 削除が空振り→「Watermark ON」「Watermark OFF」が2行並ぶ不具合があった。Mod通知は常に
        // 1行しか残さない運用なので、走査してもヒットは高々1つで、そのまま抜ける。
        for (int i = 0; i < allMessages.size(); i++) {
            if (allMessages.get(i).content() == content) {
                allMessages.remove(i);
                nekomod$removeVisibleGroup(i);
                return;
            }
        }
    }

    /**
     * visibleMessagesからgroupIndex番目のメッセージのピース群を取り除く。
     * 折り返しピースはメッセージごとにaddFirstで積まれ、各グループの先頭ピースだけ
     * endOfEntry=true(バニラのaddVisibleMessageでi==size-1のピースが最後にaddFirstされるため)。
     * つまりリストは [true, false, ..., true, false, ...] という並びで、trueが出るたびに
     * 次のメッセージのグループが始まる。古いメッセージのピースが末尾から間引かれていても
     * (removeLastによるトリミング)、グループの先頭ピースから消えることはないので
     * この対応関係は崩れない。
     */
    private void nekomod$removeVisibleGroup(int groupIndex) {
        int seen = -1;
        for (int i = 0; i < trimmedMessages.size(); i++) {
            if (trimmedMessages.get(i).endOfEntry()) {
                seen++;
                if (seen == groupIndex) {
                    trimmedMessages.remove(i);
                    while (i < trimmedMessages.size() && !trimmedMessages.get(i).endOfEntry()) {
                        trimmedMessages.remove(i);
                    }
                    return;
                }
            }
        }
    }

    // sendChatNotification()で送った自分の通知行の色を毎フレーム最新の色で作り直す。以前は色が
    // 変わるたびに新しい行を送り直していたが、これだと直前の行がまだ画面内にある場合に通知が
    // 一番上へ跳ね直る(scrollがリセットされたように見える)ため、addedTime・tag・履歴上の
    // 位置はそのままに、行の中身(FormattedCharSequence)だけを差し替える方式にしてある。
    private int nekomod$lastAppliedColor = Integer.MIN_VALUE;
    private String nekomod$lastAppliedText;

    private void nekomod$refreshOwnNotificationColor() {
        String text = NotificationManager.currentChatMessageText();
        if (text == null) return;

        int liveColor = NotificationManager.accentRgb();
        if (text.equals(nekomod$lastAppliedText) && liveColor == nekomod$lastAppliedColor) return;

        Component tracked = NotificationManager.currentNotificationContent();
        if (tracked == null) return;

        for (int i = 0; i < allMessages.size(); i++) {
            GuiMessage msg = allMessages.get(i);
            if (msg.content() != tracked) continue;

            Component newContent = NotificationManager.buildPrefixedMessage(text, liveColor);
            // 左端のインジケーターバー(tag.indicatorColor())も本文と同じ色にする。GuiMessageTagは
            // recordなので直接変更できず、logTag/icon/textは元のまま色だけ差し替えた新しいtagを作る
            // (VFP等がtagをnullにしている場合はnullのまま)。
            GuiMessageTag oldTag = msg.tag();
            GuiMessageTag newTag = oldTag != null
                    ? new GuiMessageTag(liveColor, oldTag.icon(), oldTag.text(), oldTag.logTag())
                    : null;
            GuiMessage newMsg = new GuiMessage(msg.addedTime(), newContent, msg.signature(), msg.source(), newTag);
            allMessages.set(i, newMsg);
            // 中身を差し替えたら、追跡対象の参照もこの新しいComponentに更新しておく
            // (更新しないと次回以降このメソッド自身も次回のsendChatNotification()の削除判定も
            // 古い参照のままヒットしなくなる)。
            NotificationManager.setCurrentNotificationContent(newContent);

            Minecraft mc = Minecraft.getInstance();
            double scale = mc.options.chatScale().get();
            int maxWidth = Mth.floor(ChatComponent.getWidth(mc.options.chatWidth().get()) / scale);
            List<FormattedCharSequence> freshLines = newMsg.splitLines(mc.font, maxWidth);

            // trimmedMessagesは折り返しピースごとに addFirst で積まれているため、同じメッセージ内の
            // 並び順はfreshLines(先頭行→末尾行)と前後逆になっている(末尾行が先にaddFirstされ、
            // より前(=画面下寄り)に来るため)。件数が一致する時だけ、逆順に対応付けて差し替える。
            int firstIndex = -1;
            int count = 0;
            for (int j = 0; j < trimmedMessages.size(); j++) {
                if (trimmedMessages.get(j).parent() == msg) {
                    if (firstIndex < 0) firstIndex = j;
                    count++;
                }
            }
            if (firstIndex >= 0 && count == freshLines.size()) {
                for (int k = 0; k < count; k++) {
                    GuiMessage.Line old = trimmedMessages.get(firstIndex + k);
                    trimmedMessages.set(firstIndex + k, new GuiMessage.Line(newMsg, freshLines.get(count - 1 - k), old.endOfEntry()));
                }
            }
            break;
        }

        nekomod$lastAppliedText = text;
        nekomod$lastAppliedColor = liveColor;
    }

    private static Chat nekomod$chat() {
        Module m = ModuleManager.INSTANCE.getModuleByName("Chat");
        return m instanceof Chat ? (Chat) m : null;
    }

    // タイムスタンプ(Chat.timestamps): プレイヤーの発言の先頭に<HH:mm>をグレーで付ける
    @ModifyVariable(method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/multiplayer/chat/GuiMessageSource;Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private Component nekomod$addTimestamp(Component value, Component message, MessageSignature signature,
                                           GuiMessageSource source, GuiMessageTag tag) {
        Chat c = nekomod$chat();
        if (c == null || !c.isTimestampsEnabled() || source != GuiMessageSource.PLAYER) return message;
        java.time.LocalTime now = java.time.LocalTime.now();
        String prefix = String.format("<%02d:%02d> ", now.getHour(), now.getMinute());
        return Component.literal("")
                .append(Component.literal(prefix).withStyle(ChatFormatting.GRAY))
                .append(message);
    }

    // 履歴上限の撤廃(Chat.infiniteHistory): バニラは100件で間引くので、その100を無制限にする
    @ModifyConstant(method = "addMessageToQueue(Lnet/minecraft/client/multiplayer/chat/GuiMessage;)V", constant = @Constant(intValue = 100))
    private int nekomod$messageHistoryCap(int original) {
        Chat c = nekomod$chat();
        return c != null && c.isInfiniteEnabled() ? Integer.MAX_VALUE : original;
    }

    @ModifyConstant(method = "addMessageToDisplayQueue", constant = @Constant(intValue = 100))
    private int nekomod$visibleHistoryCap(int original) {
        Chat c = nekomod$chat();
        return c != null && c.isInfiniteEnabled() ? Integer.MAX_VALUE : original;
    }

    // 新着アニメーションの開始: 追加のたびに1行分ずらす(スクロール中は表示位置を保つため出さない)。
    @Inject(method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/multiplayer/chat/GuiMessageSource;Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V", at = @At("HEAD"))
    private void nekomod$onAddMessage(Component message, MessageSignature signature,
                                      GuiMessageSource source, GuiMessageTag tag, CallbackInfo ci) {
        Chat c = nekomod$chat();
        if (c == null || !c.isAnimationEnabled() || chatScrollbarPos != 0) return;
        float line = nekomod$chatLineHeight();
        nekomod$chatAnimOffset = Math.min(nekomod$chatAnimOffset + line, line * 3f);
    }

    // 26.4ではマウス位置の引数が消えた(残るintはticks)
    @Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;ILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V", at = @At("HEAD"))
    private void nekomod$onRenderHead(GuiGraphicsExtractor context, Font textRenderer, int ticks,
                                      ChatComponent.DisplayMode displayMode, boolean focused, CallbackInfo ci) {
        nekomod$refreshOwnNotificationColor();

        long now = System.currentTimeMillis();
        float dt = Math.min((now - nekomod$chatAnimLastTime) / 1000f, 0.1f);
        nekomod$chatAnimLastTime = now;

        Chat c = nekomod$chat();
        if (c == null || !c.isAnimationEnabled() || chatScrollbarPos != 0) {
            nekomod$chatAnimOffset = 0f;
        } else if (nekomod$chatAnimOffset > 0f) {
            nekomod$chatAnimOffset += (0f - nekomod$chatAnimOffset) * Math.min(1f, dt * 12f);
            if (nekomod$chatAnimOffset < 0.05f) nekomod$chatAnimOffset = 0f;
        }

        // HEADでpushしたらRETURN側で必ずpopする(nekomod$chatAnimPushedで対を保証)。
        nekomod$chatAnimPushed = nekomod$chatAnimOffset > 0f;
        if (nekomod$chatAnimPushed) {
            context.pose().pushMatrix();
            context.pose().translate(0f, nekomod$chatAnimOffset);
        }
    }

    @Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;ILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V", at = @At("RETURN"))
    private void nekomod$onRenderReturn(GuiGraphicsExtractor context, Font textRenderer, int ticks,
                                        ChatComponent.DisplayMode displayMode, boolean focused, CallbackInfo ci) {
        if (nekomod$chatAnimPushed) {
            context.pose().popMatrix();
            nekomod$chatAnimPushed = false;
        }
    }
}
