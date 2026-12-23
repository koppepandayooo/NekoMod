package jp.koppepan.nekomod.features.modules.render;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.ModuleCategory;
import jp.koppepan.nekomod.mixin.OptionInstanceAccessor;
import net.minecraft.client.OptionInstance;

/**
 * 画面の明るさを最大にする(KoppeModのFullbrightを参考)。
 * ガンマ設定の上限(1.0)では足りないため、Accessor経由で範囲外の値を直接書き込む。
 * ON時は2.5秒かけて徐々に明るくなり、OFF時は元のガンマへ戻す。
 */
public class Fullbright extends Module {

    private static final float TARGET_GAMMA = 16.0f;
    private static final long TRANSITION_MS = 2500L;

    private float startGamma = 0.5f;
    private long transitionStartMs = 0L;

    public Fullbright() {
        super("Fullbright", "Makes the game fully bright.", ModuleCategory.RENDER);
    }

    @Override
    public void onEnable() {
        startGamma = currentGamma();
        transitionStartMs = System.currentTimeMillis();
    }

    @Override
    public void onDisable() {
        setGamma(startGamma);
    }

    @Override
    public void onTick() {
        long elapsed = System.currentTimeMillis() - transitionStartMs;
        float t = Math.min(1f, elapsed / (float) TRANSITION_MS);
        float eased = (float) Math.log10(1.0 + 9.0 * t);
        setGamma(startGamma + (TARGET_GAMMA - startGamma) * eased);
    }

    private float currentGamma() {
        Double value = mc.options.gamma().get();
        return value != null ? value.floatValue() : 0.5f;
    }

    @SuppressWarnings("unchecked")
    private void setGamma(float value) {
        OptionInstance<Double> gamma = mc.options.gamma();
        ((OptionInstanceAccessor<Double>) (Object) gamma).nekomod$setValue((double) value);
    }
}
