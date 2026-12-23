package jp.koppepan.nekomod.features.setting;

import com.google.gson.JsonObject;

import java.util.function.IntFunction;

public class IntSetting extends Setting<Integer> {
    private final int min;
    private final int max;
    private final boolean hasRange;
    private IntFunction<String> displayFormat;

    /** 範囲なし(スライダーではなく、HUD座標やハイスコアのような内部値の保存に使う)。 */
    public IntSetting(String name, int defaultValue) {
        this(name, defaultValue, 0, 0, false);
    }

    /** 範囲あり。ClickGUIではスライダーとして表示される。 */
    public IntSetting(String name, int defaultValue, int min, int max) {
        this(name, defaultValue, min, max, true);
    }

    private IntSetting(String name, int defaultValue, int min, int max, boolean hasRange) {
        super(name, defaultValue);
        this.min = min;
        this.max = max;
        this.hasRange = hasRange;
    }

    public int getMin() {
        return min;
    }

    public int getMax() {
        return max;
    }

    public boolean hasRange() {
        return hasRange;
    }

    /**
     * スライダーの値表示を生の整数以外に変換したい場合に使う(例: 0.1秒単位の内部値→「3.0s」、
     * パーセント表記→「50%」)。ClickGUIScreen/HudEditorScreenの汎用スライダー描画がこれを使う。
     */
    public IntSetting format(IntFunction<String> displayFormat) {
        this.displayFormat = displayFormat;
        return this;
    }

    public IntFunction<String> getDisplayFormat() {
        return displayFormat;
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
