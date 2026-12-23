package jp.koppepan.nekomod.util;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.client.FontModule;
import jp.koppepan.nekomod.manager.ModuleManager;
import net.minecraft.client.gui.Font;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/**
 * テキスト描画を一元化する薄いラッパー。Fontモジュールが該当スコープで有効ならCustomFontRendererへ、
 * そうでなければバニラFontへそのまま委譲する。呼び出し側は毎回Fontモジュールを引く分岐を書かずに済む
 * (Theme.javaと同じ立ち位置)。
 *
 * スコープ(FontScope)は呼び出し元の種類で決まる:
 *  - Fonts.gui() : NekoModの自前画面(ClickGUI/HudEditorなど)
 *  - Fonts.hud() : NekoModのHUD表示。Fonts.drawText(...)等の従来の静的メソッドはこの別名
 *  - バニラのテキストはMixin(GuiGraphicsExtractorTextMixin/FontWidthMixin/RenderingTextCollectorMixin)が
 *    MINECRAFTスコープとして横取りする(下のvanilla系メソッド)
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

        public void drawText(GuiGraphicsExtractor context, Font vanillaFont, String text, int x, int y, int color) {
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

        /** ComponentのStyle(チーム色・§書式等)を保ったまま描画する版。 */
        public void drawText(GuiGraphicsExtractor context, Font vanillaFont, Component text, int x, int y, int color) {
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

        public int width(Font vanillaFont, String text) {
            if (uses(scope)) return CustomFontRenderer.INSTANCE.getWidth(spec(), text);
            boolean previous = passthroughToVanilla;
            passthroughToVanilla = true;
            try {
                return vanillaFont.width(text);
            } finally {
                passthroughToVanilla = previous;
            }
        }

        public int width(Font vanillaFont, Component text) {
            if (uses(scope)) return CustomFontRenderer.INSTANCE.getWidth(spec(), text);
            boolean previous = passthroughToVanilla;
            passthroughToVanilla = true;
            try {
                return vanillaFont.width(text);
            } finally {
                passthroughToVanilla = previous;
            }
        }

        /**
         * 行の高さはバニラのlineHeight(固定9px)を常に使う。カスタムフォントのFontMetrics#getHeight()を
         * そのまま使うと、フォントによって行間が広く出てレイアウトが伸びてしまうため
         * (実機で確認済み)、レイアウト用の行高さと実際のグリフ描画は分けて考える。
         */
        public int height(Font vanillaFont) {
            return vanillaFont.lineHeight;
        }

        /** 折り返し(バニラのFont#split相当)。カスタムフォント有効時は実際の描画幅で折り返せるよう自前で行う。 */
        public List<String> wrapText(Font vanillaFont, String text, int maxWidth) {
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

    public static void drawText(GuiGraphicsExtractor context, Font vanillaFont, String text, int x, int y, int color) {
        HUD.drawText(context, vanillaFont, text, x, y, color);
    }

    public static void drawText(GuiGraphicsExtractor context, Font vanillaFont, Component text, int x, int y, int color) {
        HUD.drawText(context, vanillaFont, text, x, y, color);
    }

    public static int width(Font vanillaFont, String text) {
        return HUD.width(vanillaFont, text);
    }

    public static int width(Font vanillaFont, Component text) {
        return HUD.width(vanillaFont, text);
    }

    public static int height(Font vanillaFont) {
        return HUD.height(vanillaFont);
    }

    public static List<String> wrapText(Font vanillaFont, String text, int maxWidth) {
        return HUD.wrapText(vanillaFont, text, maxWidth);
    }

    // ============ バニラのテキスト(Mixinから) ============

    /**
     * バニラのテキスト描画/幅計算を横取りしてカスタムフォントに差し替えるか。NekoMod自前のUIが
     * バニラ描画へフォールバックしている最中(passthroughToVanilla)は、自前UI側のスコープ判定を
     * 尊重して横取りしない。
     */
    public static boolean customEnabled() {
        return !passthroughToVanilla && uses(FontScope.MINECRAFT);
    }

    /**
     * GuiGraphicsExtractorTextMixinからのフック専用。バニラのGuiGraphicsExtractor#text(...)は
     * 最終的に全てFormattedCharSequence版に集約されるため、そこを差し替えるのに使う。
     * 呼び出し側でcustomEnabled()確認済みの前提(OFF時のバニラフォールバックは行わない)。
     */
    public static void drawFormatted(GuiGraphicsExtractor context, FormattedCharSequence text, int x, int y, int color, boolean dropShadow) {
        CustomFontRenderer.INSTANCE.drawText(context, spec(), text, x, y, color, dropShadow);
    }

    /**
     * FontMixinからのフック専用。バニラのFont#width(...)の3オーバーロードはすべて位置決め
     * (中央寄せ・コマンド予測のゴースト文字・EditBoxのカーソル位置等)の基準として使われる。
     * 実際に描画されるグリフ幅(カスタムフォント)とここがズレると見た目が崩れるため、
     * 描画側と同じCustomFontRendererの計算に揃える。呼び出し側でcustomEnabled()確認済みの前提。
     */
    public static int customWidth(String text) {
        return CustomFontRenderer.INSTANCE.getWidth(spec(), text);
    }

    public static int customWidth(FormattedCharSequence text) {
        return CustomFontRenderer.INSTANCE.getWidth(spec(), text);
    }

    public static int customWidth(FormattedText text) {
        return customWidth(Language.getInstance().getVisualOrder(text));
    }
}
