package jp.koppepan.nekomod.features.gui.rows;

import jp.koppepan.nekomod.features.setting.EnumSetting;
import jp.koppepan.nekomod.util.Fonts;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.function.IntUnaryOperator;

/**
 * CHOICE行を右クリックした時に開く、選択肢を全部並べたドロップダウン。選択肢が多い設定を
 * 左右クリックで1つずつ回すのが辛いため、一覧から直接選べるようにしたもの。
 * ClickGUIScreen/HudEditorScreenの両方で同じ仕組みを使うため、状態(どのEnumSettingが開いているか)+
 * ジオメトリ計算+描画+クリック判定をここに切り出した。ただし「今どのCHOICE行が対象か」を
 * 実際の行一覧(LayoutRow/Row、画面ごとに型が違う)から探す部分だけは各画面側に残す。
 */
public final class EnumDropdown {
    public static final int OPTION_ROW_HEIGHT = 12;

    // 右クリックで選択肢一覧を開けることを示すインジケーター。横並びの「...」だと「テキストが
    // 省略されている」という意味と紛らわしいため、いわゆるkebabメニューのように縦に並んだ
    // 3つの小さい点を自前描画する(Minecraftのビットマップフォントに「⋮」のグリフが無く
    // 文字では豆腐表示になりかねないため、文字ではなくfill()で描く)。
    private static final int INDICATOR_DOT_SIZE = 1;
    private static final int INDICATOR_DOT_GAP = 2;
    public static final int INDICATOR_WIDTH = INDICATOR_DOT_SIZE;
    public static final int INDICATOR_HEIGHT = INDICATOR_DOT_SIZE * 3 + INDICATOR_DOT_GAP * 2;

    private final long durationMs;
    private EnumSetting<?> setting = null;
    private boolean open = false;
    private long animStart = 0;

    public EnumDropdown(long durationMs) {
        this.durationMs = durationMs;
    }

    /** 対象のCHOICE行を右クリックした時に呼ぶ(同じ行をもう一度右クリックしたら閉じる)。 */
    public void toggle(EnumSetting<?> es) {
        if (setting == es && open) {
            close();
            return;
        }
        setting = es;
        open = true;
        animStart = System.currentTimeMillis();
    }

    /** アニメーションを伴って閉じる(既に閉じていれば何もしない)。 */
    public void close() {
        if (!open) return;
        open = false;
        animStart = System.currentTimeMillis();
    }

    /** 対象の行自体が(スクロール等で)描画されなくなった時に呼ぶ、アニメーション無しの即時クローズ。 */
    public void forceClose() {
        open = false;
    }

    /** 閉じるアニメーションが終わり切った後、対象の記憶自体を手放す。 */
    public void forget() {
        setting = null;
    }

    public boolean isOpen() {
        return open;
    }

    public EnumSetting<?> current() {
        return setting;
    }

    public boolean isOpenFor(EnumSetting<?> es) {
        return setting == es && open;
    }

    /** 0.0(閉じきり)〜1.0(開ききり)。設定パネルの展開と同じ時間ベースの進み方。 */
    public float progress() {
        long elapsed = System.currentTimeMillis() - animStart;
        float t = Math.min(1f, elapsed / (float) durationMs);
        return open ? t : 1f - t;
    }

    /**
     * ドロップダウンの矩形{x, y, w, fullHeight, 上側に出しているか(1/0)}。通常は行の下に出すが、
     * 画面下端に収まらない場合は行の上へ回す。
     */
    public static int[] computeBounds(int rowX, int rowY, int rowWidth, int rowHeight, int optionCount, int screenHeight) {
        int h = optionCount * OPTION_ROW_HEIGHT;
        int y = rowY + rowHeight;
        int flipped = 0;
        if (y + h > screenHeight) {
            y = Math.max(0, rowY - h);
            flipped = 1;
        }
        return new int[]{rowX, y, rowWidth, h, flipped};
    }

    /**
     * 現在アニメーション中の見えている範囲{x, 見えている上端, w, 見えている高さ, 全体の上端}。
     * 下に出す時は上から、上に出す時は下から迫り出すように、伸びる向きを変えている。
     */
    public static int[] computeVisibleRect(int[] bounds, float progress) {
        int fullHeight = bounds[3];
        int visibleHeight = Math.max(1, Math.round(fullHeight * progress));
        int visibleTop = bounds[4] == 1 ? bounds[1] + (fullHeight - visibleHeight) : bounds[1];
        return new int[]{bounds[0], visibleTop, bounds[2], visibleHeight, bounds[1]};
    }

