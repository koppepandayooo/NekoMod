package jp.koppepan.nekomod.util;

import jp.koppepan.nekomod.manager.NotificationManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Matrix4f;
import net.minecraft.util.math.Vector4f;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;

/**
 * OSにインストールされたTTFフォントでHUDテキストを描画するための動的グリフアトラス。
 * 1文字ずつAWT(Graphics2D)でラスタライズし、1枚のNativeImageアトラスへシェルフパッキングで
 * 詰めていく(初めて描画される文字だけその場でラスタライズするので、日本語のように文字数が
 * 多い言語でも起動時コストが無い)。グリフ自体は常に白色でラスタライズし、実際の色は
 * DrawContext.blit()のcolor引数(乗算ティント)で付ける — Segmentごとに色が違ってもグリフの
 * 再ラスタライズが不要になる。
 */
public final class CustomFontRenderer {
    public static final CustomFontRenderer INSTANCE = new CustomFontRenderer();

    private static final int ATLAS_SIZE = 1024;
    // バニラのTextRenderer#drawWithShadowは影付きがデフォルト。影の色はバニラと同じ式
    // (RGBを1/4に暗くしてアルファは維持)、オフセットは論理1px。
    private static final int SHADOW_OFFSET = 1;

    // タイトル(4倍)・サブタイトル(2倍)のように行列にさらなる拡大率が乗っている状態で描いても
    // 引き伸ばしでガタガタにならないよう、追加倍率をこの単位で丸めてグリフを別解像度で
    // ラスタライズし直す。極端な倍率でアトラスを食い潰さないよう上限を設ける。
    private static final int MAX_SCALE_BUCKET = 8;

    private FontSpec loadedSpec = null;
    private int loadedFontSize = -1;
    private int loadedGuiScale = -1;
    private Font awtFont;
    private FontMetrics metrics;
    private Graphics2D metricsGraphics;
    private final Map<Integer, Font> bucketFonts = new HashMap<>();
    private final Map<Integer, FontMetrics> bucketMetrics = new HashMap<>();

    private NativeImage atlasImage;
    private NativeImageBackedTexture atlasTexture;
    private Identifier atlasId;
    // キーは (scaleBucket << 32) | codepoint。同じ文字でも描画スケールごとに別グリフを持つ。
    private final Map<Long, Glyph> glyphs = new HashMap<>();

    private int cursorX = 0;
    private int cursorY = 0;
    private int rowHeight = 0;
    private boolean dirty = false;
    private boolean full = false;

    private CustomFontRenderer() {}

    private static final class Glyph {
        final int u, v, w, h;   // アトラス上の座標・物理(ラスタライズ解像度)サイズ
        final int advance;      // GUI座標系(論理ピクセル)での送り幅
        Glyph(int u, int v, int w, int h, int advance) {
            this.u = u;
            this.v = v;
            this.w = w;
            this.h = h;
            this.advance = advance;
        }
    }

