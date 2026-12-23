package jp.koppepan.nekomod.util;

import com.mojang.blaze3d.systems.RenderSystem;
import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.client.FontModule;
import jp.koppepan.nekomod.manager.ModuleManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.font.TextVisitFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.OrderedText;
import net.minecraft.text.StringVisitable;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Language;
import net.minecraft.util.math.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * テキスト描画を一元化する薄いラッパー。Fontモジュールが該当スコープで有効ならCustomFontRendererへ、
 * そうでなければバニラTextRendererへそのまま委譲する。呼び出し側は毎回Fontモジュールを引く分岐を書かずに済む
 * (Theme.javaと同じ立ち位置)。
 *
 * スコープ(FontScope)は呼び出し元の種類で決まる:
 *  - Fonts.gui() : NekoModの自前画面(ClickGUI/HudEditorなど)
 *  - Fonts.hud() : NekoModのHUD表示。Fonts.drawText(...)等の従来の静的メソッドはこの別名
 *  - バニラのテキストはMixin(TextRendererMixin)がMINECRAFTスコープとして横取りする(下のvanilla系メソッド)
 */
public final class Fonts {
    private static final Scoped GUI = new Scoped(FontScope.CLICKGUI);
    private static final Scoped HUD = new Scoped(FontScope.HUD);

    // NekoMod自前のUIがカスタムフォント無効でバニラのcontext.text(...)へ落ちる時、その呼び出しを
    // バニラ文字用のMixin(MINECRAFTスコープ)がもう一度横取りしてしまわないようにするための再入フラグ。
    // 描画はレンダースレッドだけで行われる。
    private static boolean passthroughToVanilla = false;

    private Fonts() {}

    public static Scoped gui() { return GUI; }

    public static Scoped hud() { return HUD; }

    private static FontModule fontModule() {
        Module m = ModuleManager.INSTANCE.getModuleByName("Font");
        return (m instanceof FontModule) ? (FontModule) m : null;
    }

    /** このスコープの文字にカスタムフォントを使うか。 */
    private static boolean uses(FontScope scope) {
        FontModule f = fontModule();
        return f != null && f.appliesTo(scope);
    }

    /** 現在のFontモジュール設定のスナップショット(uses()がtrueの時だけ呼ぶ)。 */
    private static FontSpec spec() {
        return fontModule().spec();
    }

    // ============ NekoMod自前のUI/HUD向け(スコープごとの窓口) ============

    public static final class Scoped {
        private final FontScope scope;

        private Scoped(FontScope scope) { this.scope = scope; }

        public void drawText(DrawContext context, TextRenderer vanillaFont, String text, int x, int y, int color) {
            if (uses(scope)) {
                CustomFontRenderer.INSTANCE.drawText(context, spec(), text, x, y, color);
            } else {
                boolean previous = passthroughToVanilla;
                passthroughToVanilla = true;
                try {
                    context.text(vanillaFont, text, x, y, color);
                } finally {
                    passthroughToVanilla = previous;
                }
            }
        }

        /** TextのStyle(チーム色・§書式等)を保ったまま描画する版。 */
        public void drawText(DrawContext context, TextRenderer vanillaFont, Text text, int x, int y, int color) {
            if (uses(scope)) {
                CustomFontRenderer.INSTANCE.drawText(context, spec(), text, x, y, color);
            } else {
                boolean previous = passthroughToVanilla;
                passthroughToVanilla = true;
                try {
                    context.text(vanillaFont, text, x, y, color);
                } finally {
                    passthroughToVanilla = previous;
                }
            }
        }

        public int width(TextRenderer vanillaFont, String text) {
            if (uses(scope)) return CustomFontRenderer.INSTANCE.getWidth(spec(), text);
            boolean previous = passthroughToVanilla;
            passthroughToVanilla = true;
            try {
                return vanillaFont.getWidth(text);
            } finally {
                passthroughToVanilla = previous;
            }
        }

        public int width(TextRenderer vanillaFont, Text text) {
            if (uses(scope)) return CustomFontRenderer.INSTANCE.getWidth(spec(), text);
            boolean previous = passthroughToVanilla;
            passthroughToVanilla = true;
            try {
                return vanillaFont.getWidth(text);
            } finally {
                passthroughToVanilla = previous;
            }
        }

        /**
         * 行の高さはバニラのfontHeight(固定9px)を常に使う。カスタムフォントのFontMetrics#getHeight()を
         * そのまま使うと、フォントによって行間が広く出てレイアウトが伸びてしまうため
         * (実機で確認済み)、レイアウト用の行高さと実際のグリフ描画は分けて考える。
         */
        public int height(TextRenderer vanillaFont) {
            return vanillaFont.fontHeight;
        }

        /** 折り返し(バニラのTextRenderer#wrapLines相当)。カスタムフォント有効時は実際の描画幅で折り返せるよう自前で行う。 */
        public List<String> wrapText(TextRenderer vanillaFont, String text, int maxWidth) {
            List<String> lines = new ArrayList<>();
            StringBuilder current = new StringBuilder();
            for (String word : text.split(" ")) {
                String candidate = current.isEmpty() ? word : current + " " + word;
                if (width(vanillaFont, candidate) > maxWidth && !current.isEmpty()) {
                    lines.add(current.toString());
                    current = new StringBuilder(word);
                } else {
                    current = new StringBuilder(candidate);
                }
            }
            if (!current.isEmpty()) lines.add(current.toString());
            return lines;
        }

