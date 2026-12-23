package jp.koppepan.nekomod.util;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.client.Interface;
import jp.koppepan.nekomod.manager.ModuleManager;

/**
 * クライアント全体で使うテーマカラー。Interfaceモジュールの「Global Color」設定を読むだけの
 * 薄いユーティリティで、Lang.javaと同じ立ち位置(どこからでも呼べる静的アクセサ)。
 * Interfaceモジュールが見つからない場合(想定外)はデフォルトのヒスイ色にフォールバックする。
 */
public final class Theme {
    private static final int DEFAULT_RGB = 0x40E0A0;

    private Theme() {}

    /** 0xRRGGBB形式(アルファなし)。 */
    public static int rgb() { return rgb(0.0); }

    /**
     * 0xRRGGBB形式(アルファなし)。phaseOffsetはGradientモード時の波の位相をずらす値
     * (ClickGUIのモジュール一覧のように行ごとに流れるグラデーションを作りたい時に使う。
     * Staticモードの間は無視される)。
     */
    public static int rgb(double phaseOffset) {
        Module m = ModuleManager.INSTANCE.getModuleByName("Interface");
        if (!(m instanceof Interface)) return DEFAULT_RGB;
        return ((Interface) m).themeRgb(phaseOffset);
    }

    /** 0xFFRRGGBB形式(アルファ255固定)。 */
    public static int rgbOpaque() {
        return 0xFF000000 | rgb();
    }

    /**
     * チャットの文字色のように「一度描画したら更新されない」場所向けの代表色(ColorSetting#stableRgb
     * 参照)。GradientモードのInterfaceでも、時間で変わる波の値ではなく色1で固定される。
     */
    public static int stableRgb() {
        Module m = ModuleManager.INSTANCE.getModuleByName("Interface");
        if (!(m instanceof Interface)) return DEFAULT_RGB;
        return ((Interface) m).color.stableRgb();
    }

    public static float red() { return ((rgb() >> 16) & 0xFF) / 255f; }
    public static float green() { return ((rgb() >> 8) & 0xFF) / 255f; }
    public static float blue() { return (rgb() & 0xFF) / 255f; }
}
