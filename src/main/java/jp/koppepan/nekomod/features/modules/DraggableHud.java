package jp.koppepan.nekomod.features.modules;

/**
 * チャット画面を開いている間、マウスドラッグで位置を動かせるHUD要素であることを示す。
 * 実装側は自分の位置を Setting&lt;Integer&gt; として持ち、ここでは読み書きの窓口だけを提供する。
 *
 * getHudX/getHudY はスクリーンサイズを受け取れるようにしてある。中央寄せなどを
 * デフォルト位置にしているモジュールが、実際に描画される座標をそのままドラッグ判定にも
 * 使えるようにするため。
 */
public interface DraggableHud {
    /** 現在の設定でHudEditorから移動できるか。自動追従中のHUDはfalseを返せる。 */
    default boolean isHudDraggable() { return true; }

    int getHudX(int screenWidth, int screenHeight);
    int getHudY(int screenWidth, int screenHeight);
    int getHudWidth();
    int getHudHeight();
    void setHudPos(int x, int y);

    /** 位置設定をデフォルトに戻す(HUD Resetボタンから呼ばれる)。 */
    void resetHudPos();
}
