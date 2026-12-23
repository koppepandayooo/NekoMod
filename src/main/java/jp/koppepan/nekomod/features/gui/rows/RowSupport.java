package jp.koppepan.nekomod.features.gui.rows;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.setting.EnumSetting;
import jp.koppepan.nekomod.features.setting.IntSetting;
import jp.koppepan.nekomod.features.setting.Setting;
import jp.koppepan.nekomod.util.Fonts;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.function.IntFunction;

/**
 * ClickGUIScreen/HudEditorScreenの両方で使う、行描画まわりのステートレスな静的ヘルパー。
 * ここに置くメソッドは「テーマカラー」や「フェード係数」を自分で計算しない(その計算方法自体は
 * 2画面で構造的に違うため)。呼び出し側が既に合成済みのARGB色をintで渡す前提で統一している。
 */
public final class RowSupport {

    private RowSupport() {}

    // --- スライダー(設定パネルのInteger設定用) ---
    public static final int SLIDER_MARGIN = 2;
    public static final int SLIDER_TRACK_HEIGHT = 3;
    public static final int SLIDER_LABEL_Y_OFFSET = 1;

    // ピンポンスクロールするラベルと、右側に固定表示する値との間に空ける隙間。0だと折り返し際に
    // ラベルの文字が値にぴったりくっついて見え、消え際が余計に読みにくくなるため。
    private static final int MARQUEE_VALUE_GAP = 4;

    private static final long MARQUEE_PAUSE_MS = 900;
    private static final long MARQUEE_PX_PER_MS_DIVISOR = 35; // 値が大きいほどゆっくりスクロールする

    /**
     * 色(アルファなしRGB)に、既に合成済みのアルファ比率(0.0〜1.0、範囲外は自動でクランプ)を付与する。
     * TextRenderer.tweakTransparency() は色のアルファ上位6bitが0(=alpha 0〜3)だと
     * 「無指定」とみなして強制的に不透明にしてしまうため、最低でも4は残すようにしている。
     */
    public static int withAlpha(int rgb, float alphaFraction) {
        float clamped = Math.max(0f, Math.min(1f, alphaFraction));
        int a = Math.max(4, Math.round(255 * clamped));
        return (a << 24) | (rgb & 0x00FFFFFF);
    }

    /** 矩形の輪郭(4本の縁)を指定色で描画する。パネル・スライダートラック・ツールチップ等で共用する。 */
    public static void renderOutline(GuiGraphicsExtractor context, int px, int py, int pw, int ph, int color) {
        context.fill(px - 1, py - 1, px + pw + 1, py, color);
        context.fill(px - 1, py + ph, px + pw + 1, py + ph + 1, color);
        context.fill(px - 1, py - 1, px, py + ph + 1, color);
        context.fill(px + pw, py - 1, px + pw + 1, py + ph + 1, color);
    }

    /**
     * ラベルが列の幅に収まらない場合だけ、ピンポン球のように左右へ往復スクロールしながら描画する
     * (両端で少し停止してから折り返す)。収まる場合は普通に左詰めで描画するだけで、アニメーションは
     * 一切発生しない。スクロール位置は現在時刻だけから計算するので、行ごとの状態を覚える必要はない。
     */
    public static void drawMarqueeText(GuiGraphicsExtractor context, Font font, String text, int x, int y, int maxWidth, int color) {
        int textWidth = Fonts.gui().width(font, text);
        if (textWidth <= maxWidth) {
            Fonts.gui().drawText(context, font, text, x, y, color);
            return;
        }
        int overflow = textWidth - maxWidth;
        long scrollMs = Math.max(400, overflow * MARQUEE_PX_PER_MS_DIVISOR);
        long half = MARQUEE_PAUSE_MS + scrollMs;
        long t = System.currentTimeMillis() % (half * 2);
        float phase;
        if (t < MARQUEE_PAUSE_MS) {
            phase = 0f;
        } else if (t < half) {
            phase = (t - MARQUEE_PAUSE_MS) / (float) scrollMs;
        } else if (t < half + MARQUEE_PAUSE_MS) {
            phase = 1f;
        } else {
            phase = 1f - (t - half - MARQUEE_PAUSE_MS) / (float) scrollMs;
        }
        int scrollX = Math.round(overflow * phase);
        context.enableScissor(x, y - 2, x + maxWidth, y + Fonts.gui().height(font) + 2);
        Fonts.gui().drawText(context, font, text, x - scrollX, y, color);
        context.disableScissor();
    }

