package jp.koppepan.nekomod.features.modules.client;

import jp.koppepan.nekomod.features.modules.DraggableHud;
import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.ModuleCategory;
import jp.koppepan.nekomod.features.setting.ColorSetting;
import jp.koppepan.nekomod.features.setting.EnumSetting;
import jp.koppepan.nekomod.features.setting.IntSetting;
import jp.koppepan.nekomod.features.setting.Setting;

import java.util.ArrayList;
import java.util.List;

public class Notification extends Module implements DraggableHud {

    // 通知ポップアップが積み上がっていく基準位置(右下隅)。AUTOのままなら画面右下に自動配置する。
    private static final int AUTO = Integer.MIN_VALUE;
    private static final int PLACEHOLDER_WIDTH = 140;
    private static final int PLACEHOLDER_HEIGHT = 25;

    public enum Mode implements EnumSetting.Id {
        BOTH("Both"), CHAT("Chat"), HUD("HUD");

        private final String id;
        Mode(String id) { this.id = id; }
        @Override public String saveId() { return id; }
        @Override public String toString() { return id; }
    }

    public enum Style implements EnumSetting.Id {
        NEKO1("Neko1"), NEKO2("Neko2");

        private final String id;
        Style(String id) { this.id = id; }
        @Override public String saveId() { return id; }
        @Override public String toString() { return id; }
    }

    public final EnumSetting<Mode> mode = new EnumSetting<>("mode", Mode.BOTH);
    // HUDポップアップの見た目。Neko1=上端ハイライト+全面グラデ塗りのデザイン、
    // Neko2=左アクセントバーのデザイン。色はどちらもこのモジュールの現在の配色設定
    // (color.currentRgb())を使う。
    public final EnumSetting<Style> style = new EnumSetting<>("style", Style.NEKO1);
    // HUD通知ポップアップが消えるまでの時間。0.1秒単位で1(0.1s)〜100(10.0s)、デフォルト3秒。
    // スライダー上は「3.0s」のように秒表示される(ClickGUIScreen側のフォーマッタ参照)。
    public final IntSetting duration = new IntSetting("durationTenths", 30, 1, 100)
            .format(v -> String.format("%.1fs", v / 10f));
    public final IntSetting hudX = new IntSetting("hudX", AUTO);
    public final IntSetting hudY = new IntSetting("hudY", AUTO);

    // 通知のアクセントカラー(チャット名前色/インジケーター/HUDポップアップの左端バー)。
    public final ColorSetting color = new ColorSetting(ColorSetting.Mode.GLOBAL, 64, 224, 160);

    public Notification() {
        super("Notification", "Notifies module ON/OFF toggles in chat and/or on the HUD.", ModuleCategory.CLIENT);
        setBindable(false); // Clientカテゴリでキー割り当てが要るのはClickGUIだけ
        this.setEnabled(true);
    }

    // DraggableHud(ポップアップ位置のドラッグ)ではあるが、設定はHudEditorではなく
    // ClickGUIのClient列に置く。位置ドラッグはHudEditorを開いている間そのまま使える。
    @Override
    public boolean isHudEditorModule() { return false; }

    /** 通知ポップアップの表示時間(ms)。NotificationManagerから使う。 */
    public int durationMillis() {
        return duration.getValue() * 100;
    }

    /** 通知ポップアップの右下の基準X座標(未設定ならAUTO=画面右端)。NotificationManagerから使う。 */
    public int resolveAnchorX(int screenWidth) {
        return hudX.getValue() == AUTO ? screenWidth : hudX.getValue();
    }

    /** 通知ポップアップの右下の基準Y座標(未設定ならAUTO=画面下から160px)。NotificationManagerから使う。 */
    public int resolveAnchorY(int screenHeight) {
        // 画面右下のHUD要素とかぶらないよう上に上げてある。
        return hudY.getValue() == AUTO ? screenHeight - 160 : hudY.getValue();
    }

    @Override
    public int getHudX(int screenWidth, int screenHeight) {
        return resolveAnchorX(screenWidth) - PLACEHOLDER_WIDTH;
    }

    @Override
    public int getHudY(int screenWidth, int screenHeight) {
        return resolveAnchorY(screenHeight) - PLACEHOLDER_HEIGHT;
    }

    @Override
    public int getHudWidth() { return PLACEHOLDER_WIDTH; }

    @Override
    public int getHudHeight() { return PLACEHOLDER_HEIGHT; }

    @Override
    public void setHudPos(int x, int y) {
        // ドラッグ位置(左上)から、内部で持っている右下基準に変換する
        hudX.setValue(x + PLACEHOLDER_WIDTH);
        hudY.setValue(y + PLACEHOLDER_HEIGHT);
    }

    @Override
    public void resetHudPos() {
        hudX.resetToDefault();
        hudY.resetToDefault();
    }

    @Override
    protected List<Setting<?>> createSettings() {
        List<Setting<?>> list = new ArrayList<>(List.of(mode, style, duration, hudX, hudY));
        list.addAll(color.leafSettings());
        return list;
    }

    @Override
    protected List<ColorSetting> createColorSettings() {
        return List.of(color);
    }
}