    /**
     * ドロップダウンの中身(背景+輪郭+選択肢一覧)を描画する。色は全て呼び出し側で合成済みのものを渡す。
     * selectedColorAtだけは選択中の項目のバー+文字色を求める関数(optionYを受け取る、テーマカラーの
     * 行ごとの位相ずらし(Gradient)に対応するため。位相を使わない画面はoptionYを無視してよい)。
     */
    public static void render(GuiGraphicsExtractor context, Font font, EnumSetting<?> enumSetting, int[] visibleRect,
                               int mouseX, int mouseY, int backgroundColor, int outlineColor, int hoverColor,
                               int normalTextColor, IntUnaryOperator selectedColorAt) {
        int x = visibleRect[0], visibleTop = visibleRect[1], w = visibleRect[2], visibleHeight = visibleRect[3], fullTop = visibleRect[4];

        context.fill(x, visibleTop, x + w, visibleTop + visibleHeight, backgroundColor);
        RowSupport.renderOutline(context, x, visibleTop, w, visibleHeight, outlineColor);

        // 項目自体は最終位置に固定で描き、見えている範囲だけを切り出すことで「せり出してくる」ように見せる。
        context.enableScissor(x, visibleTop, x + w, visibleTop + visibleHeight);
        int selected = selectedIndex(enumSetting);
        int[] order = enumSetting.displayOrder();
        for (int slot = 0; slot < order.length; slot++) {
            int option = order[slot];
            int optionY = fullTop + slot * OPTION_ROW_HEIGHT;
            boolean hover = mouseX >= x && mouseX <= x + w
                    && mouseY >= optionY && mouseY < optionY + OPTION_ROW_HEIGHT
                    && mouseY >= visibleTop && mouseY < visibleTop + visibleHeight;
            if (hover) {
                context.fill(x, optionY, x + w, optionY + OPTION_ROW_HEIGHT, hoverColor);
            }
            boolean isSelected = option == selected;
            if (isSelected) {
                // 選択中の項目は左端のバー+テーマカラーの文字で示す(TabGuiの選択行と同じ考え方)。
                context.fill(x, optionY, x + 2, optionY + OPTION_ROW_HEIGHT, selectedColorAt.applyAsInt(optionY));
            }
            int textColor = isSelected ? selectedColorAt.applyAsInt(optionY) : normalTextColor;
            Fonts.gui().drawText(context, font, optionLabel(enumSetting, option), x + 8, optionY + 2, textColor);
        }
        context.disableScissor();
    }

    /** (x, y)を左上として、縦3点のインジケーターアイコンを描く。 */
    public static void renderIndicator(GuiGraphicsExtractor context, int x, int y, int color) {
        for (int i = 0; i < 3; i++) {
            int dotY = y + i * (INDICATOR_DOT_SIZE + INDICATOR_DOT_GAP);
            context.fill(x, dotY, x + INDICATOR_DOT_SIZE, dotY + INDICATOR_DOT_SIZE, color);
        }
    }

    /** @return クリック位置がドロップダウンの中身の上にあれば、その選択肢のスロット番号(displayOrder上の添字)。範囲外ならnull。 */
    public static Integer slotAt(int[] visibleRect, double mouseX, double mouseY) {
        int x = visibleRect[0], visibleTop = visibleRect[1], w = visibleRect[2], visibleHeight = visibleRect[3], fullTop = visibleRect[4];
        if (mouseX >= x && mouseX <= x + w && mouseY >= visibleTop && mouseY < visibleTop + visibleHeight) {
            return (int) ((mouseY - fullTop) / OPTION_ROW_HEIGHT);
        }
        return null;
    }

    private static String optionLabel(EnumSetting<?> es, int index) {
        return es.getOptions()[index].toString();
    }

    private static int selectedIndex(EnumSetting<?> es) {
        Object[] options = es.getOptions();
        for (int i = 0; i < options.length; i++) {
            if (options[i] == es.getValue()) return i;
        }
        return -1;
    }
}