    /**
     * 「ラベル: 値」の値部分は常に右側の固定位置に表示し(数値が動くと読みづらいため)、
     * 収まらない時はラベル部分だけがピンポンスクロールする(値は動かない)。全体が収まる時は
     * 単純に連結して描画するだけで、アニメーションは発生しない。
     */
    public static void drawLabelWithFixedValue(GuiGraphicsExtractor context, Font font, String label, String valueText, int x, int y, int maxWidth, int color) {
        int fullWidth = Fonts.gui().width(font, label + valueText);
        if (fullWidth <= maxWidth) {
            Fonts.gui().drawText(context, font, label + valueText, x, y, color);
            return;
        }
        int valueWidth = Fonts.gui().width(font, valueText);
        int labelMaxWidth = Math.max(10, maxWidth - valueWidth - MARQUEE_VALUE_GAP);
        drawMarqueeText(context, font, label, x, y, labelMaxWidth, color);
        Fonts.gui().drawText(context, font, valueText, x + labelMaxWidth + MARQUEE_VALUE_GAP, y, color);
    }

    /**
     * Integer設定用のスライダーを描画する(トラック全体を薄く塗り、現在値までを塗り分ける)。
     * 色は全て呼び出し側で合成済みのものを渡す(テーマカラー/フェード計算は画面側の責務)。
     * valueFormatはnull可(nullなら生のint値をそのまま表示)。
     */
    public static void renderSlider(GuiGraphicsExtractor context, Font font, int panelX, int rowY, int rowWidth, int rowHeight,
                                     IntSetting setting, String label, IntFunction<String> valueFormat,
                                     int trackBgColor, int trackFilledColor, int outlineColor, int labelColor) {
        int trackX = panelX + SLIDER_MARGIN;
        int trackWidth = rowWidth - SLIDER_MARGIN * 2;
        int trackY = rowY + rowHeight - SLIDER_MARGIN - SLIDER_TRACK_HEIGHT;

        float frac = (setting.getValue() - setting.getMin()) / (float) (setting.getMax() - setting.getMin());
        frac = Math.max(0f, Math.min(1f, frac));
        int filledWidth = Math.round(trackWidth * frac);

        context.fill(trackX, trackY, trackX + trackWidth, trackY + SLIDER_TRACK_HEIGHT, trackBgColor);
        context.fill(trackX, trackY, trackX + filledWidth, trackY + SLIDER_TRACK_HEIGHT, trackFilledColor);
        renderOutline(context, trackX, trackY, trackWidth, SLIDER_TRACK_HEIGHT, outlineColor);

        String valueText = ": " + (valueFormat != null ? valueFormat.apply(setting.getValue()) : String.valueOf(setting.getValue()));
        drawLabelWithFixedValue(context, font, label, valueText, panelX + 15, rowY + SLIDER_LABEL_Y_OFFSET, rowWidth - 20, labelColor);
    }

    /** マウスX座標からスライダーの値を計算してSettingに反映する。panelXは対象スライダーが属する行/列のX座標。 */
    public static void updateSliderValue(IntSetting setting, int panelX, double mouseX, int rowWidth) {
        int trackX = panelX + SLIDER_MARGIN;
        int trackWidth = rowWidth - SLIDER_MARGIN * 2;
        float frac = (float) ((mouseX - trackX) / trackWidth);
        frac = Math.max(0f, Math.min(1f, frac));
        int value = Math.round(setting.getMin() + frac * (setting.getMax() - setting.getMin()));
        setting.setValue(value);
    }

