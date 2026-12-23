package jp.koppepan.nekomod.features.modules.render;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.ModuleCategory;
import jp.koppepan.nekomod.features.setting.BoolSetting;
import jp.koppepan.nekomod.features.setting.ColorSetting;
import jp.koppepan.nekomod.features.setting.EnumSetting;
import jp.koppepan.nekomod.features.setting.IntSetting;
import jp.koppepan.nekomod.features.setting.Setting;
import jp.koppepan.nekomod.util.ThinLineRenderer;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.block.BlockState;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Matrix4f;
import net.minecraft.util.shape.VoxelShape;

import java.util.ArrayList;
import java.util.List;

/**
 * 注視ブロックのバニラ枠線を色付き枠線・塗りつぶしへ差し替える。
 * フックはFabricのWorldRenderEvents.BLOCK_OUTLINE(falseを返すとバニラ枠線を描かない)。
 */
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
        WorldRenderEvents.BLOCK_OUTLINE.register(this::onBlockOutline);
    }

    private boolean onBlockOutline(WorldRenderContext context, WorldRenderContext.BlockOutlineContext outlineContext) {
        if (!isEnabled()) return true; // 無効時はバニラのデフォルト枠線をそのまま使う

        BlockPos pos = outlineContext.blockPos();
        BlockState state = outlineContext.blockState();
        VoxelShape shape = state.getOutlineShape(mc.world, pos);
        if (shape.isEmpty()) return false;

        Box box = shape.getBoundingBox()
                .offset(pos)
                .offset(-outlineContext.cameraX(), -outlineContext.cameraY(), -outlineContext.cameraZ());

        int rgb = color.currentRgb();
        float red = ((rgb >> 16) & 0xFF) / 255f;
        float green = ((rgb >> 8) & 0xFF) / 255f;
        float blue = (rgb & 0xFF) / 255f;

        Mode m = mode.getValue();
        if (m != Mode.FILL) {
            float width = lineWidth.getValue();
            float opacity = alpha.getValue() / 100f;
            VertexConsumer buffer = context.consumers().getBuffer(
                    throughWalls.getValue() ? ThinLineRenderer.getEspLayer(width) : ThinLineRenderer.getLayer(width));
            WorldRenderer.drawBox(context.matrixStack(), buffer, box, red, green, blue, opacity);
        }

        if (m != Mode.LINE) {
            float fillOpacity = alpha.getValue() / 200f; // 塗りは線の半分の濃さ
            VertexConsumer buffer = context.consumers().getBuffer(
                    throughWalls.getValue() ? ThinLineRenderer.getFillEspLayer() : ThinLineRenderer.getFillLayer());
            drawBoxFill(context.matrixStack(), buffer, box, red, green, blue, fillOpacity);
        }
        return false; // こちらで代替描画したので、バニラのデフォルト枠線は描画しない
    }

    /** 箱の6面を半透明で塗る(塗りつぶしのレイヤーは裏面も描くので、頂点の巻き順は気にしなくてよい)。 */
    private static void drawBoxFill(MatrixStack matrices, VertexConsumer buffer, Box box,
                                    float red, float green, float blue, float alpha) {
        Matrix4f matrix = matrices.peek().getPositionMatrix();
        float x1 = (float) box.minX, y1 = (float) box.minY, z1 = (float) box.minZ;
        float x2 = (float) box.maxX, y2 = (float) box.maxY, z2 = (float) box.maxZ;

        quad(matrix, buffer, red, green, blue, alpha, x1, y1, z1, x2, y1, z1, x2, y1, z2, x1, y1, z2);
        quad(matrix, buffer, red, green, blue, alpha, x1, y2, z1, x1, y2, z2, x2, y2, z2, x2, y2, z1);
        quad(matrix, buffer, red, green, blue, alpha, x1, y1, z1, x1, y2, z1, x2, y2, z1, x2, y1, z1);
        quad(matrix, buffer, red, green, blue, alpha, x1, y1, z2, x2, y1, z2, x2, y2, z2, x1, y2, z2);
        quad(matrix, buffer, red, green, blue, alpha, x1, y1, z1, x1, y1, z2, x1, y2, z2, x1, y2, z1);
        quad(matrix, buffer, red, green, blue, alpha, x2, y1, z1, x2, y2, z1, x2, y2, z2, x2, y1, z2);
    }

    private static void quad(Matrix4f matrix, VertexConsumer buffer, float red, float green, float blue, float alpha,
                             float x1, float y1, float z1, float x2, float y2, float z2,
                             float x3, float y3, float z3, float x4, float y4, float z4) {
        buffer.vertex(matrix, x1, y1, z1).color(red, green, blue, alpha).next();
        buffer.vertex(matrix, x2, y2, z2).color(red, green, blue, alpha).next();
        buffer.vertex(matrix, x3, y3, z3).color(red, green, blue, alpha).next();
        buffer.vertex(matrix, x4, y4, z4).color(red, green, blue, alpha).next();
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
