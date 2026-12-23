package jp.koppepan.nekomod.util;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * 26.4版のGuiGraphicsExtractorと同じ使い方で書けるようにするための、
 * 1.18.2向けの薄い描画ラッパー。GUI/HUDのコードを26.4版と見比べながら
 * 移せるよう、メソッド名と引数の並びをそちらに寄せている。
 *
 * インスタンスは使い回す(wrap()が同じ物を返す)ので、描画が終わった後に
 * 保持してはいけない。
 */
public final class DrawContext {

    private static final DrawContext SHARED = new DrawContext();

    private MatrixStack matrices;
    private int mouseX;
    private int mouseY;
    private float partialTicks;
    private final Pose pose = new Pose();
    private final Deque<int[]> scissorStack = new ArrayDeque<>();

    private DrawContext() {}

    public static DrawContext wrap(MatrixStack matrices, int mouseX, int mouseY, float partialTicks) {
        SHARED.matrices = matrices;
        SHARED.mouseX = mouseX;
        SHARED.mouseY = mouseY;
        SHARED.partialTicks = partialTicks;
        SHARED.scissorStack.clear();
        return SHARED;
    }

    /**
     * 共有インスタンスの現在状態の退避・復元。バニラ部品の文字描画を横取りする
     * TextRendererMixinがFonts.drawVanilla()の前後で使い、自前画面の描画中に
     * wrap()し直されても元のmatrices/マウス座標/シザーへ戻れるようにする。
     */
    public static final class SavedState {
        private MatrixStack matrices;
        private int mouseX;
        private int mouseY;
        private float partialTicks;
        private Deque<int[]> scissorStack;
    }

    public static SavedState saveState() {
        SavedState saved = new SavedState();
        saved.matrices = SHARED.matrices;
        saved.mouseX = SHARED.mouseX;
        saved.mouseY = SHARED.mouseY;
        saved.partialTicks = SHARED.partialTicks;
        saved.scissorStack = new ArrayDeque<>(SHARED.scissorStack);
        return saved;
    }

    public static void restoreState(SavedState saved) {
        SHARED.matrices = saved.matrices;
        SHARED.mouseX = saved.mouseX;
        SHARED.mouseY = saved.mouseY;
        SHARED.partialTicks = saved.partialTicks;
        SHARED.scissorStack.clear();
        SHARED.scissorStack.addAll(saved.scissorStack);
    }

    public MatrixStack matrices() { return matrices; }
    public int mouseX() { return mouseX; }
    public int mouseY() { return mouseY; }
    public float partialTicks() { return partialTicks; }
    public Pose pose() { return pose; }

    public int guiWidth() {
        return MinecraftClient.getInstance().getWindow().getScaledWidth();
    }

    public int guiHeight() {
        return MinecraftClient.getInstance().getWindow().getScaledHeight();
    }

    public void fill(int x1, int y1, int x2, int y2, int color) {
        DrawableHelper.fill(matrices, x1, y1, x2, y2, color);
    }

    public void fillGradient(int x1, int y1, int x2, int y2, int colorFrom, int colorTo) {
        GradientHelper.gradient(matrices, x1, y1, x2, y2, colorFrom, colorTo);
    }

    // DrawableHelper.fillGradientはprotectedなので、継承経由で呼ぶ。
    private static final class GradientHelper extends DrawableHelper {
        private static final GradientHelper INSTANCE = new GradientHelper();

        private GradientHelper() {}

        static void gradient(MatrixStack matrices, int x1, int y1, int x2, int y2,
                             int colorFrom, int colorTo) {
            INSTANCE.fillGradient(matrices, x1, y1, x2, y2, colorFrom, colorTo);
        }
    }

    /** 26.4版のcontext.text(...)と同じく影付きで描く。 */
    public void text(TextRenderer font, String text, int x, int y, int color) {
        font.drawWithShadow(matrices, text, x, y, color);
    }

    public void text(TextRenderer font, Text text, int x, int y, int color) {
        font.drawWithShadow(matrices, text, x, y, color);
    }

    public void text(TextRenderer font, OrderedText text, int x, int y, int color) {
        font.drawWithShadow(matrices, text, x, y, color);
    }

    /**
     * テクスチャの一部を描く。26.4版のblit(pipeline, id, x, y, u, v,
     * destW, destH, srcW, srcH, texW, texH, color)からpipelineを除いた形。
     */
    public void blit(Identifier texture, int x, int y, float u, float v,
                     int destWidth, int destHeight, int srcWidth, int srcHeight,
                     int textureWidth, int textureHeight, int color) {
        float a = ((color >>> 24) & 0xFF) / 255.0f;
        float r = ((color >>> 16) & 0xFF) / 255.0f;
        float g = ((color >>> 8) & 0xFF) / 255.0f;
        float b = (color & 0xFF) / 255.0f;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderColor(r, g, b, a);
        RenderSystem.setShaderTexture(0, texture);
        DrawableHelper.drawTexture(matrices, x, y, destWidth, destHeight,
                u, v, srcWidth, srcHeight, textureWidth, textureHeight);
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
    }

    /** GUI座標(x1,y1)-(x2,y2)でクリップする。入れ子にも対応する。 */
    public void enableScissor(int x1, int y1, int x2, int y2) {
        scissorStack.push(new int[]{x1, y1, x2, y2});
        applyScissor(x1, y1, x2, y2);
    }

    public void disableScissor() {
        if (!scissorStack.isEmpty()) scissorStack.pop();
        if (scissorStack.isEmpty()) {
            RenderSystem.disableScissor();
        } else {
            int[] prev = scissorStack.peek();
            applyScissor(prev[0], prev[1], prev[2], prev[3]);
        }
    }

    private void applyScissor(int x1, int y1, int x2, int y2) {
        MinecraftClient client = MinecraftClient.getInstance();
        double scale = client.getWindow().getScaleFactor();
        int framebufferHeight = client.getWindow().getFramebufferHeight();
        int sx = (int) Math.round(x1 * scale);
        int sy = framebufferHeight - (int) Math.round(y2 * scale);
        int sw = Math.max(0, (int) Math.round((x2 - x1) * scale));
        int sh = Math.max(0, (int) Math.round((y2 - y1) * scale));
        RenderSystem.enableScissor(sx, sy, sw, sh);
    }

    // 1.18.2にはメニュー背景ぼかしの仕組みが無いので、ぼかし系は無効。
    public void blurBeforeThisStratum() {}
    public void applyBlur() {}
    public void nextStratum() {}

    /** 26.4版のcontext.pose()に相当する、MatrixStackへの薄い窓口。 */
    public final class Pose {
        private Pose() {}

        public void pushMatrix() { matrices.push(); }
        public void popMatrix() { matrices.pop(); }
        public void translate(float x, float y) { matrices.translate(x, y, 0.0); }
        public void scale(float x, float y) { matrices.scale(x, y, 1.0f); }
    }
}
