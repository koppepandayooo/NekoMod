package jp.koppepan.nekomod.manager;

import jp.koppepan.nekomod.features.gui.HudEditorScreen;
import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.client.Notification;
import jp.koppepan.nekomod.util.ChatHudExt;
import jp.koppepan.nekomod.util.DrawContext;
import jp.koppepan.nekomod.util.Lang;
import jp.koppepan.nekomod.util.Fonts;
import jp.koppepan.nekomod.util.Theme;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.LiteralText;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.text.TextColor;
import java.util.ArrayList;
import java.util.List;

public class NotificationManager {

    public static final List<PopNotification> popNotifs = new ArrayList<>();

    // 26.4版ではGuiMessageTagのインジケーター線(テーマカラー・ホバーでMod名)を付けていたが、
    // 1.18.2のChatHudにはインジケーターの仕組み自体が無いため付けられない。
    // 「トグル通知は常に最新1行だけ残す」置換は、下のlastNotificationContentの
    // Text参照の同一性(==)で直前の行を特定して削除することで実現する。
    // 一方「起きた出来事の記録」として1件ずつ残したい通知は、置換対象にせず積み上げる。

    private static Notification getNotificationModule() {
        Module m = ModuleManager.INSTANCE.getModuleByName("Notification");
        return (m instanceof Notification) ? (Notification) m : null;
    }

    private static boolean isNotificationsEnabled() {
        Notification n = getNotificationModule();
        return n == null || n.isEnabled();
    }

    private static Notification.Mode getMode() {
        Notification n = getNotificationModule();
        return n != null ? n.mode.getValue() : Notification.Mode.BOTH;
    }

    /** Notificationモジュール自身のアクセントカラー(Global/Static/Gradient)。見つからない場合はテーマカラーにフォールバックする。
     *  HUDポップアップ専用: 毎フレーム呼ばれるのでGradientの現在値がそのまま生きる。
     *  ChatHudMixin#nekomod$refreshOwnNotificationColor からも、チャットに送った自分の通知行の
     *  色を毎フレーム最新に保つために呼ぶため公開している。 */
    public static int accentRgb() {
        Notification n = getNotificationModule();
        return n != null ? n.color.currentRgb() : Theme.rgb();
    }

    /** チャットに焼き込む色(一度描画したら更新されない場所用)。Gradientの間は時間で変わる値ではなく
     *  色1(red1/green1/blue1)の代表色を使う(送信タイミングでバラバラの色になるのを防ぐ、ColorSetting#stableRgb参照)。 */
    private static int chatAccentRgb() {
        Notification n = getNotificationModule();
        return n != null ? n.color.stableRgb() : Theme.stableRgb();
    }

    // sendChatNotification()で最後に送った生のメッセージ文字列(色プレフィックス抜き)。
    // ChatHudMixinが毎フレームこれを読んで、現在の色で行を作り直す(buildPrefixedMessage参照)。
    private static String lastChatMessage;

    public static String currentChatMessageText() {
        return lastChatMessage;
    }

    // 直前に追加したトグル通知行のText参照。sendChatNotification()が次回の「前の行を
    // 消す」判定に、ChatHudMixin#nekomod$refreshOwnNotificationColorが「毎フレームの色更新
    // 対象を探す」判定に、それぞれ参照の同一性(==)で使う。
    private static Text lastNotificationContent;

    public static Text currentNotificationContent() {
        return lastNotificationContent;
    }

    /** ChatHudMixin#nekomod$refreshOwnNotificationColorが行の中身を新しいTextに差し替えた後、
     *  追跡対象の参照もそれに合わせて更新するために呼ぶ。 */
    public static void setCurrentNotificationContent(Text content) {
        lastNotificationContent = content;
    }

    private static MutableText buildPrefixedMessage(String message) {
        return buildPrefixedMessage(message, chatAccentRgb());
    }

    /** ChatHudMixin#nekomod$refreshOwnNotificationColor が、既存の行を現在の色で作り直す時に使う。 */
    public static MutableText buildPrefixedMessage(String message, int nameColor) {
        MutableText prefix = new LiteralText("");
        MutableText title = new LiteralText("§7[");
        MutableText name = new LiteralText(Lang.get("modName"));
        name.setStyle(Style.EMPTY.withColor(TextColor.fromRgb(nameColor)));
        title.append(name);
        title.append(new LiteralText("§7] §f" + message));
        prefix.append(title);
        return prefix;
    }

