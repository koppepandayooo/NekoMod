package jp.koppepan.nekomod.features.setting;

/** 左クリックで有効化し、右クリックで子設定を展開する機能設定。 */
public class FeatureSetting extends BoolSetting {
    public FeatureSetting(String name, boolean defaultValue) {
        super(name, defaultValue);
    }
}
