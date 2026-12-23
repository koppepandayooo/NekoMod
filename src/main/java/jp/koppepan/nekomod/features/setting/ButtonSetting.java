package jp.koppepan.nekomod.features.setting;

import com.google.gson.JsonObject;

/**
 * 押すとアクションを1回実行するだけのボタン行。値は持たず、設定ファイルにも保存しない。
 * ClickGUIでは通常のチェックボックスではなく、押せるボタンとして描画される。
 * GroupSetting/FeatureSettingと同じくGUI側の配線(boolSetting枠)を流用するためBoolSettingを継承しているが、
 * getValue()は使わない。GUI側でBoolSettingを判定する所では、必ずこのクラスを先に判定すること。
 * (現状ボタンとして描画できるのはClickGUIScreenのみ。HudEditorScreenは行を出さずに読み飛ばす)
 */
public class ButtonSetting extends BoolSetting {
    private final Runnable action;

    public ButtonSetting(String name, Runnable action) {
        super(name, false);
        this.action = action;
    }

    public void press() {
        action.run();
    }

    @Override
    public void save(JsonObject json) {
    }

    @Override
    public void load(JsonObject json) {
    }
}
