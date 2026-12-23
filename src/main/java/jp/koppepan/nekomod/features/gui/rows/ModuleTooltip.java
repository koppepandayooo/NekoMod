package jp.koppepan.nekomod.features.gui.rows;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.util.Fonts;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.List;

/**
 * モジュール説明ツールチップの表示ロジック。同じモジュールをホバーし続けてTOOLTIP_DELAY_MS
 * (1秒)経ってから初めてフェードインし、ホバーが外れたらフェードアウトする。
 *
 * 「今マウスが乗っている対象(hoveredModule)」と「今ボックスに表示中の説明文の持ち主
 * (現在のcurrent())」を別々に管理する。表示中に別モジュールへホバーが移っても、現在の
 * 持ち主は完全に見えなくなる(alpha≈0)までそのまま据え置き、まず今の説明文をフェードアウトさせて
 * から切り替える。これをせずに即座に切り替えると、フェードアウトの最中に一瞬だけ次の
 * モジュールの説明文がちらつく(実際に踏んだ不具合)。
 * ClickGUIScreen/HudEditorScreenの両方で同じロジックだったため、画面1つにつき1インスタンス
 * 持たせる共有クラスとして切り出した。
 */
public final class ModuleTooltip {
    private static final long TOOLTIP_DELAY_MS = 1000;
    private static final float TOOLTIP_FADE_SPEED = 12f;

    private Module tooltipModule = null; // 現在ボックスに表示中(またはフェード中)の説明文の持ち主
    private Module tooltipLastHoverTarget = null; // 生のホバー対象(切り替わった瞬間の検知専用)
    private long tooltipHoverStart = 0;
    private float tooltipAlpha = 0f;
    private long tooltipLastFrameTime = System.currentTimeMillis();

    /** ホバー状態を1フレーム分進めてフェードアルファ(0..1)を返す。表示中の持ち主はcurrent()で取れる。 */
    public float update(Module hoveredModule) {
        long now = System.currentTimeMillis();
        float delta = (now - tooltipLastFrameTime) / 1000f;
        tooltipLastFrameTime = now;
        if (delta > 0.1f) delta = 0.1f;

        // 生のホバー対象が変わった瞬間だけ、そのモジュールをホバーし始めた時刻を記録する
        // (前フレームと同じ対象をホバーし続けている間はリセットしない)。
        if (hoveredModule != tooltipLastHoverTarget) {
            tooltipHoverStart = now;
            tooltipLastHoverTarget = hoveredModule;
        }

        boolean wantsToShow = hoveredModule != null && (now - tooltipHoverStart) >= TOOLTIP_DELAY_MS;
        Module desiredModule = wantsToShow ? hoveredModule : null;

        // 完全に見えなくなっている時だけ、表示中の説明文を安全に切り替える。
        if (tooltipAlpha <= 0.01f) {
            tooltipModule = desiredModule;
        }

        float target = (tooltipModule != null && tooltipModule == desiredModule) ? 1f : 0f;
        tooltipAlpha += (target - tooltipAlpha) * TOOLTIP_FADE_SPEED * delta;
        tooltipAlpha = Math.max(0f, Math.min(1f, tooltipAlpha));
        return tooltipAlpha;
    }

    /** 現在ボックスに表示中(またはフェード中)の説明文の持ち主(無ければnull)。 */
    public Module current() {
        return tooltipModule;
    }

    /**
     * モジュール説明用のツールチップを描画する。バニラの標準ツールチップ(紫がかったグラデーション)
     * ではなく、このGUIの他パネルと同じ見た目(黒背景+テーマカラーの縁取り)の長方形で表示する。
     * 色は全て呼び出し側で合成済みのものを渡す(テーマカラー/フェード計算は画面側の責務)。
     */
    public static void render(GuiGraphicsExtractor context, Font font, int screenWidth, int screenHeight,
                               List<String> lines, int mouseX, int mouseY, int boxColor, int outlineColor, int textColor) {
        int padding = 5;
        int lineHeight = Fonts.gui().height(font) + 2;

        int textWidth = 0;
        for (String line : lines) {
            textWidth = Math.max(textWidth, Fonts.gui().width(font, line));
        }
        int boxWidth = textWidth + padding * 2;
        int boxHeight = lines.size() * lineHeight + padding * 2 - 2;

        int x = mouseX + 12;
        int y = mouseY - 12;
        if (x + boxWidth > screenWidth) x = mouseX - boxWidth - 12;
        if (x < 0) x = 0;
        if (y + boxHeight > screenHeight) y = screenHeight - boxHeight - 4;
        if (y < 0) y = 0;

        context.fill(x, y, x + boxWidth, y + boxHeight, boxColor);
        RowSupport.renderOutline(context, x, y, boxWidth, boxHeight, outlineColor);

        int textY = y + padding;
        for (String line : lines) {
            Fonts.gui().drawText(context, font, line, x + padding, textY, textColor);
            textY += lineHeight;
        }
    }
}