    private void ensureLoaded(FontSpec spec) {
        int scale = Math.max(1, (int) MinecraftClient.getInstance().getWindow().getScaleFactor());
        // 送り幅・影・Yオフセットはグリフ自体を変えないので、アトラスを作り直すのはグリフに効く項目が変わった時だけ。
        if (spec.sameGlyphs(loadedSpec) && scale == loadedGuiScale) {
            loadedSpec = spec;
            return;
        }
        loadedSpec = spec;
        loadedFontSize = spec.size();
        loadedGuiScale = scale;
        String fontName = spec.name();

        // MinecraftのGUIはGUIスケール倍に拡大されて画面に出るため、論理サイズのまま等倍で
        // ラスタライズすると拡大時にジャギー(最近傍補間による粗さ)が出る。GUIスケール分だけ
        // 高い解像度でラスタライズしておき、画面には縮小して出すことでクッキリ見せる
        // (実機で確認: 直さないとフォントが「ザラザラ」になる)。
        int style = (spec.bold() ? Font.BOLD : Font.PLAIN) | (spec.italic() ? Font.ITALIC : 0);
        awtFont = new Font(fontName, style, loadedFontSize * loadedGuiScale);
        // Font(name, ...)は名前が見つからなくても例外を投げず、黙って代替フォント(大抵Dialog=Arial系)に
        // フォールバックする。フォント名を間違えた時に気づけるよう、見つからなかった時だけ
        // チャットに出す(正常時にまで毎回出ると邪魔なので、成功時の通知は出さない)。
        if (!awtFont.getFamily().equalsIgnoreCase(fontName)) {
            NotificationManager.sendChatNotification("Font \"" + fontName + "\" not found, using \"" + awtFont.getFamily() + "\" instead");
        }
        BufferedImage scratch = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        metricsGraphics = scratch.createGraphics();
        applyHints(metricsGraphics);
        metricsGraphics.setFont(awtFont);
        metrics = metricsGraphics.getFontMetrics();

        glyphs.clear();
        bucketFonts.clear();
        bucketMetrics.clear();
        cursorX = 0;
        cursorY = 0;
        rowHeight = 0;
        full = false;
        // 旧アトラスはdestroyTextureで閉じる(テクスチャとNativeImageの両方)。同じatlasImageを
        // 共有する新旧テクスチャが残ると、旧側の自動closeで「Image is not allocated.」になる。
        if (atlasId != null) {
            MinecraftClient.getInstance().getTextureManager().destroyTexture(atlasId);
            atlasId = null;
            atlasTexture = null;
            atlasImage = null;
        }
        atlasImage = new NativeImage(ATLAS_SIZE, ATLAS_SIZE, true);
        // atlasImageはグリフ追加で書き換えるので閉じずに保持する(flushIfDirty()でGPUへ書き戻す)。
        // NativeImageBackedTextureのuploadは最近傍補間なので、整数比で縮小する前提の文字が
        // くっきり出る。
        atlasTexture = new NativeImageBackedTexture(atlasImage);
        atlasId = MinecraftClient.getInstance().getTextureManager()
                .registerDynamicTexture("nekomod_custom_font", atlasTexture);
        dirty = false;
    }

    private static int ceilToMultiple(int value, int multiple) {
        int r = value % multiple;
        return r == 0 ? value : value + (multiple - r);
    }