        /** カスタムフォントがこのスコープで有効か(呼び出し側がレイアウトを分けたい時用)。 */
        public boolean enabled() {
            return uses(scope);
        }
    }

    // ============ 従来の静的メソッド(=HUDスコープの別名) ============

    public static void drawText(DrawContext context, TextRenderer vanillaFont, String text, int x, int y, int color) {
        HUD.drawText(context, vanillaFont, text, x, y, color);
    }

    public static void drawText(DrawContext context, TextRenderer vanillaFont, Text text, int x, int y, int color) {
        HUD.drawText(context, vanillaFont, text, x, y, color);
    }

    public static int width(TextRenderer vanillaFont, String text) {
        return HUD.width(vanillaFont, text);
    }

    public static int width(TextRenderer vanillaFont, Text text) {
        return HUD.width(vanillaFont, text);
    }

    public static int height(TextRenderer vanillaFont) {
        return HUD.height(vanillaFont);
    }

    public static List<String> wrapText(TextRenderer vanillaFont, String text, int maxWidth) {
        return HUD.wrapText(vanillaFont, text, maxWidth);
    }

    // ============ バニラのテキスト(Mixinから) ============

    /**
     * バニラのテキスト描画/幅計算を横取りしてカスタムフォントに差し替えるか。NekoMod自前のUIが
     * バニラ描画へフォールバックしている最中(passthroughToVanilla)は、自前UI側のスコープ判定を
     * 尊重して横取りしない。グリフアトラスはGLテクスチャなので、レンダースレッド以外や
     * 起動直後のリソース読み込み中(ロード画面など)も横取りしない。
     */
    public static boolean customEnabled() {
        if (passthroughToVanilla || !uses(FontScope.MINECRAFT) || !RenderSystem.isOnRenderThread()) return false;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null) return false;
        // Only skip during the initial startup reload. Later reloads (server resource pack applied on join /
        // removed on leave) keep the custom font so loading screens don't flicker back to vanilla.
        if (client.getOverlay() == null) {
            initialLoadDone = true;
            return true;
        }
        return initialLoadDone;
    }

    private static boolean initialLoadDone = false;

    /**
     * TextRendererMixinからのフック専用。バニラのTextRenderer#draw(...)は最終的に全て
     * OrderedText版に集約されるため、そこを差し替えるのに使う。
     * 呼び出し側でcustomEnabled()確認済みの前提(OFF時のバニラフォールバックは行わない)。
     */
    public static void drawFormatted(DrawContext context, OrderedText text, int x, int y, int color, boolean dropShadow) {
        CustomFontRenderer.INSTANCE.drawText(context, spec(), text, x, y, color, dropShadow);
    }

    /** §書式コードを解釈したOrderedText(バニラのTextRenderer#draw(String...)と同じ解釈)。 */
    private static OrderedText formatted(String text) {
        return visitor -> TextVisitFactory.visitFormatted(text, Style.EMPTY, visitor);
    }

    /**
     * TextRendererの非公開draw(...)の代わり。戻り値はバニラと同じく描画後の右端X(影ありなら+1)。
     * 1.18.2のTextRendererはDrawContextではなくMatrix4fを受け取るため、MatrixStackへ積み直して
     * drawFormattedへ渡す。注意: DrawContextは共有インスタンス(wrap()が同じ物を返す)で、現在の
     * 状態を覗く手段が無いため、この呼び出しは保持中のDrawContextのmatrices/マウス座標を上書きする。
     * 自前画面の描画中にバニラ部品の文字を横取りする場合は、DrawContext側に現在状態の取得
     * (例: current())が要る。それまでは横取り後に自前描画を続ける側がwrap()し直すこと。
     * 呼び出し側でcustomEnabled()確認済みの前提。
     */
    public static int drawVanilla(String text, float x, float y, int color, Matrix4f matrix, boolean shadow) {
        return drawVanilla(formatted(text), x, y, color, matrix, shadow);
    }

    public static int drawVanilla(OrderedText text, float x, float y, int color, Matrix4f matrix, boolean shadow) {
        MatrixStack matrices = new MatrixStack();
        matrices.multiplyPositionMatrix(matrix);
        int ix = Math.round(x);
        // 行列に乗っている拡大率(タイトル4倍等)はCustomFontRenderer側がmatricesから読み取る。
        drawFormatted(DrawContext.wrap(matrices, 0, 0, 0f), text, ix, Math.round(y), color, shadow);
        return ix + CustomFontRenderer.INSTANCE.getWidth(spec(), text) + (shadow ? 1 : 0);
    }

    /**
     * FontWidthMixinからのフック専用。バニラのTextRenderer#getWidth(...)の3オーバーロードはすべて
     * 位置決め(中央寄せ・コマンド予測のゴースト文字・入力欄のカーソル位置等)の基準として使われる。
     * 実際に描画されるグリフ幅(カスタムフォント)とここがズレると見た目が崩れるため、
     * 描画側と同じCustomFontRendererの計算に揃える。呼び出し側でcustomEnabled()確認済みの前提。
     * String版はバニラと同じく§書式コードを解釈して測る(コード自体は幅0、太字は+1)。
     */
    public static int customWidth(String text) {
        return CustomFontRenderer.INSTANCE.getWidth(spec(), formatted(text));
    }

    public static int customWidth(OrderedText text) {
        return CustomFontRenderer.INSTANCE.getWidth(spec(), text);
    }

    public static int customWidth(StringVisitable text) {
        return customWidth(Language.getInstance().reorder(text));
    }
}
