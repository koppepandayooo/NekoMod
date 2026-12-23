package jp.koppepan.nekomod.features.setting;

import com.google.gson.JsonObject;

/** Two-ended integer slider value with an ordered inclusive range. */
public final class IntRangeSetting extends Setting<IntRangeSetting.Range> {
    public record Range(int lower, int upper) {}

    private final int min;
    private final int max;

    public IntRangeSetting(String name, int defaultLower, int defaultUpper, int min, int max) {
        super(name, normalized(defaultLower, defaultUpper, min, max));
        this.min = Math.min(min, max);
        this.max = Math.max(min, max);
    }

    public int getMin() { return min; }
    public int getMax() { return max; }
    public int lower() { return getValue().lower(); }
    public int upper() { return getValue().upper(); }

    public void setLower(int value) {
        super.setValue(new Range(Math.min(clamp(value), upper()), upper()));
    }

    public void setUpper(int value) {
        super.setValue(new Range(lower(), Math.max(clamp(value), lower())));
    }

    @Override
    public void setValue(Range value) {
        if (value == null) return;
        super.setValue(normalized(value.lower(), value.upper(), min, max));
    }

    @Override
    public void save(JsonObject json) {
        JsonObject range = new JsonObject();
        range.addProperty("lower", lower());
        range.addProperty("upper", upper());
        json.add(getName(), range);
    }

    @Override
    public void load(JsonObject json) {
        if (!json.has(getName()) || !json.get(getName()).isJsonObject()) return;
        JsonObject range = json.getAsJsonObject(getName());
        int lower = range.has("lower") ? range.get("lower").getAsInt() : lower();
        int upper = range.has("upper") ? range.get("upper").getAsInt() : upper();
        setValue(new Range(lower, upper));
    }

    private int clamp(int value) {
        return Math.max(min, Math.min(max, value));
    }

    private static Range normalized(int first, int second, int min, int max) {
        int floor = Math.min(min, max);
        int ceiling = Math.max(min, max);
        int a = Math.max(floor, Math.min(ceiling, first));
        int b = Math.max(floor, Math.min(ceiling, second));
        return new Range(Math.min(a, b), Math.max(a, b));
    }
}
