package jp.koppepan.nekomod.util;

/**
 * ModelPartMixinがModelPartへ生やすスケール設定の窓口(ダックタイピング用、
 * mixinパッケージ内だと直接参照できないためutilに置く)。ModelPartインスタンスをこの型にキャストすると呼べる。
 * 1.18.2のModelPartには26.4版のようなxScale/yScale/zScaleが無いため自前で持つ。
 */
public interface ScalableModelPart {
    void nekomod$setScale(float scale);
}
