package jp.koppepan.nekomod.features.modules.render;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.ModuleCategory;
import jp.koppepan.nekomod.features.setting.EnumSetting;
import jp.koppepan.nekomod.features.setting.IntSetting;
import jp.koppepan.nekomod.features.setting.Setting;

import java.util.List;

/**
 * 雪/雨の雰囲気と、空の見た目だけの時刻固定。どちらもクライアント側の描画入力だけを
 * 差し替えるので、実際のサーバー天候・ワールド時刻には影響しない。
 * フックはWeatherRenderingMixin(天候、WorldRendererの天候描画)と
 * ClientWorldTimeMixin(時刻、World#getTimeOfDay)。
 */
public class Ambience extends Module {

    public enum Weather implements EnumSetting.Id {
        OFF("Off"), SNOW("Snow"), RAIN("Rain");

        private final String id;
        Weather(String id) { this.id = id; }
        @Override public String saveId() { return id; }
        @Override public String toString() { return id; }
    }

    public enum Time implements EnumSetting.Id {
        OFF("Off", -1), DAWN("Dawn", 0), NOON("Noon", 6000), SUNSET("Sunset", 12000), MIDNIGHT("Midnight", 18000);

        private final String id;
        private final int ticks;
        Time(String id, int ticks) { this.id = id; this.ticks = ticks; }
        @Override public String saveId() { return id; }
        @Override public String toString() { return id; }
    }

    public final EnumSetting<Weather> weather = new EnumSetting<>("weather", Weather.SNOW);
    // 降水強度がそのまま描画のアルファに使われるので、これで薄さを調整できる。
    public final IntSetting opacity = new IntSetting("opacity", 50, 10, 100)
            .visible(() -> weather.getValue() != Weather.OFF);
    public final EnumSetting<Time> time = new EnumSetting<>("time", Time.OFF);

    public Ambience() {
        super("Ambience", "Falling snow/rain atmosphere and a fake sky time (cosmetic only).", ModuleCategory.RENDER);
    }

    public boolean isWeatherOverrideEnabled() {
        return isEnabled() && weather.getValue() != Weather.OFF;
    }

    public boolean isSnowMode() { return weather.getValue() == Weather.SNOW; }

    public float intensity() { return opacity.getValue() / 100f; }

    public boolean isTimeOverrideEnabled() {
        return isEnabled() && time.getValue() != Time.OFF;
    }

    public int getTimeTicks() { return time.getValue().ticks; }

    @Override
    protected List<Setting<?>> createSettings() {
        return List.of(weather, opacity, time);
    }
}
