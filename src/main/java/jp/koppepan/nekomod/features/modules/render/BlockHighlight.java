package jp.koppepan.nekomod.features.modules.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.ModuleCategory;
import jp.koppepan.nekomod.features.setting.BoolSetting;
import jp.koppepan.nekomod.features.setting.ColorSetting;
import jp.koppepan.nekomod.features.setting.EnumSetting;
import jp.koppepan.nekomod.features.setting.IntSetting;
import jp.koppepan.nekomod.features.setting.Setting;
import jp.koppepan.nekomod.util.ThinLineRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.BlockOutlineRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** 注視ブロックのバニラ枠線を色付き枠線・塗りつぶしへ差し替える。フックはLevelRendererMixin。 */
public class BlockHighlight extends Module {

    public enum Mode implements EnumSetting.Id {
        LINE("Line"), FILL("Fill"), BOTH("Both");

        private final String id;
        Mode(String id) { this.id = id; }
        @Override public String saveId() { return id; }
        @Override public String toString() { return id; }
    }

    public final EnumSetting<Mode> mode = new EnumSetting<>("mode", Mode.LINE);
    public final IntSetting alpha = new IntSetting("alpha", 100, 10, 100);
    public final IntSetting lineWidth = new IntSetting("lineWidth", 1, 1, 5).visible(() -> mode.getValue() != Mode.FILL);
    public final ColorSetting color = new ColorSetting(ColorSetting.Mode.GLOBAL, 64, 224, 160);
    public final BoolSetting throughWalls = new BoolSetting("throughWalls", true);

    public BlockHighlight() {
        super("BlockHighlight", "Replaces the selected block outline with a custom color.", ModuleCategory.RENDER);
    }

    public void submit(LevelRenderState state, SubmitNodeCollector queue) {
        BlockOutlineRenderState outlineState = state.blockOutlineRenderState;
        if (!isEnabled() || outlineState == null || outlineState.shape().isEmpty()) return;

        Vec3 camera = state.cameraRenderState.pos;
        AABB box = outlineState.shape().bounds()
                .move(outlineState.pos())
                .move(-camera.x, -camera.y, -camera.z);

        int rgb = color.currentRgb();
        float red = ((rgb >> 16) & 0xFF) / 255f;
        float green = ((rgb >> 8) & 0xFF) / 255f;
        float blue = (rgb & 0xFF) / 255f;

        Mode m = mode.getValue();
        if (m != Mode.FILL) {
            float width = lineWidth.getValue();
            float opacity = alpha.getValue() / 100f;
            var layer = throughWalls.getValue() ? ThinLineRenderer.getEspLayer(width) : ThinLineRenderer.getLayer(width);
            queue.submitCustomGeometry(new PoseStack(), layer,
                    (pose, buffer) -> drawBoxOutline(buffer, pose, box, red, green, blue, opacity, width));
        }

        if (m != Mode.LINE) {
            float fillOpacity = alpha.getValue() / 200f; // 塗りは線の半分の濃さ
            var fillLayer = throughWalls.getValue() ? ThinLineRenderer.getFillEspLayer() : ThinLineRenderer.getFillLayer();
            queue.submitCustomGeometry(new PoseStack(), fillLayer,
                    (pose, buffer) -> drawBoxFill(buffer, pose, box, red, green, blue, fillOpacity));
        }
    }

