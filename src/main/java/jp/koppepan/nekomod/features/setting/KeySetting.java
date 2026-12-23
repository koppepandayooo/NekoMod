package jp.koppepan.nekomod.features.setting;

import com.google.gson.JsonObject;

/**
 * モジュール自身のON/OFFキー(Module#keyBind)とは別に、モジュール内の個別機能に
 * キーバインドを持たせたい場合に使う。
 * ClickGUIScreen側はBoolSetting/IntSetting等と同じく、getSettings()に含めるだけで
 * 自動的に「クリックして次のキー入力を待つ」行として表示・保存される。
 */
public class KeySetting extends Setting<Integer> {

    public KeySetting(String name, int defaultValue) {
        super(name, defaultValue);
    }

    @Override
    public void save(JsonObject json) {
        json.addProperty(getName(), getValue());
    }

    @Override
    public void load(JsonObject json) {
        if (json.has(getName())) setValue(json.get(getName()).getAsInt());
    }
}
