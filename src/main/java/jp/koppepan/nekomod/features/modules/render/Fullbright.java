package jp.koppepan.nekomod.features.modules.render;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.ModuleCategory;

/**
 * 画面の明るさを最大にする(KoppeModのFullbrightを参考)。
 * 1.18.2ではGameOptions.gammaがdoubleの生フィールドなので、範囲外の値を直接書き込む。
 * ON時は2.5秒かけて徐々に明るくなり、OFF時は元のガンマへ戻す。
 */
public class Fullbright extends Module {

    // 1.18.2のgammaは0〜1スケールではなく生の値で、1000まで上げると完全に明るくなる
    // (KoppeMod 1.18.2版と同じ値)。
    private static final double TARGET_GAMMA = 1000.0;
    private static final long TRANSITION_MS = 2500L;

    private double startGamma = 0.5;
    private long transitionStartMs = 0L;

    public Fullbright() {
        super("Fullbright", "Makes the game fully bright.", ModuleCategory.RENDER);
    }

    @Override
    public void onEnable() {
        startGamma = mc.options.gamma;
        transitionStartMs = System.currentTimeMillis();
    }

    @Override
    public void onDisable() {
        mc.options.gamma = startGamma;
    }

    @Override
    public void onTick() {
        long elapsed = System.currentTimeMillis() - transitionStartMs;
        float t = Math.min(1f, elapsed / (float) TRANSITION_MS);
        float eased = (float) Math.log10(1.0 + 9.0 * t);
        // gammaは知覚的に非線形なので、対数スケールで補間して低い範囲により多くの時間を使う。
        // startGammaが0以下だとlogが定義できないため下限を設ける。
        double logStart = Math.log(Math.max(startGamma, 0.1));
        double logEnd = Math.log(TARGET_GAMMA);
        mc.options.gamma = Math.exp(logStart + (logEnd - logStart) * eased);
    }
}