    public static void sendChatNotification(String message) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.inGameHud == null || client.inGameHud.getChatHud() == null) return;

        lastChatMessage = message;
        MutableText prefix = buildPrefixedMessage(message);

        // 直前の行が自分の通知なら消してから追加する(Mod通知は常に1行だけ)
        ((ChatHudExt) client.inGameHud.getChatHud()).nekomod$removeMostRecentByContent(lastNotificationContent);
        client.inGameHud.getChatHud().addMessage(prefix);
        lastNotificationContent = prefix;
    }

    /** 直前のMod通知行を消さずに積み上げる版。1件ずつ記録として残したい通知はこちらを使う。 */
    public static void sendRepeatableChatNotification(String message) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.inGameHud == null || client.inGameHud.getChatHud() == null) return;

        MutableText prefix = buildPrefixedMessage(message);
        client.inGameHud.getChatHud().addMessage(prefix);
    }

    /** sendNotification()のChat/HUD/Both分岐と同じだが、チャット側はsendRepeatableChatNotification()を使う版。 */
    public static void sendRepeatableNotification(String message) {
        if (!isNotificationsEnabled()) return;
        Notification.Mode mode = getMode();

        if (mode == Notification.Mode.CHAT || mode == Notification.Mode.BOTH) {
            sendRepeatableChatNotification(message);
        }
        if (mode == Notification.Mode.HUD || mode == Notification.Mode.BOTH) {
            popNotifs.add(new PopNotification(Lang.get("notifInfoTitle"), message, true, false));
        }
    }

    public static void sendToggleNotification(String moduleName, boolean state) {
        if (!isNotificationsEnabled() && !moduleName.equals("Notification")) return;

        String chatMsg = moduleName + (state ? " §aON" : " §cOFF");
        Notification.Mode mode = getMode();

        if (mode == Notification.Mode.CHAT || mode == Notification.Mode.BOTH) {
            sendChatNotification(chatMsg);
        }
        if (mode == Notification.Mode.HUD || mode == Notification.Mode.BOTH) {
            String msg = moduleName + Lang.get(state ? "toggleEnabledSuffix" : "toggleDisabledSuffix");
            popNotifs.add(new PopNotification(Lang.get("notifInfoTitle"), msg, state, false));
        }
    }

    public static void sendNotification(String message) {
        if (!isNotificationsEnabled()) return;
        Notification.Mode mode = getMode();

        if (mode == Notification.Mode.CHAT || mode == Notification.Mode.BOTH) {
            sendChatNotification(message);
        }
        if (mode == Notification.Mode.HUD || mode == Notification.Mode.BOTH) {
            popNotifs.add(new PopNotification(Lang.get("notifInfoTitle"), message, true, false));
        }
    }

    public static void sendErrorNotification(String message) {
        if (!isNotificationsEnabled()) return;
        Notification.Mode mode = getMode();

        if (mode == Notification.Mode.CHAT || mode == Notification.Mode.BOTH) {
            sendChatNotification("§cError: " + message);
        }
        if (mode == Notification.Mode.HUD || mode == Notification.Mode.BOTH) {
            popNotifs.add(new PopNotification(Lang.get("notifErrorTitle"), message, false, true));
        }
    }

    public static void renderNotifications(DrawContext context, int screenWidth, int screenHeight) {
        MinecraftClient client = MinecraftClient.getInstance();
        long now = System.currentTimeMillis();
        popNotifs.removeIf(n -> now - n.start > n.duration);

        Notification notifModule = getNotificationModule();
        int anchorX = notifModule != null ? notifModule.resolveAnchorX(screenWidth) : screenWidth;
        int anchorY = notifModule != null ? notifModule.resolveAnchorY(screenHeight) : screenHeight - 60;

        // ポップアップが何も無い間もHudEditorを開けばドラッグ位置決めできるよう、薄く仮表示する
        if (notifModule != null && notifModule.isEnabled() && popNotifs.isEmpty() && client.currentScreen instanceof HudEditorScreen) {
            int px = anchorX - 140;
            int py = anchorY - 25;
            context.fill(px, py, px + 140, py + 25, 0x33222222);
            Fonts.drawText(context, client.textRenderer, "Notification", px + 8, py + 9, 0x8840E0A0);
        }

        boolean neko1 = notifModule != null && notifModule.style.getValue() == Notification.Style.NEKO1;
        if (neko1) {
            renderNeko1(context, client, anchorX, anchorY, now);
        } else {
            renderNeko2(context, client, anchorX, anchorY, now);
        }
    }

    /** Neko2スタイル: 左アクセントバー+下端プログレスバー。 */
    private static void renderNeko2(DrawContext context, MinecraftClient client, int anchorX, int anchorY, long now) {
        int boxHeight = 25;
        int margin = 5;
        int targetY = anchorY;

        for (int i = popNotifs.size() - 1; i >= 0; i--) {
            PopNotification n = popNotifs.get(i);
            long elapsed = now - n.start;

            if (!n.isInitializedY) { n.currentY = targetY + 15.0f; n.isInitializedY = true; }
            n.currentY += (targetY - n.currentY) * 0.2f;

            int textWidth = Fonts.width(client.textRenderer, n.message) + 20;
            int boxWidth = Math.max(140, textWidth);
            int startX = anchorX;
            int targetX = anchorX - boxWidth - margin;
            int x;

            // 表示時間が極端に短い設定でもスライドイン/アウトが破綻しないよう、
            // アニメーション時間は表示時間の半分を上限にする
            float animTime = Math.min(150.0f, n.duration / 2.0f);
            if (elapsed < animTime) {
                float t = elapsed / animTime;
                float easeOut = (float) (1.0 - Math.pow(1.0 - t, 3));
                x = startX - (int) ((startX - targetX) * easeOut);
            } else if (elapsed > n.duration - animTime) {
                float t = (elapsed - (n.duration - animTime)) / animTime;
                float easeIn = (float) Math.pow(t, 3);
                x = targetX + (int) ((startX - targetX) * easeIn);
            } else {
                x = targetX;
            }

            int bgColor = n.isError ? 0xFFF25056 : (0xFF000000 | accentRgb());
            int drawY = Math.round(n.currentY);

            context.fill(x, drawY - boxHeight, x + boxWidth, drawY, 0xCC222222);

            // 左のアクセントバー(サイドライン): 下端まで通す。
            int sideBarWidth = 3;
            context.fill(x, drawY - boxHeight, x + sideBarWidth, drawY, bgColor);

            // 下端のプログレスバー: 消えるまでの残り時間を可視化(経過に応じて左から伸びる)。
            // サイドラインと重ならないよう、その右側から始める。
            int progressBarHeight = 2;
            int progressAreaWidth = boxWidth - sideBarWidth;
            float progress = Math.min(1f, elapsed / (float) n.duration);
            int progressWidth = Math.round(progressAreaWidth * progress);
            context.fill(x + sideBarWidth, drawY - progressBarHeight, x + sideBarWidth + progressWidth, drawY, (bgColor & 0x00FFFFFF) | 0x66000000);
            Fonts.drawText(context, client.textRenderer, n.title, x + 8, drawY - boxHeight + 4, 0xFFFFFFFF);
            Fonts.drawText(context, client.textRenderer, n.message, x + 8, drawY - boxHeight + 14, 0xFFAAAAAA);

            targetY -= (boxHeight + margin);
        }
    }

    /**
     * Neko1スタイル: サイドバー無し、半透明の全面塗り、上端1pxハイライト、
     * 全幅の下端プログレスバー。色はNeko2と同じくこのモジュールの現在の配色
     * (accentRgb())を使う。
     */
    private static void renderNeko1(DrawContext context, MinecraftClient client, int anchorX, int anchorY, long now) {
        int boxHeight = 28;
        int margin = 8;
        int targetY = anchorY;

        for (int i = popNotifs.size() - 1; i >= 0; i--) {
            PopNotification n = popNotifs.get(i);
            long elapsed = now - n.start;

            if (!n.isInitializedY) { n.currentY = targetY + 15.0f; n.isInitializedY = true; }
            n.currentY += (targetY - n.currentY) * 0.15f;

            int textWidth = Fonts.width(client.textRenderer, n.message) + 20;
            int boxWidth = Math.max(140, textWidth);
            int startX = anchorX;
            int targetX = anchorX - boxWidth;
            int x;

            // 表示時間が極端に短い設定でもスライドイン/アウトが破綻しないよう、
            // アニメーション時間は表示時間の半分を上限にする
            float animTime = Math.min(250.0f, n.duration / 2.0f);
            if (elapsed < animTime) {
                float tt = elapsed / animTime;
                float ease = (float) (1.0 - Math.pow(1.0 - tt, 3));
                x = startX - (int) ((startX - targetX) * ease);
            } else if (elapsed > n.duration - animTime) {
                float tt = (elapsed - (n.duration - animTime)) / animTime;
                float ease = (float) Math.pow(tt, 3);
                x = targetX + (int) ((startX - targetX) * ease);
            } else {
                x = targetX;
            }

            int drawY = Math.round(n.currentY);
            int rgbOnly = n.isError ? 0xF25056 : (accentRgb() & 0xFFFFFF);
            int transparentBg = 0x77000000 | rgbOnly;
            int solidColor = 0xFF000000 | rgbOnly;

            context.fill(x, drawY - boxHeight, x + boxWidth, drawY, transparentBg);
            context.fill(x, drawY - boxHeight, x + boxWidth, drawY - boxHeight + 1, 0x44FFFFFF);
            Fonts.drawText(context, client.textRenderer, n.title, x + 8, drawY - boxHeight + 4, 0xFFFFFFFF);
            Fonts.drawText(context, client.textRenderer, n.message, x + 8, drawY - boxHeight + 14, 0xFFAAAAAA);

            float progress = Math.min(1f, elapsed / (float) n.duration);
            int progressWidth = Math.round(boxWidth * progress);
            context.fill(x, drawY - 2, x + progressWidth, drawY, solidColor);

            targetY -= (boxHeight + margin);
        }
    }

    public static class PopNotification {
        public String title, message;
        public long start;
        public boolean state;
        public boolean isError;
        public float currentY;
        public boolean isInitializedY = false;
        // 表示中に設定を変えても既に出ている通知の寿命が変わらないよう、作成時点の値を固定で持つ
        public final int duration;

        public PopNotification(String title, String message, boolean state, boolean isError) {
            this.title = title;
            this.message = message;
            this.state = state;
            this.isError = isError;
            this.start = System.currentTimeMillis();
            Notification n = getNotificationModule();
            this.duration = n != null ? n.durationMillis() : 3000;
        }
    }
}
