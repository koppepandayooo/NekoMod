package jp.koppepan.nekomod.features.modules.render;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.ModuleCategory;
import jp.koppepan.nekomod.features.setting.BoolSetting;
import jp.koppepan.nekomod.features.setting.IntSetting;
import jp.koppepan.nekomod.features.setting.Setting;

import java.util.List;

/**
 * ズーム。HoldがONなら設定したキーを押している間だけ、OFFならモジュールが
 * ONの間ずっとズームする。FOV設定自体は書き換えず、GameRendererMixinが毎フレーム
 * applyFov()で滑らかに補間した値を返す。OFFに戻す時も滑らかに戻る。
 */
public class Zoom extends Module {

    public final BoolSetting hold = new BoolSetting("hold", true);
    public final IntSetting zoomFov = new IntSetting("zoomFov", 30, 5, 70);

    /** 0=通常FOV、1=ズームFOV。フレーム単位で追従する。 */
    private float progress = 0f;
    private long lastNanos = 0L;

    public Zoom() {
        super("Zoom", "Zooms in. Hold the key, or toggle the module.", ModuleCategory.RENDER);
    }

    /** Hold時はキー配置のキーを長押ししている間だけONになる(トグルしない)。 */
    @Override
    public boolean isHoldBind() { return hold.getValue(); }

    /** GameRenderer#getFovの戻り値にズームを掛ける。モジュールOFFでも戻り切るまで呼ばれる。 */
    public float applyFov(float vanillaFov) {
        long now = System.nanoTime();
        float dt = lastNanos == 0L ? 0f : Math.min((now - lastNanos) / 1_000_000_000f, 0.1f);
        lastNanos = now;

        float target = isEnabled() ? 1f : 0f;
        if (progress != target) {
            // フレームレートに依らない指数追従(約0.25秒でほぼ到達)
            progress += (target - progress) * (1f - (float) Math.exp(-dt * 12f));
            if (Math.abs(target - progress) < 0.001f) progress = target;
        }
        if (progress == 0f) return vanillaFov;
        return vanillaFov + (zoomFov.getValue() - vanillaFov) * progress;
    }

    @Override
    protected List<Setting<?>> createSettings() {
        return List.of(hold, zoomFov);
    }
}
