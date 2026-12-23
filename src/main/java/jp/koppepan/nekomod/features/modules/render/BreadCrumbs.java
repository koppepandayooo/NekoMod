package jp.koppepan.nekomod.features.modules.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.ModuleCategory;
import jp.koppepan.nekomod.features.setting.ColorSetting;
import jp.koppepan.nekomod.features.setting.IntSetting;
import jp.koppepan.nekomod.features.setting.Setting;
import jp.koppepan.nekomod.util.ThinLineRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/** 歩いた軌跡を一定時間残し、古い点からフェードアウトさせる。フックはLevelRendererMixin。 */
public class BreadCrumbs extends Module {

    private static final double MIN_DISTANCE_SQ = 0.01;

    public final IntSetting duration = new IntSetting("duration", 750, 100, 3000);
    public final IntSetting lineWidth = new IntSetting("lineWidth", 1, 1, 5);
    public final ColorSetting color = new ColorSetting(ColorSetting.Mode.GLOBAL, 64, 224, 160);

    private final Deque<Trace> traces = new ArrayDeque<>();

    public BreadCrumbs() {
        super("BreadCrumbs", "Shows a short fading trail behind you.", ModuleCategory.RENDER);
    }

    @Override
    public void onEnable() {
        traces.clear();
    }

    @Override
    public void onDisable() {
        traces.clear();
    }

    @Override
    public void onTick() {
        if (mc.player == null) return;

        double x = mc.player.getX();
        double y = mc.player.getY();
        double z = mc.player.getZ();
        Trace last = traces.peekLast();
        if (last == null || distanceSq(last, x, y, z) > MIN_DISTANCE_SQ) {
            traces.addLast(new Trace(x, y, z, System.currentTimeMillis()));
        }
    }

    private static double distanceSq(Trace trace, double x, double y, double z) {
        double dx = trace.x - x;
        double dy = trace.y - y;
        double dz = trace.z - z;
        return dx * dx + dy * dy + dz * dz;
    }

    public void submit(LevelRenderState state, SubmitNodeCollector queue) {
        if (!isEnabled() || traces.size() < 2) return;

        long now = System.currentTimeMillis();
        int durationMs = duration.getValue();
        traces.removeIf(trace -> now - trace.time > durationMs);
        if (traces.size() < 2) return;

        Vec3 camera = state.cameraRenderState.pos;
        float width = lineWidth.getValue();
        int rgb = color.currentRgb();
        float red = ((rgb >> 16) & 0xFF) / 255f;
        float green = ((rgb >> 8) & 0xFF) / 255f;
        float blue = (rgb & 0xFF) / 255f;

        List<Trace> ordered = new ArrayList<>(traces);
        Vec3 current = mc.player == null ? null
                : mc.player.getPosition(mc.getDeltaTracker().getGameTimeDeltaPartialTick(true));

        queue.submitCustomGeometry(new PoseStack(), ThinLineRenderer.getLayer(width), (pose, buffer) -> {
            for (int i = 1; i < ordered.size(); i++) {
                Trace from = ordered.get(i - 1);
                Trace to = ordered.get(i);
                float fade = 1.0f - ((now - to.time) / (float) durationMs);
                if (fade <= 0f) continue;

                renderLine(buffer, pose,
                        from.x - camera.x, from.y - camera.y, from.z - camera.z,
                        to.x - camera.x, to.y - camera.y, to.z - camera.z,
                        red, green, blue, Math.max(4 / 255f, fade), width);
            }

            if (current != null) {
                Trace latest = ordered.get(ordered.size() - 1);
                renderLine(buffer, pose,
                        latest.x - camera.x, latest.y - camera.y, latest.z - camera.z,
                        current.x - camera.x, current.y - camera.y, current.z - camera.z,
                        red, green, blue, 1.0f, width);
            }
        });
    }

    private static void renderLine(VertexConsumer buffer, PoseStack.Pose pose,
                                   double x1, double y1, double z1,
                                   double x2, double y2, double z2,
                                   float red, float green, float blue, float alpha, float width) {
        float nx = (float) (x2 - x1);
        float ny = (float) (y2 - y1);
        float nz = (float) (z2 - z1);
        float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (length > 0f) {
            nx /= length;
            ny /= length;
            nz /= length;
        }

        buffer.addVertex(pose, (float) x1, (float) y1, (float) z1)
                .setColor(red, green, blue, alpha)
                .setNormal(pose, nx, ny, nz)
                .setLineWidth(width);
        buffer.addVertex(pose, (float) x2, (float) y2, (float) z2)
                .setColor(red, green, blue, alpha)
                .setNormal(pose, nx, ny, nz)
                .setLineWidth(width);
    }

    @Override
    protected List<Setting<?>> createSettings() {
        List<Setting<?>> settings = new ArrayList<>(List.of(duration, lineWidth));
        settings.addAll(color.leafSettings());
        return settings;
    }

    @Override
    protected List<ColorSetting> createColorSettings() {
        return List.of(color);
    }

    private record Trace(double x, double y, double z, long time) {}
}
