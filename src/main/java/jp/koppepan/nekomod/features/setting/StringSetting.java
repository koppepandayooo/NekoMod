package jp.koppepan.nekomod.features.setting;

import com.google.gson.JsonObject;

public class StringSetting extends Setting<String> {
    public StringSetting(String name, String defaultValue) {
        super(name, defaultValue);
    }

    @Override
    public void save(JsonObject json) {
        json.addProperty(getName(), getValue());
    }

    @Override
    public void load(JsonObject json) {
        if (json.has(getName())) setValue(json.get(getName()).getAsString());
    }
}
