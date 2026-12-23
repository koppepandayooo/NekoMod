package jp.koppepan.nekomod.features.gui.rows;

/**
 * パネル(ClickGUIScreenのカテゴリー列、HudEditorScreenのHUDパネル)のタイトルバーを
 * つかんでドラッグ移動させるための、ドラッグ中の状態(掴んでいるか、掴んだ位置とパネル左上との
 * ズレ)だけを持つ小さいクラス。位置そのものの保存先(ClickGUIのIntSetting群)は画面側が持つ。
 * 1インスタンス=1パネルぶん。
 */
public final class PanelDrag {
    private boolean dragging = false;
    private int offsetX = 0;
    private int offsetY = 0;

    /** タイトルバーを掴んだ瞬間に呼ぶ。掴んだ位置とパネル左上(panelX, panelY)とのズレを覚えておく。 */
    public void start(double mouseX, double mouseY, int panelX, int panelY) {
        dragging = true;
        offsetX = (int) mouseX - panelX;
        offsetY = (int) mouseY - panelY;
    }

    public boolean isDragging() {
        return dragging;
    }

    /** 現在のマウスX座標から、パネルの新しい左上X座標を求める。 */
    public int x(int mouseX) {
        return mouseX - offsetX;
    }

    /** 現在のマウスY座標から、パネルの新しい左上Y座標を求める。 */
    public int y(int mouseY) {
        return mouseY - offsetY;
    }

    public void stop() {
        dragging = false;
    }
}
