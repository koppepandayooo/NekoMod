package jp.koppepan.nekomod.features.setting;

/**
 * 色を持たない、折りたたみ可能なセクション見出し(複数設定をまとめて開閉するためのグループ)。
 * 値そのものは「展開されているか」を表すBooleanで、
 * 子Settingはこれをvisible()の条件にする(例: outlineWidth.visible(outlinePanel::getValue))。
 * BoolSettingと違い、ClickGUIでは通常のチェックボックスではなく見出し行として描画される。
 */
public class GroupSetting extends BoolSetting {
    public GroupSetting(String name) {
        super(name, false);
    }
}