    // EnumSetting<E extends Enum<E> & Id>のような自己参照バウンドは、ローカル変数
    // EnumSetting<?>に対してes.setValue(es.next())と直接書くとjavacがes.next()とes.setValue()を
    // 別々のキャプチャとして扱い失敗することがあるため、呼び出しごとに型変数Eを1つ固定できる
    // ジェネリックメソッドを経由する(標準的な回避策)。巡回はドロップダウンと同じ表示順(A-Z)で行う。
    public static <E extends Enum<E> & EnumSetting.Id> void cycleNext(EnumSetting<E> es) {
        es.setValue(es.shiftInDisplayOrder(1));
    }

    public static <E extends Enum<E> & EnumSetting.Id> void cyclePrevious(EnumSetting<E> es) {
        es.setValue(es.shiftInDisplayOrder(-1));
    }

    /** ドロップダウンから直接選ばれた選択肢を反映する(cycleNextと同じくEを1つ固定するため経由)。 */
    public static <E extends Enum<E> & EnumSetting.Id> void selectOption(EnumSetting<E> es, int index) {
        E[] options = es.getOptions();
        if (index >= 0 && index < options.length) es.setValue(options[index]);
    }

    /** モジュールの設定をデフォルトに戻す。 */
    public static void resetModuleSettings(Module m) {
        for (Setting<?> setting : m.getSettings()) {
            setting.resetToDefault();
        }
    }

    /**
     * fill+hover+輪郭+ラベルの1行で完結する小さいボタン(左下固定のGUI Reset/HudEditor/HUD Reset等)。
     * 色は全て呼び出し側で合成済みのものを渡す。
     */
    public static void renderButton(GuiGraphicsExtractor context, Font font, int bx, int by, int bw, int bh,
                                     String label, boolean hover, int bgColor, int hoverColor, int outlineColor, int labelColor) {
        context.fill(bx, by, bx + bw, by + bh, bgColor);
        if (hover) {
            context.fill(bx, by, bx + bw, by + bh, hoverColor);
        }
        renderOutline(context, bx, by, bw, bh, outlineColor);
        Fonts.gui().drawText(context, font, label, bx + 4, by + 3, labelColor);
    }

    // 設定パネルの1行の中に収まるボタンの余白。行内ボタン同士で寸法が食い違わないよう、
    // ここを唯一の定義にする。
    public static final int ROW_BUTTON_MARGIN_X = 6;
    public static final int ROW_BUTTON_MARGIN_Y = 2;

    /** 行(panelX, rowY, panelWidth×rowHeight)の中に収まるボタンの矩形 {x, y, w, h}。当たり判定にもこれを使う。 */
    public static int[] rowButtonRect(int panelX, int rowY, int panelWidth, int rowHeight) {
        return new int[]{panelX + ROW_BUTTON_MARGIN_X, rowY + ROW_BUTTON_MARGIN_Y,
                panelWidth - ROW_BUTTON_MARGIN_X * 2, rowHeight - ROW_BUTTON_MARGIN_Y * 2};
    }

    /**
     * rowButtonRect()の矩形に、塗り+ホバー+輪郭+中央寄せラベルを描く。色は全て呼び出し側で合成済みのものを渡す。
     * ラベルが幅に収まらない時だけ、行の他のラベルと同じくスクロール表示にする。
     */
    public static void renderRowButton(GuiGraphicsExtractor context, Font font, int[] rect, String label, boolean hover,
                                        int bgColor, int hoverColor, int outlineColor, int labelColor) {
        int bx = rect[0], by = rect[1], bw = rect[2], bh = rect[3];
        context.fill(bx, by, bx + bw, by + bh, bgColor);
        if (hover) {
            context.fill(bx, by, bx + bw, by + bh, hoverColor);
        }
        renderOutline(context, bx, by, bw, bh, outlineColor);

        int textWidth = Fonts.gui().width(font, label);
        int ty = by + (bh - Fonts.gui().height(font)) / 2 + 1;
        if (textWidth <= bw - 8) {
            Fonts.gui().drawText(context, font, label, bx + (bw - textWidth) / 2, ty, labelColor);
        } else {
            drawMarqueeText(context, font, label, bx + 4, ty, bw - 8, labelColor);
        }
    }
}
