package jp.koppepan.nekomod.util;

/** Fontモジュールのカスタムフォントを「どの文字に適用するか」の区分(それぞれFontモジュールのチェックボックスに対応)。 */
public enum FontScope {
    /** バニラのUI・チャット・ツールチップ等(Mixinが横取りする文字全般)。 */
    MINECRAFT,
    /** NekoModの自前画面(ClickGUI・HudEditorなど)。 */
    CLICKGUI,
    /** NekoModのHUD表示(Watermark・通知など)。 */
    HUD
}
