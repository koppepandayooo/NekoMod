package jp.koppepan.nekomod.util;

/**
 * CustomFontRendererへ渡す、フォントの見た目を決める設定一式(Fontモジュールの設定のスナップショット)。
 * グリフアトラスを作り直す必要があるもの(name/size/bold/italic/antialias)はequals()で比較して、
 * 変わった時だけラスタライズし直す。spacing/shadow/yOffsetはグリフ自体は変えない(描画時に足すだけ)。
 */
public record FontSpec(String name, int size, boolean bold, boolean italic, boolean antialias,
                       int spacing, boolean shadow, int yOffset) {

    /** グリフのラスタライズ結果(=アトラスの中身)を左右する項目が同じか。 */
    public boolean sameGlyphs(FontSpec other) {
        return other != null
                && name.equals(other.name)
                && size == other.size
                && bold == other.bold
                && italic == other.italic
                && antialias == other.antialias;
    }
}
