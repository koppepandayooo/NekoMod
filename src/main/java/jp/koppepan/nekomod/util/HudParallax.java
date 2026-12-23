package jp.koppepan.nekomod.util;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.client.HudModule;
import jp.koppepan.nekomod.manager.ModuleManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;

/**
 * HUDモジュールのParallax設定: 視点を動かすとNekoModのHUD要素が慣性で少し遅れてずれ、すぐに元の位置へ
 * 戻る(カメラを振った方向と逆へ、画面内の景色と同じ向きに流れる)。1.18.2-fabricと同じ仕組み。
 *
 * 毎フレーム、視点の回転量(前フレームとのyaw/pitchの差)に比例した分だけHUD全体をずらし、そのずれを
 * 指数関数的に0へ戻す(フレームレートに依存しない減衰)。ずれ幅には上限を付けて、振り向いた瞬間に
 * HUDが画面外へ飛ばないようにしている。描画はGuiGraphicsExtractorの2D行列(pose)の平行移動。
 * poseを使わず画面座標で描く物は、renderOffsetX/Y()を足して合わせる。
 *
 * 動かすのはHUDカテゴリのモジュールだけ。
 * Override設定がONの時は、HudParallaxMixinがバニラのHUDもHud#extractRenderStateごとずらす。その間はNekoModの
 * HUDモジュールも既にずれた中で描かれるので個別には動かさず、逆に動かしたくない物(HUD以外のモジュール・通知・
 * 照準・画面全体を覆う表示・睡眠中の暗転)はpushFixed()でずれを打ち消す。
 */
public final class HudParallax {
    // 視点1°あたりのずれ(px、強さ5の時)
    private static final float PIXELS_PER_DEGREE = 0.35f;
    // 戻る速さ(1/秒)。大きいほど早く戻る
    private static final float RETURN_SPEED = 8.0f;
    // ずれ幅の上限(px、強さ5の時)
    private static final float MAX_OFFSET = 10.0f;

    // 今のずれ(GUI座標のpx)
    private static float offsetX = 0f;
    private static float offsetY = 0f;

    private static float lastYaw = Float.NaN;
    private static float lastPitch = Float.NaN;
    private static long lastFrameNanos = 0L;
    private static boolean active = false;
    private static boolean override = false;

    private HudParallax() {}

    /** 毎フレーム、HUDを描く前に1回呼ぶ。今フレームのずれを計算する。 */
    public static void update(boolean editingHud) {
        Minecraft mc = Minecraft.getInstance();
        Module m = ModuleManager.INSTANCE.getModuleByName("HUD");
        active = m instanceof HudModule hud && hud.parallax.getValue() && mc.player != null
                // HudEditorでドラッグしている間は、見た目と当たり判定がずれないよう止める
                && !editingHud;
        override = active && ((HudModule) m).parallaxOverride.getValue();
        long now = System.nanoTime();
        if (!active) {
            offsetX = 0f;
            offsetY = 0f;
            lastYaw = Float.NaN;
            lastFrameNanos = now;
            return;
        }

        float strength = ((HudModule) m).parallaxStrength.getValue() / 5.0f;
        float yaw = mc.player.getYRot();
        float pitch = mc.player.getXRot();
        float dt = lastFrameNanos == 0L ? 0f : Math.min(0.1f, (now - lastFrameNanos) / 1_000_000_000f);
        lastFrameNanos = now;
        if (!Float.isNaN(lastYaw)) {
            float dYaw = Mth.wrapDegrees(yaw - lastYaw);
            float dPitch = pitch - lastPitch;
            // 右を向く(yaw増)と景色は左へ流れるのでHUDも左へ、下を向く(pitch増)と景色は上へ流れるのでHUDも上へ
            offsetX -= dYaw * PIXELS_PER_DEGREE * strength;
            offsetY -= dPitch * PIXELS_PER_DEGREE * strength;
        }
        lastYaw = yaw;
        lastPitch = pitch;

        float decay = (float) Math.exp(-RETURN_SPEED * dt);
        offsetX *= decay;
        offsetY *= decay;
        float max = MAX_OFFSET * strength;
        offsetX = Math.clamp(offsetX, -max, max);
        offsetY = Math.clamp(offsetY, -max, max);
        if (Math.abs(offsetX) < 0.01f) offsetX = 0f;
        if (Math.abs(offsetY) < 0.01f) offsetY = 0f;
    }

    /** HUDモジュール1つを描く前に呼ぶ。ずれがあれば2D行列を平行移動する(戻り値をpop()へ渡す)。 */
    public static boolean push(GuiGraphicsExtractor context) {
        // Override中はバニラのHUDごと既にずれているので、二重にずらさない
        if (!active || override) return false;
        return translate(context, offsetX, offsetY);
    }

    /** Override中だけ、バニラのHUD全体(Hud#extractRenderState)をずらす。 */
    public static boolean pushVanilla(GuiGraphicsExtractor context) {
        if (!override) return false;
        return translate(context, offsetX, offsetY);
    }

    /** Override中だけ、ずれを打ち消して固定位置で描く(HUD以外のモジュール・通知・照準・全面オーバーレイ用)。 */
    public static boolean pushFixed(GuiGraphicsExtractor context) {
        if (!override) return false;
        return translate(context, -offsetX, -offsetY);
    }

    private static boolean translate(GuiGraphicsExtractor context, float x, float y) {
        if (x == 0f && y == 0f) return false;
        context.pose().pushMatrix();
        context.pose().translate(x, y);
        return true;
    }

    public static void pop(GuiGraphicsExtractor context, boolean pushed) {
        if (pushed) context.pose().popMatrix();
    }

    /** poseを使わず画面座標で描く物(GuiGraphicsExtractor#entity)用。HUDモジュールがずれている分。 */
    public static int renderOffsetX() { return active ? Math.round(offsetX) : 0; }
    public static int renderOffsetY() { return active ? Math.round(offsetY) : 0; }
}
