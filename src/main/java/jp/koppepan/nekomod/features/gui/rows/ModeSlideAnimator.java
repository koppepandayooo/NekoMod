package jp.koppepan.nekomod.features.gui.rows;

import jp.koppepan.nekomod.util.Fonts;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.HashMap;
import java.util.Map;

/**
 * Mode/style行(Notificationのstyle等)の値切り替えスライドアニメーション。値が変わると
 * 古い文字列が右へスライドしつつフェードアウトし、新しい文字列が左からスライドインして入れ替わる
 * (右クリック/前へ、の場合はreverse=trueで動きを反転する)。行(RowType+値の持ち主のidentity等)
 * ごとに別々のアニメーション状態を持つので、呼び出し側がキー文字列を組み立てて渡す。
 * ClickGUIScreen/HudEditorScreenの両方で同じロジックだったため、画面1つにつき1インスタンス
 * 持たせる共有クラスとして切り出した。
 */
public final class ModeSlideAnimator {
    private static final long MODE_SLIDE_MS = 180L;

    private final Map<String, Anim> anims = new HashMap<>();

    private static final class Anim {
        final String previousText;
        final long startTime;
        final boolean reverse;
        Anim(String previousText, boolean reverse) {
            this.previousText = previousText;
            this.reverse = reverse;
            this.startTime = System.currentTimeMillis();
        }
    }

    /** Call right before changing a mode/style setting's value (forward/next), to start its slide transition. */
    public void begin(String key, String previousText) {
        begin(key, previousText, false);
    }

    /** Same as above, but reverse=true plays the transition backwards (for right-click/previous). */
    public void begin(String key, String previousText, boolean reverse) {
        anims.put(key, new Anim(previousText, reverse));
    }

    /**
     * Draws a static prefix ("Mode: ") followed by a value that slides when it changes. Only the
     * value part animates - the prefix never moves, so e.g. "Mode: " stays put while "Default"
     * slides out and "Custom" slides in to replace it. Forward transitions slide the new value in
     * from the left; reverse (right-click/previous) transitions slide it in from the right instead,
     * so the motion always matches which way the user just cycled. Everything is scissored to
     * x >= valueX so neither the outgoing nor incoming text can ever overlap the static prefix.
     */
    public void drawSlidingText(GuiGraphicsExtractor context, Font font, String key, String prefix, String value, int x, int y, int color) {
        if (!prefix.isEmpty()) {
            Fonts.gui().drawText(context, font, prefix, x, y, color);
        }
        int valueX = x + Fonts.gui().width(font, prefix);

        Anim anim = anims.get(key);
        if (anim == null) {
            Fonts.gui().drawText(context, font, value, valueX, y, color);
            return;
        }

        long elapsed = System.currentTimeMillis() - anim.startTime;
        if (elapsed >= MODE_SLIDE_MS || anim.previousText.equals(value)) {
            anims.remove(key);
            Fonts.gui().drawText(context, font, value, valueX, y, color);
            return;
        }

        float t = elapsed / (float) MODE_SLIDE_MS;
        float ease = 1f - (float) Math.pow(1f - t, 3);
        int slideDistance = Math.max(Fonts.gui().width(font, anim.previousText), Fonts.gui().width(font, value)) + 16;
        int baseAlpha = (color >>> 24) & 0xFF;
        int dir = anim.reverse ? -1 : 1;

        int oldAlpha = Math.max(4, Math.round(baseAlpha * (1f - ease)));
        int oldX = valueX + dir * Math.round(slideDistance * ease);

        int newAlpha = Math.max(4, Math.round(baseAlpha * ease));
        int newX = valueX - dir * Math.round(slideDistance * (1f - ease));

        context.enableScissor(valueX, y - 2, valueX + 4096, y + Fonts.gui().height(font) + 2);
        Fonts.gui().drawText(context, font, anim.previousText, oldX, y, (oldAlpha << 24) | (color & 0x00FFFFFF));
        Fonts.gui().drawText(context, font, value, newX, y, (newAlpha << 24) | (color & 0x00FFFFFF));
        context.disableScissor();
    }
}