    private static void drawBoxOutline(VertexConsumer buffer, PoseStack.Pose pose, AABB box,
                                       float red, float green, float blue, float alpha, float width) {
        float x1 = (float) box.minX, y1 = (float) box.minY, z1 = (float) box.minZ;
        float x2 = (float) box.maxX, y2 = (float) box.maxY, z2 = (float) box.maxZ;

        line(buffer, pose, x1, y1, z1, x2, y1, z1, red, green, blue, alpha, width);
        line(buffer, pose, x1, y1, z1, x1, y2, z1, red, green, blue, alpha, width);
        line(buffer, pose, x1, y1, z1, x1, y1, z2, red, green, blue, alpha, width);
        line(buffer, pose, x2, y2, z2, x1, y2, z2, red, green, blue, alpha, width);
        line(buffer, pose, x2, y2, z2, x2, y1, z2, red, green, blue, alpha, width);
        line(buffer, pose, x2, y2, z2, x2, y2, z1, red, green, blue, alpha, width);
        line(buffer, pose, x1, y2, z1, x2, y2, z1, red, green, blue, alpha, width);
        line(buffer, pose, x1, y2, z1, x1, y2, z2, red, green, blue, alpha, width);
        line(buffer, pose, x2, y1, z1, x2, y2, z1, red, green, blue, alpha, width);
        line(buffer, pose, x2, y1, z1, x2, y1, z2, red, green, blue, alpha, width);
        line(buffer, pose, x1, y1, z2, x2, y1, z2, red, green, blue, alpha, width);
        line(buffer, pose, x1, y1, z2, x1, y2, z2, red, green, blue, alpha, width);
    }

    private static void drawBoxFill(VertexConsumer buffer, PoseStack.Pose pose, AABB box,
                                    float red, float green, float blue, float alpha) {
        float x1 = (float) box.minX, y1 = (float) box.minY, z1 = (float) box.minZ;
        float x2 = (float) box.maxX, y2 = (float) box.maxY, z2 = (float) box.maxZ;

        quad(buffer, pose, red, green, blue, alpha, x1, y1, z1, x2, y1, z1, x2, y1, z2, x1, y1, z2);
        quad(buffer, pose, red, green, blue, alpha, x1, y2, z1, x1, y2, z2, x2, y2, z2, x2, y2, z1);
        quad(buffer, pose, red, green, blue, alpha, x1, y1, z1, x1, y2, z1, x2, y2, z1, x2, y1, z1);
        quad(buffer, pose, red, green, blue, alpha, x1, y1, z2, x2, y1, z2, x2, y2, z2, x1, y2, z2);
        quad(buffer, pose, red, green, blue, alpha, x1, y1, z1, x1, y1, z2, x1, y2, z2, x1, y2, z1);
        quad(buffer, pose, red, green, blue, alpha, x2, y1, z1, x2, y2, z1, x2, y2, z2, x2, y1, z2);
    }

    private static void quad(VertexConsumer buffer, PoseStack.Pose pose, float red, float green, float blue, float alpha,
                             float x1, float y1, float z1, float x2, float y2, float z2,
                             float x3, float y3, float z3, float x4, float y4, float z4) {
        buffer.addVertex(pose, x1, y1, z1).setColor(red, green, blue, alpha);
        buffer.addVertex(pose, x2, y2, z2).setColor(red, green, blue, alpha);
        buffer.addVertex(pose, x3, y3, z3).setColor(red, green, blue, alpha);
        buffer.addVertex(pose, x4, y4, z4).setColor(red, green, blue, alpha);
    }

    private static void line(VertexConsumer buffer, PoseStack.Pose pose,
                             float x1, float y1, float z1, float x2, float y2, float z2,
                             float red, float green, float blue, float alpha, float width) {
        float nx = x2 - x1, ny = y2 - y1, nz = z2 - z1;
        float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (length > 0f) {
            nx /= length;
            ny /= length;
            nz /= length;
        }

        buffer.addVertex(pose, x1, y1, z1).setColor(red, green, blue, alpha)
                .setNormal(pose, nx, ny, nz).setLineWidth(width);
        buffer.addVertex(pose, x2, y2, z2).setColor(red, green, blue, alpha)
                .setNormal(pose, nx, ny, nz).setLineWidth(width);
    }

    @Override
    protected List<Setting<?>> createSettings() {
        List<Setting<?>> settings = new ArrayList<>(List.of(mode, alpha, lineWidth, throughWalls));
        settings.addAll(color.leafSettings());
        return settings;
    }

    @Override
    protected List<ColorSetting> createColorSettings() {
        return List.of(color);
    }
}
