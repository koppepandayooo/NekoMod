package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.client.Chat;
import jp.koppepan.nekomod.manager.ModuleManager;
import jp.koppepan.nekomod.manager.NotificationManager;
import jp.koppepan.nekomod.util.ChatHudExt;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.ChatHud;
import net.minecraft.client.gui.hud.ChatHudLine;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * チャット欄に出すMod通知(NotificationManager)を単一行に保つためのMixin。
 * 旧通知行の削除(nekomod$removeMostRecentByContent、ChatHudExt経由)と、
 * 通知行の色を毎フレーム最新のアクセント色へ追従させる処理、
 * 履歴上限の撤廃(Chat.infiniteHistory)、新着メッセージのスライドアニメーション
 * (Chat.animation)を持つ。
 * タイムスタンプ(Chat.timestamps)は発言の種類が分かるInGameHudMixin側にある。
 *
 * 1.18.2のChatHudは折り返しピース(visibleMessages)に親メッセージへの参照を持たないため、
 * 行を消す/差し替える時はmessagesからvisibleMessagesを丸ごと組み直す
 * (バニラのaddMessageと同じ折り返し・積み方を再現する。スクロール位置には触れない)。
 */
@Mixin(ChatHud.class)
public abstract class ChatHudMixin implements ChatHudExt {

    @Shadow @Final private List<ChatHudLine<Text>> messages;
    @Shadow @Final private List<ChatHudLine<OrderedText>> visibleMessages;
    // スクロールで過去ログを見ている間の行数(0=最新に追従中)。Yarn 1.18.2のChatHudの
    // private int scrolledLines。
    @Shadow private int scrolledLines;

    @Override
    public void nekomod$removeMostRecentByContent(Text content) {
        if (content == null) return;
        // 履歴の先頭(=最新)から末尾へ走査して、contentが参照一致する行を最初の1つだけ消す。
        // 以前は先頭行(messages[0])しか確認していなかったため、Mod通知を出した後に他人の
        // チャットが1行でも挟まると旧通知がmessages[1]以降へ押し下げられ、先頭一致に失敗して
        // 削除が空振り→「Watermark ON」「Watermark OFF」が2行並ぶ不具合があった。Mod通知は常に
        // 1行しか残さない運用なので、走査してもヒットは高々1つで、そのまま抜ける。
        for (int i = 0; i < messages.size(); i++) {
            if (messages.get(i).getText() == content) {
                messages.remove(i);
                nekomod$rebuildVisibleMessages();
                return;
            }
        }
    }

    /**
     * messages(新しい順)からvisibleMessagesを組み直す。バニラのaddMessageは
     * 折り返しピースを先頭行から順にadd(0, ...)で積むため、同じメッセージ内では
     * 末尾行が前に来る。古いメッセージから順に同じ積み方をすれば元の並びを再現できる。
     */
    private void nekomod$rebuildVisibleMessages() {
        MinecraftClient client = MinecraftClient.getInstance();
        double scale = client.options.chatScale;
        int maxWidth = MathHelper.floor(ChatHud.getWidth(client.options.chatWidth) / scale);

        visibleMessages.clear();
        for (int i = messages.size() - 1; i >= 0; i--) {
            ChatHudLine<Text> line = messages.get(i);
            List<OrderedText> pieces = client.textRenderer.wrapLines(line.getText(), maxWidth);
            for (OrderedText piece : pieces) {
                visibleMessages.add(0, new ChatHudLine<>(line.getCreationTick(), piece, line.getId()));
            }
        }
        Chat c = nekomod$chat();
        if (c == null || !c.isInfiniteEnabled()) {
            while (visibleMessages.size() > 100) {
                visibleMessages.remove(visibleMessages.size() - 1);
            }
        }
    }

    // sendChatNotification()で送った自分の通知行の色を毎フレーム最新の色で作り直す。以前は色が
    // 変わるたびに新しい行を送り直していたが、これだと直前の行がまだ画面内にある場合に通知が
    // 一番上へ跳ね直る(scrollがリセットされたように見える)ため、creationTick・id・履歴上の
    // 位置はそのままに、行の中身だけを差し替える方式にしてある。
    private int nekomod$lastAppliedColor = Integer.MIN_VALUE;
    private String nekomod$lastAppliedText;

    private void nekomod$refreshOwnNotificationColor() {
        String text = NotificationManager.currentChatMessageText();
        if (text == null) return;

        int liveColor = NotificationManager.accentRgb();
        if (text.equals(nekomod$lastAppliedText) && liveColor == nekomod$lastAppliedColor) return;

        Text tracked = NotificationManager.currentNotificationContent();
        if (tracked == null) return;

        for (int i = 0; i < messages.size(); i++) {
            ChatHudLine<Text> line = messages.get(i);
            if (line.getText() != tracked) continue;

            Text newContent = NotificationManager.buildPrefixedMessage(text, liveColor);
            messages.set(i, new ChatHudLine<>(line.getCreationTick(), newContent, line.getId()));
            // 中身を差し替えたら、追跡対象の参照もこの新しいTextに更新しておく
            // (更新しないと次回以降このメソッド自身も次回のsendChatNotification()の削除判定も
            // 古い参照のままヒットしなくなる)。
            NotificationManager.setCurrentNotificationContent(newContent);
            nekomod$rebuildVisibleMessages();
            break;
        }

        nekomod$lastAppliedText = text;
        nekomod$lastAppliedColor = liveColor;
    }

