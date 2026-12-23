package jp.koppepan.nekomod.features.modules.client;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.ModuleCategory;
import jp.koppepan.nekomod.features.setting.BoolSetting;
import jp.koppepan.nekomod.features.setting.ColorSetting;
import jp.koppepan.nekomod.features.setting.EnumSetting;
import jp.koppepan.nekomod.features.setting.Setting;
import jp.koppepan.nekomod.util.Lang;
import net.minecraft.client.option.NarratorMode;

import java.util.ArrayList;
import java.util.List;

/**
 * UI寄りの雑多な設定をまとめるモジュール(フォント設定は専用のFontモジュールへ移設済み)。windowTitleはOSウィンドウタイトルバーの
 * 表示(WindowTitle.java参照、旧ClickGUIから移設)。modeは表示言語("English"/"Japanese"、
 * Lang.java参照、1.18.2-fabric/1.20.1-forgeと同じ仕様で復元)。
 * colorはクライアント全体のテーマカラー(旧ClickGUIから移設、Theme.java参照)。ColorSettingを
 * 使うが、これ自身がテーマの供給元なのでGlobalは選べない(includeGlobal=false、Static/Gradientのみ)。
 */
public class Interface extends Module {

    public enum GradientDirection implements EnumSetting.Id {
        DOWN("Down"), UP("Up");
        private final String id;
        GradientDirection(String id) { this.id = id; }
        @Override public String saveId() { return id; }
        @Override public String toString() { return id; }
    }

    /**
     * 表示言語。saveId()は設定ファイル互換のため旧Setting&lt;String&gt;時代と同じ"English"/"Japanese"の
     * ままにし、画面上の表示(toString())だけは現在の言語に合わせて訳す。
     */
    public enum Language implements EnumSetting.Id {
        ENGLISH("English", "languageModeEnglish"), JAPANESE("Japanese", "languageModeJapanese");
        private final String id;
        private final String langKey;
        Language(String id, String langKey) { this.id = id; this.langKey = langKey; }
        @Override public String saveId() { return id; }
        @Override public String toString() { return Lang.get(langKey, id); }
    }

    public final BoolSetting windowTitle = new BoolSetting("windowTitle", true);
    public final BoolSetting windowIcon = new BoolSetting("windowIcon", true);
    // Windowsのタイトルバーの色(DarkTitleBar.java参照)。AutoはWindowsの設定に追従。
    public enum TitleBarMode implements EnumSetting.Id {
        AUTO("Auto"), DARK("Dark"), LIGHT("Light");
        private final String id;
        TitleBarMode(String id) { this.id = id; }
        @Override public String saveId() { return id; }
        @Override public String toString() { return id; }
    }
    public final EnumSetting<TitleBarMode> darkTitleBar = new EnumSetting<>("darkTitleBar", TitleBarMode.AUTO);
    public final EnumSetting<Language> mode = new EnumSetting<>("mode", Language.ENGLISH);
    // バニラUIの各所にアニメーションを追加する(第一弾: ホットバー選択枠のスライド、
    // InGameHudMixin参照)。ONのモジュール一覧に相乗りする形で今後増やしていく想定。
    public final BoolSetting uiAnimation = new BoolSetting("uiAnimation", false);
    public final BoolSetting disableNarrator = new BoolSetting("disableNarrator", false);
    public final ColorSetting color = new ColorSetting(ColorSetting.Mode.STATIC, 0, 255, 255, false);
    // モジュール一覧を行ごとに位相をずらして流す時の向き。
    // Gradientパネルの中に差し込まれる追加行なので、colorのextraGradientSettingとして登録する
    // (getSettings()には別枠で足さず、color.leafSettings()経由でのみ含める。ColorSetting.java参照)。
    public final EnumSetting<GradientDirection> gradientDirection = new EnumSetting<>("gradientDirection", GradientDirection.DOWN);

    public Interface() {
        super("Interface", "Misc UI settings: window title, theme color, UI animations.", ModuleCategory.CLIENT);
        color.withExtraGradientSetting(gradientDirection);
        super.setEnabled(true);
        setSilent(true); // OFFの概念が無いためON/OFF通知も不要
        setBindable(false); // toggle()が無効化されているため、キー割り当ての意味が無い
    }

    /**
     * テーマカラー・ウィンドウタイトル等、常に有効でないと困る設定の持ち主なのでOFFにする概念が
     * 無い。ClickGUI一覧のクリック(toggle())やConfigManager.load()経由の復元(setEnabled())で
     * 誤って無効化されないよう、常にONへ固定する。
     */
    @Override
    public void toggle() {
        // 何もしない(常時ON)。
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(true);
    }

    public boolean isJapanese() { return mode.getValue() == Language.JAPANESE; }

    public boolean isDirectionUp() { return gradientDirection.getValue() == GradientDirection.UP; }

    /** 現在有効なテーマ色を0xRRGGBBで返す。phaseOffsetはGradient中の波の位相ずらし(Staticなら無視)。 */
    public int themeRgb(double phaseOffset) {
        double directedPhase = isDirectionUp() ? -phaseOffset : phaseOffset;
        return color.currentRgb(directedPhase);
    }

    @Override
    public void onTick() {
        jp.koppepan.nekomod.util.WindowIcon.update();
        if (!disableNarrator.getValue() || mc.options == null) return;
        if (mc.options.narrator == NarratorMode.OFF) return;
        // 1.18.2のGameOptionsはプリミティブ/列挙フィールド直持ちなので直接書き換える。
        mc.options.narrator = NarratorMode.OFF;
        mc.options.write();
    }

    @Override
    protected List<Setting<?>> createSettings() {
        List<Setting<?>> list = new ArrayList<>();
        list.add(windowTitle);
        list.add(windowIcon);
        list.add(darkTitleBar);
        list.add(mode);
        list.add(uiAnimation);
        list.add(disableNarrator);
        list.addAll(color.leafSettings());
        return list;
    }

    @Override
    protected List<ColorSetting> createColorSettings() {
        return List.of(color);
    }
}
