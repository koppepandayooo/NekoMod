package jp.koppepan.nekomod.features.setting;

import com.google.gson.JsonObject;

public class BoolSetting extends Setting<Boolean> {
    public BoolSetting(String name, boolean defaultValue) {
        super(name, defaultValue);
    }

    @Override
    public void save(JsonObject json) {
        json.addProperty(getName(), getValue());
    }

    @Override
    public void load(JsonObject json) {
        if (json.has(getName())) setValue(json.get(getName()).getAsBoolean());
    }
}