    private static Chat nekomod$chat() {
        Module m = ModuleManager.INSTANCE.getModuleByName("Chat");
        return m instanceof Chat ? (Chat) m : null;
    }

    // 履歴上限の撤廃(Chat.infiniteHistory): バニラはaddMessage(Text,int,int,boolean)内で
    // visibleMessages/messagesをどちらも100件までトリムしている(リテラル100が2箇所)。
    // ONの時はそのキャップをInteger.MAX_VALUEへ差し替えてトリムを無効化する。
    // 同じメソッド内に同値のリテラルが2つあるためordinalで区別する
    // (0番目=visibleMessages側のwhileループ、1番目=messages側)。
    @ModifyConstant(method = "addMessage(Lnet/minecraft/text/Text;IIZ)V", constant = @Constant(intValue = 100, ordinal = 0))
    private int nekomod$visibleHistoryCap(int original) {
        Chat c = nekomod$chat();
        return c != null && c.isInfiniteEnabled() ? Integer.MAX_VALUE : original;
    }

    @ModifyConstant(method = "addMessage(Lnet/minecraft/text/Text;IIZ)V", constant = @Constant(intValue = 100, ordinal = 1))
    private int nekomod$messageHistoryCap(int original) {
        Chat c = nekomod$chat();
        return c != null && c.isInfiniteEnabled() ? Integer.MAX_VALUE : original;
    }

    // 新着メッセージのスライドアニメーション(Chat.animation、KoppeModのChatHudMixinが前例):
    // メッセージ追加のたびにチャット全体を1行分下へずらし、毎フレーム指数関数的に
    // 定位置へ戻すことで、既存行が滑らかに押し上がって見える。
    // オフセットはrender()冒頭(=バニラがchatScaleを掛ける前)の座標系で持つため、
    // 1行分は9px(バニラの行高)にchatScaleを掛けた値になる。
    private float nekomod$animOffset = 0.0f;
    private long nekomod$lastRenderTime = System.currentTimeMillis();
    private boolean nekomod$animPushed = false;

    // 全経路が通る本体addMessage(Text,int,int,boolean)のHEADで検知する
    // (addMessage(Text)/(Text,int)経由も、Mod通知もここを通る)。
    // 過去ログへスクロール中(scrolledLines>0)は表示位置が固定されているのでずらさない。
    // 連投時はオフセットを積み上げるが、最大3行分で頭打ちにする。
    @Inject(method = "addMessage(Lnet/minecraft/text/Text;IIZ)V", at = @At("HEAD"))
    private void nekomod$onAddMessage(Text message, int id, int ticks, boolean refresh, CallbackInfo ci) {
        if (refresh) return; // 既存行の組み直し(リサイズ等)では動かさない
        Chat c = nekomod$chat();
        if (c == null || !c.isAnimationEnabled() || scrolledLines > 0) return;
        float line = 9.0f * (float) MinecraftClient.getInstance().options.chatScale;
        nekomod$animOffset = Math.min(nekomod$animOffset + line, line * 3.0f);
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void nekomod$onRenderHead(MatrixStack matrices, int tickDelta, CallbackInfo ci) {
        nekomod$refreshOwnNotificationColor();

        long now = System.currentTimeMillis();
        float dt = Math.min((now - nekomod$lastRenderTime) / 1000f, 0.1f);
        nekomod$lastRenderTime = now;

        Chat c = nekomod$chat();
        if (c == null || !c.isAnimationEnabled()) {
            nekomod$animOffset = 0.0f; // 途中でOFFにされたら即座に定位置へ
            return;
        }
        if (nekomod$animOffset <= 0.0f) return;

        nekomod$animOffset += (0.0f - nekomod$animOffset) * Math.min(1f, dt * 12f);
        if (nekomod$animOffset < 0.1f) nekomod$animOffset = 0.0f;
        if (nekomod$animOffset <= 0.0f) return;

        matrices.push();
        matrices.translate(0.0, nekomod$animOffset, 0.0);
        nekomod$animPushed = true;
    }

    // render()の全てのreturn直前で呼ばれるため、HEADでpushした分はここで必ずpopできる
    // (pushしていないフレームでは何もしない)。
    @Inject(method = "render", at = @At("RETURN"))
    private void nekomod$onRenderReturn(MatrixStack matrices, int tickDelta, CallbackInfo ci) {
        if (nekomod$animPushed) {
            matrices.pop();
            nekomod$animPushed = false;
        }
    }
}
