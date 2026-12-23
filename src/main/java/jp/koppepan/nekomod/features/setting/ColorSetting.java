package jp.koppepan.nekomod.features.setting;

import jp.koppepan.nekomod.util.Theme;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * 「Color ...」行(右クリックでMode+RGBスライダーを展開)を持つモジュールが使う色設定一式。
 * 旧ColorModeSupportインターフェース(モジュールごとに11フィールド+10 getterを実装させていた)を
 * 1つの複合オブジェクトに置き換えたもの。Globalの間はテーマカラー(Theme.rgb())を使い、Staticの間だけ
 * red/green/blueを使い、Gradientの間はred1/green1/blue1(色1)とred2/green2/blue2(色2)を
 * 時間でsin波状に行き来する。
 *
 * テーマカラー自身(Interfaceモジュールの「Global Color」)はincludeGlobal=falseで作る
 * (Globalが自己参照になり無限再帰しかねないため、Static/Gradientの2択にしてGlobal自体を選べなくする)。
 */
public class ColorSetting {

    public enum Mode implements EnumSetting.Id {
        GLOBAL("Global"), STATIC("Static"), GRADIENT("Gradient");

        private final String id;
        Mode(String id) { this.id = id; }
        @Override public String saveId() { return id; }
        @Override public String toString() { return id; }
    }

    public final EnumSetting<Mode> mode;
    public final IntSetting red;
    public final IntSetting green;
    public final IntSetting blue;
    public final IntSetting red1;
    public final IntSetting green1;
    public final IntSetting blue1;
    public final IntSetting red2;
    public final IntSetting green2;
    public final IntSetting blue2;
    public final IntSetting gradientSpeed;
    private final boolean includeGlobal;
    private final String headerLabel;
    // Gradient中の位相の向き(Interfaceの「Global Color」だけが使う、行ごとに流れる方向)。
    // ColorSetting自体は何に使うか関知しない、汎用の追加スロット。
    private EnumSetting<?> extraGradientSetting;
    private FeatureSetting parentFeature;
    private final Object panelAnimationKey = new Object();

    public ColorSetting(Mode defaultMode, int defaultRed, int defaultGreen, int defaultBlue) {
        this("", null, defaultMode, defaultRed, defaultGreen, defaultBlue, true);
    }

    /** includeGlobal=falseの場合、Globalモード自体が選べなくなる(テーマカラー自身用)。 */
    public ColorSetting(Mode defaultMode, int defaultRed, int defaultGreen, int defaultBlue, boolean includeGlobal) {
        this("", null, defaultMode, defaultRed, defaultGreen, defaultBlue, includeGlobal);
    }

    public ColorSetting(String keyPrefix, String headerLabel, Mode defaultMode,
                        int defaultRed, int defaultGreen, int defaultBlue) {
        this(keyPrefix, headerLabel, defaultMode, defaultRed, defaultGreen, defaultBlue, true);
    }

    public ColorSetting(String keyPrefix, String headerLabel, Mode defaultMode,
                        int defaultRed, int defaultGreen, int defaultBlue, boolean includeGlobal) {
        this.includeGlobal = includeGlobal;
        this.headerLabel = headerLabel;
        this.mode = includeGlobal
                ? new EnumSetting<>(key(keyPrefix, "colorMode"), defaultMode)
                : new EnumSetting<>(key(keyPrefix, "colorMode"), defaultMode, Mode.STATIC, Mode.GRADIENT);
        this.red = new IntSetting(key(keyPrefix, "red"), defaultRed, 0, 255);
        this.green = new IntSetting(key(keyPrefix, "green"), defaultGreen, 0, 255);
        this.blue = new IntSetting(key(keyPrefix, "blue"), defaultBlue, 0, 255);
        this.red1 = new IntSetting(key(keyPrefix, "red1"), 0xF5, 0, 255);
        this.green1 = new IntSetting(key(keyPrefix, "green1"), 0x05, 0, 255);
        this.blue1 = new IntSetting(key(keyPrefix, "blue1"), 0x7A, 0, 255);
        this.red2 = new IntSetting(key(keyPrefix, "red2"), 0x3B, 0, 255);
        this.green2 = new IntSetting(key(keyPrefix, "green2"), 0x26, 0, 255);
        this.blue2 = new IntSetting(key(keyPrefix, "blue2"), 0x42, 0, 255);
        this.gradientSpeed = new IntSetting(key(keyPrefix, "gradientSpeed"), 10, 1, 50);
    }

