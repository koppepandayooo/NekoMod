package jp.koppepan.nekomod.features.modules.hud;

import jp.koppepan.nekomod.features.gui.HudEditorScreen;
import jp.koppepan.nekomod.features.modules.DraggableHud;
import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.ModuleCategory;
import jp.koppepan.nekomod.features.setting.BoolSetting;
import jp.koppepan.nekomod.features.setting.IntSetting;
import jp.koppepan.nekomod.features.setting.Setting;
import jp.koppepan.nekomod.util.DrawContext;
import jp.koppepan.nekomod.util.Fonts;
import jp.koppepan.nekomod.util.Theme;
import net.minecraft.client.option.KeyBinding;

import java.util.List;

/** WASD・マウスボタン・ジャンプの押下状態を表示する。ラベルは現在のキー配置に従う。 */
public class Keystrokes extends Module implements DraggableHud {

    private static final int AUTO = Integer.MIN_VALUE;
    private static final int CELL = 20;
    private static final int GAP = 2;
    private static final int EAR = 7; // Wキーの上の猫耳の高さ
    private static final int BG = 0x99000000;
    private static final int TEXT = 0xFFFFFFFF;
    private static final int TEXT_DIM = 0xFFAAAAAA;

    public final BoolSetting catEars = new BoolSetting("catEars", true);
    public final BoolSetting showMouse = new BoolSetting("showMouse", true);
    public final BoolSetting showJump = new BoolSetting("showJump", true);
    public final IntSetting hudX = new IntSetting("hudX", 2);
    public final IntSetting hudY = new IntSetting("hudY", AUTO);

    public Keystrokes() {
        super("Keystrokes", "Shows WASD, mouse buttons and jump key presses.", ModuleCategory.HUD);
    }

    private int rows() {
        return 2 + (showMouse.getValue() ? 1 : 0) + (showJump.getValue() ? 1 : 0);
    }

    private int resolveY(int screenHeight) {
        return hudY.getValue() != AUTO ? hudY.getValue() : screenHeight - getHudHeight() - 2;
    }

    private String label(KeyBinding key, String fallback) {
        String text = key.getBoundKeyLocalizedText().getString();
        return text == null || text.isBlank() ? fallback : text;
    }

    /** Wキーの上に猫耳を2つ描く。押してる時はテーマ色、普段は背景色。 */
    private void catEars(DrawContext context, int x, int y, boolean pressed) {
        int color = pressed ? Theme.rgbOpaque() : BG;
        // △の耳: 両辺とも斜め、中も塗る
        for (int cx : new int[]{x + 4, x + CELL - 4}) {
            for (int i = 0; i < EAR; i++) {
                int half = (EAR - 1 - i) * 3 / (EAR - 1); // 下ほど広く
                int yy = y - 1 - i;
                context.fill(cx - half, yy, cx + half + 1, yy + 1, color);
            }
        }
    }

    private void cell(DrawContext context, int x, int y, int w, String text, boolean pressed) {
        context.fill(x, y, x + w, y + CELL, pressed ? Theme.rgbOpaque() : BG);
        int tx = x + (w - Fonts.hud().width(mc.textRenderer, text)) / 2;
        Fonts.hud().drawText(context, mc.textRenderer, text, tx, y + 6, pressed ? TEXT : TEXT_DIM);
    }

    @Override
    public void onRenderHUD(DrawContext context, int screenWidth, int screenHeight) {
        int x = hudX.getValue();
        int y = resolveY(screenHeight);
        boolean editing = mc.currentScreen instanceof HudEditorScreen;
        boolean wPressed = editing || mc.options.forwardKey.isPressed();
        if (catEars.getValue()) {
            y += EAR;
            catEars(context, x + CELL + GAP, y, wPressed);
        }
        // HudEditorではWだけ押した見た目にして、押下時の色も分かるようにする
        cell(context, x + CELL + GAP, y, CELL, label(mc.options.forwardKey, "W"), wPressed);
        y += CELL + GAP;
        cell(context, x, y, CELL, label(mc.options.leftKey, "A"), mc.options.leftKey.isPressed());
        cell(context, x + CELL + GAP, y, CELL, label(mc.options.backKey, "S"), mc.options.backKey.isPressed());
        cell(context, x + (CELL + GAP) * 2, y, CELL, label(mc.options.rightKey, "D"), mc.options.rightKey.isPressed());
        y += CELL + GAP;
        if (showMouse.getValue()) {
            int w = (getHudWidth() - GAP) / 2;
            cell(context, x, y, w, "LMB", mc.options.attackKey.isPressed());
            cell(context, x + w + GAP, y, getHudWidth() - w - GAP, "RMB", mc.options.useKey.isPressed());
            y += CELL + GAP;
        }
        if (showJump.getValue()) {
            cell(context, x, y, getHudWidth(), label(mc.options.jumpKey, "Space"), mc.options.jumpKey.isPressed());
        }
    }

    @Override
    public int getHudX(int screenWidth, int screenHeight) { return hudX.getValue(); }

    @Override
    public int getHudY(int screenWidth, int screenHeight) { return resolveY(screenHeight); }

    @Override
    public int getHudWidth() { return CELL * 3 + GAP * 2; }

    @Override
    public int getHudHeight() { return (catEars.getValue() ? EAR : 0) + rows() * CELL + (rows() - 1) * GAP; }

    @Override
    public void setHudPos(int x, int y) {
        hudX.setValue(x);
        hudY.setValue(y);
    }

    @Override
    public void resetHudPos() {
        hudX.resetToDefault();
        hudY.resetToDefault();
    }

    @Override
    protected List<Setting<?>> createSettings() {
        return List.of(catEars, showMouse, showJump, hudX, hudY);
    }
}