    private void applyHints(Graphics2D g) {
        boolean aa = loadedSpec == null || loadedSpec.antialias();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, aa ? RenderingHints.VALUE_TEXT_ANTIALIAS_ON : RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, aa ? RenderingHints.VALUE_ANTIALIAS_ON : RenderingHints.VALUE_ANTIALIAS_OFF);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, aa ? RenderingHints.VALUE_FRACTIONALMETRICS_ON : RenderingHints.VALUE_FRACTIONALMETRICS_OFF);
    }

    private Font bucketFont(int bucket) {
        if (bucket <= 1) return awtFont;
        return bucketFonts.computeIfAbsent(bucket,
                b -> awtFont.deriveFont((float) (loadedFontSize * loadedGuiScale * b)));
    }

    private FontMetrics bucketMetrics(int bucket) {
        if (bucket <= 1) return metrics;
        return bucketMetrics.computeIfAbsent(bucket, b -> metricsGraphics.getFontMetrics(bucketFont(b)));
    }

    /**
     * 行列に乗っている追加スケール(タイトル4倍・サブタイトル2倍等)を読み取り、最も近い
     * 整数倍率に丸める。純粋な拡大縮小のみを想定(回転成分があっても長さで近似)。
     */
    private static int scaleBucket(DrawContext context) {
        Matrix4f matrix = context.matrices().peek().getPositionMatrix();
        Vector4f unitX = new Vector4f(1f, 0f, 0f, 0f);
        unitX.transform(matrix);
        Vector4f unitY = new Vector4f(0f, 1f, 0f, 0f);
        unitY.transform(matrix);
        float sx = (float) Math.sqrt(unitX.getX() * unitX.getX() + unitX.getY() * unitX.getY());
        float sy = (float) Math.sqrt(unitY.getX() * unitY.getX() + unitY.getY() * unitY.getY());
        int bucket = Math.round(Math.max(sx, sy));
        return Math.max(1, Math.min(MAX_SCALE_BUCKET, bucket));
    }

    private static long glyphKey(int codepoint, int bucket) {
        return ((long) bucket << 32) | (codepoint & 0xFFFFFFFFL);
    }

    private Glyph ensureGlyph(int codepoint, int bucket) {
        long key = glyphKey(codepoint, bucket);
        Glyph existing = glyphs.get(key);
        if (existing != null) return existing;

        String s = new String(Character.toChars(codepoint));
        // advanceは常にベース(bucket=1)の物理ピクセル値から論理座標系に戻す。レイアウト上の
        // 送り幅は描画スケールと無関係(スケールは行列側で後から掛かるだけ)であるべきなので、
        // どのbucketでラスタライズしても同じ値になる。
        int advance = Math.max(0, Math.round(metrics.charWidth(codepoint) / (float) loadedGuiScale) + loadedSpec.spacing());

        if (full) {
            Glyph empty = new Glyph(0, 0, 0, 0, advance);
            glyphs.put(key, empty);
            return empty;
        }

        Font font = bucketFont(bucket);
        FontMetrics fm = bucketMetrics(bucket);

        // パディング・インクの箱はこのbucketの実解像度(guiScale*bucket)の倍数に切り上げる。
        // こうするとGPU側の縮小率が常に整数比になり、半端な比率による「ギクシャク」を避けられる
        // (端数四捨五入だと文字によって縮小率が微妙に違ってしまう、実機で確認済み)。
        int unit = loadedGuiScale * bucket;
        int padding = unit;
        Rectangle2D bounds = fm.getStringBounds(s, metricsGraphics);
        int inkW = ceilToMultiple(Math.max(1, (int) Math.ceil(bounds.getWidth())), unit);
        int inkH = ceilToMultiple(fm.getAscent() + fm.getDescent(), unit);
        int w = inkW + padding * 2;
        int h = inkH + padding * 2;

        if (cursorX + w >= ATLAS_SIZE) {
            cursorX = 0;
            cursorY += rowHeight;
            rowHeight = 0;
        }
        if (cursorY + h >= ATLAS_SIZE) {
            // アトラスが埋まった場合は諦めて空文字扱いにする(v1の割り切り、幅は保持するので
            // レイアウト自体は崩れない)。
            full = true;
            Glyph empty = new Glyph(0, 0, 0, 0, advance);
            glyphs.put(key, empty);
            return empty;
        }

        BufferedImage glyphImg = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = glyphImg.createGraphics();
        applyHints(g);
        g.setFont(font);
        g.setColor(Color.WHITE);
        g.drawString(s, padding, padding + fm.getAscent());
        g.dispose();

        for (int py = 0; py < h; py++) {
            for (int px = 0; px < w; px++) {
                atlasImage.setColor(cursorX + px, cursorY + py, toNativeColor(glyphImg.getRGB(px, py)));
            }
        }

        Glyph glyph = new Glyph(cursorX, cursorY, w, h, advance);
        glyphs.put(key, glyph);
        cursorX += w;
        rowHeight = Math.max(rowHeight, h);
        dirty = true;
        return glyph;
    }

    /** BufferedImage#getRGB()の0xAARRGGBBを、NativeImage#setColorが期待する0xAABBGGRR(R下位)へ変換する。 */
    private static int toNativeColor(int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        return r | (g << 8) | (b << 16) | (a << 24);
    }

    /** 新しいグリフがアトラスに追加されていたらGPUテクスチャへ反映する。レンダースレッドから呼ぶこと。 */
    private void flushIfDirty() {
        if (!dirty) return;
        dirty = false;
        atlasTexture.upload();
    }

    /**
     * バニラのTextRenderer#tweakTransparency()と同じ救済措置。アルファなしのRRGGBB値を
     * 「アルファ未指定」とみなして不透明化する(無いとバニラGUIの0xFFFFFF等の文字が透明になる)。
     */
    private static int tweakTransparency(int color) {
        return (color & 0xFC000000) == 0 ? color | 0xFF000000 : color;
    }

    public void drawText(DrawContext context, FontSpec spec, String text, int x, int y, int color) {
        ensureLoaded(spec);
        color = tweakTransparency(color);
        int bucket = scaleBucket(context);
        int adjustedY = y + spec.yOffset();
        if (spec.shadow()) {
            int shadowColor = ((color & 0xFCFCFC) >> 2) | (color & 0xFF000000);
            drawPass(context, text, x + SHADOW_OFFSET, adjustedY + SHADOW_OFFSET, shadowColor, bucket);
        }
        drawPass(context, text, x, adjustedY, color, bucket);
        flushIfDirty();
    }

    /** TextのStyle(チーム色・§書式等)を保ったままカスタムフォントで描画する。 */
    public void drawText(DrawContext context, FontSpec spec, Text text,
                         int x, int y, int color) {
        ensureLoaded(spec);
        color = tweakTransparency(color);
        int bucket = scaleBucket(context);
        OrderedText sequence = text.asOrderedText();
        int adjustedY = y + spec.yOffset();
        if (spec.shadow()) drawFormattedPass(context, sequence, x + SHADOW_OFFSET, adjustedY + SHADOW_OFFSET, color, true, bucket);
        drawFormattedPass(context, sequence, x, adjustedY, color, false, bucket);
        flushIfDirty();
    }

    /** 既にOrderedTextになっている場合の版(TextRendererMixinから使う)。 */
    public void drawText(DrawContext context, FontSpec spec, OrderedText sequence,
                         int x, int y, int color, boolean shadow) {
        ensureLoaded(spec);
        color = tweakTransparency(color);
        int bucket = scaleBucket(context);
        int adjustedY = y + spec.yOffset();
        if (shadow && spec.shadow()) drawFormattedPass(context, sequence, x + SHADOW_OFFSET, adjustedY + SHADOW_OFFSET, color, true, bucket);
        drawFormattedPass(context, sequence, x, adjustedY, color, false, bucket);
        flushIfDirty();
    }

    private void drawFormattedPass(DrawContext context, OrderedText sequence,
                                   int x, int y, int baseColor, boolean shadow, int bucket) {
        int[] cursor = {x};
        sequence.accept((position, style, codepoint) -> {
            Glyph glyph = ensureGlyph(codepoint, bucket);
            int color = formattedColor(style, baseColor);
            if (shadow) color = ((color & 0xFCFCFC) >> 2) | (color & 0xFF000000);
            drawGlyph(context, glyph, cursor[0], y, color, bucket);
            if (style.isBold()) drawGlyph(context, glyph, cursor[0] + 1, y, color, bucket);

            int advance = glyph.advance + (style.isBold() ? 1 : 0);
            if (style.isStrikethrough()) context.fill(cursor[0], y + loadedFontSize / 2,
                    cursor[0] + advance, y + loadedFontSize / 2 + 1, color);
            if (style.isUnderlined()) context.fill(cursor[0], y + loadedFontSize,
                    cursor[0] + advance, y + loadedFontSize + 1, color);
            cursor[0] += advance;
            return true;
        });
    }

    private static int formattedColor(Style style, int baseColor) {
        if (style.getColor() == null) return baseColor;
        return (baseColor & 0xFF000000) | (style.getColor().getRgb() & 0xFFFFFF);
    }

    private void drawPass(DrawContext context, String text, int x, int y, int color, int bucket) {
        int cursor = x;
        int i = 0;
        while (i < text.length()) {
            int codepoint = text.codePointAt(i);
            i += Character.charCount(codepoint);
            Glyph glyph = ensureGlyph(codepoint, bucket);
            drawGlyph(context, glyph, cursor, y, color, bucket);
            cursor += glyph.advance;
        }
    }

    private void drawGlyph(DrawContext context, Glyph glyph, int x, int y, int color, int bucket) {
        if (glyph.w <= 0 || glyph.h <= 0) return;
        // glyph.w/hはguiScale*bucketの倍数に切り上げ済みなので、整数比で縮小できる。
        int paddingLogical = 1;
        int divisor = loadedGuiScale * bucket;
        int screenW = Math.max(1, glyph.w / divisor);
        int screenH = Math.max(1, glyph.h / divisor);
        context.blit(atlasId, x - paddingLogical, y - paddingLogical,
                (float) glyph.u, (float) glyph.v, screenW, screenH, glyph.w, glyph.h,
                ATLAS_SIZE, ATLAS_SIZE, color);
    }

    public int getWidth(FontSpec spec, String text) {
        ensureLoaded(spec);
        int width = 0;
        int i = 0;
        while (i < text.length()) {
            int codepoint = text.codePointAt(i);
            i += Character.charCount(codepoint);
            width += ensureGlyph(codepoint, 1).advance;
        }
        flushIfDirty();
        return width;
    }

    public int getWidth(FontSpec spec, OrderedText text) {
        ensureLoaded(spec);
        int[] width = {0};
        text.accept((position, style, codepoint) -> {
            Glyph glyph = ensureGlyph(codepoint, 1);
            width[0] += glyph.advance + (style.isBold() ? 1 : 0);
            return true;
        });
        flushIfDirty();
        return width[0];
    }

    public int getWidth(FontSpec spec, Text text) {
        return getWidth(spec, text.asOrderedText());
    }

    public int getHeight(FontSpec spec) {
        ensureLoaded(spec);
        return Math.round(metrics.getHeight() / (float) loadedGuiScale);
    }
}