    private static String key(String prefix, String name) {
        if (prefix == null || prefix.isBlank()) return name;
        return prefix + Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    public boolean hasGlobal() { return includeGlobal; }
    public String getHeaderLabel() { return headerLabel; }

    /**
     * Gradientパネルの中に、追加でもう1行(モード切替系のEnumSetting)を差し込みたい場合に使う
     * (例: Interfaceの「Global Color」だけが持つGradient方向設定)。ColorGradientパネルが
     * 展開されている間だけ、gradientSpeedの直後に表示される。使わないモジュールはnullのままでよい。
     */
    public ColorSetting withExtraGradientSetting(EnumSetting<?> setting) {
        this.extraGradientSetting = setting;
        return this;
    }

    public EnumSetting<?> getExtraGradientSetting() { return extraGradientSetting; }

    /** FeatureSettingの右クリック展開内へColorパネル一式を入れる。 */
    public ColorSetting childOf(FeatureSetting parentFeature) {
        this.parentFeature = parentFeature;
        for (Setting<?> setting : leafSettings()) setting.childOf(parentFeature);
        return this;
    }

    /**
     * このColorSetting全体(「Color ...」見出し行そのもの)を、他の設定次第で出したり
     * 隠したりしたい場合に使う。ClickGUIScreenのsubRowSpecsFor()はモジュールの
     * getColorSettings()が返した物をそのまま見出し行にする一方、除外されたColorSettingの
     * 配下(leafSettings())は通常のSetting一覧側にフォールバックしてしまうため、
     * 中身の各Settingにも同じ条件を伝えて二重に隠しておく必要がある。
     */
    public ColorSetting visible(BooleanSupplier condition) {
        for (Setting<?> setting : leafSettings()) setting.visible(condition);
        return this;
    }

    public FeatureSetting getParentFeature() { return parentFeature; }
    public Object getPanelAnimationKey() { return panelAnimationKey; }

    public boolean isStaticMode() { return mode.getValue() == Mode.STATIC; }
    public boolean isGlobalMode() { return mode.getValue() == Mode.GLOBAL; }
    public boolean isGradientMode() { return mode.getValue() == Mode.GRADIENT; }

    /** 現在有効な色を0xRRGGBBで返す(Color行のスウォッチ表示にも、実際のレンダリングにも使う)。 */
    public int currentRgb() {
        return currentRgb(0.0);
    }

    /** phaseOffset付き版。リスト表示などで行ごとにGradientの波の位相をずらしたい時に使う。 */
    public int currentRgb(double phaseOffset) {
        if (isStaticMode()) {
            return (red.getValue() << 16) | (green.getValue() << 8) | blue.getValue();
        }
        if (isGradientMode()) {
            return gradientRgb(phaseOffset);
        }
        // Globalの間もphaseOffsetをそのままテーマ側へ渡す。そうしないと、ClickGUIのモジュール
        // 一覧のように行ごとに位相をずらして流したい場所が、Global追従(既定)の時だけ
        // 全行同じ位相(0)を拾って止まって見える。
        return Theme.rgb(phaseOffset);
    }

    /**
     * チャットのメッセージ文字色のように「一度描画したら二度と更新されない」場所で使う代表色。
     * Gradientの間は現在の波の値(currentRgb)をそのまま焼き込むと、送信したタイミング次第で
     * 毎回バラバラの色になってしまうため、色1(red1/green1/blue1)を固定の代表色として使う。
     * Globalの間はTheme.stableRgb()に委譲する(Interface自身のcolorはincludeGlobal=falseで
     * Static/Gradientにしかならないため、再帰は必ず1段で止まる)。
     */
    public int stableRgb() {
        if (isGradientMode()) {
            return (red1.getValue() << 16) | (green1.getValue() << 8) | blue1.getValue();
        }
        if (isStaticMode()) {
            return (red.getValue() << 16) | (green.getValue() << 8) | blue.getValue();
        }
        return Theme.stableRgb();
    }

    /**
     * 色1↔色2を時間でsin波状に行き来する0xRRGGBB。phaseOffsetはリスト表示などで行ごとに
     * 位相をずらしたい時に使う(単体レンダリングなら0でよい)。
     */
    public int gradientRgb(double phaseOffset) {
        double speed = gradientSpeed.getValue() / 10.0;
        double wave = (Math.sin((System.currentTimeMillis() * speed / 400.0) + phaseOffset) + 1.0) / 2.0;
        int r1 = red1.getValue(), g1 = green1.getValue(), b1 = blue1.getValue();
        int r2 = red2.getValue(), g2 = green2.getValue(), b2 = blue2.getValue();
        int r = (int) (r1 + (r2 - r1) * wave);
        int g = (int) (g1 + (g2 - g1) * wave);
        int b = (int) (b1 + (b2 - b1) * wave);
        return (r << 16) | (g << 8) | b;
    }

    /** ConfigManagerによる保存/読込用。モジュールのgetSettings()にそのまま展開して含める。 */
    public List<Setting<?>> leafSettings() {
        List<Setting<?>> list = new ArrayList<>(List.of(mode, red, green, blue, red1, green1, blue1, red2, green2, blue2, gradientSpeed));
        if (extraGradientSetting != null) list.add(extraGradientSetting);
        return list;
    }
}
