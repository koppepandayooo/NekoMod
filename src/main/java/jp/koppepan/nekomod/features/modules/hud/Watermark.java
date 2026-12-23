package jp.koppepan.nekomod.features.modules.hud;

import jp.koppepan.nekomod.features.modules.DraggableHud;
import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.ModuleCategory;
import jp.koppepan.nekomod.features.setting.BoolSetting;
import jp.koppepan.nekomod.features.setting.IntSetting;
import jp.koppepan.nekomod.features.setting.Setting;
import jp.koppepan.nekomod.util.Fonts;
import jp.koppepan.nekomod.util.Lang;
import jp.koppepan.nekomod.util.ModVersion;
import jp.koppepan.nekomod.util.Theme;
import jp.koppepan.nekomod.util.DrawContext;
import java.util.Arrays;
import java.util.List;

public class Watermark extends Module implements DraggableHud {

    private static int colorJade() { return Theme.rgbOpaque(); }
    private static final int COLOR_WHITE = 0xFFFFFFFF;
    private static final String VERSION = ModVersion.MOD;
    // 毎フレーム組み立て直さないよう、表示文字列は定数化しておく(modNameは英日とも同じ)。
    private static final String MOD_NAME = Lang.get("modName");
    private static final String VERSION_SEGMENT = " " + VERSION;
    private static final String FULL_TEXT = MOD_NAME + VERSION_SEGMENT;

    public final BoolSetting version = new BoolSetting("version", true);
    public final IntSetting hudX = new IntSetting("hudX", 2);
    public final IntSetting hudY = new IntSetting("hudY", 2);

    public Watermark() {
        super("Watermark", "Shows the mod name and version on screen.", ModuleCategory.HUD);
        setEnabled(true);
    }

    private String currentText() {
        return version.getValue() ? FULL_TEXT : MOD_NAME;
    }

    @Override
    public void onRenderHUD(DrawContext context, int screenWidth, int screenHeight) {
        int x = hudX.getValue();
        int y = hudY.getValue();

        x = drawSegment(context, MOD_NAME, x, y, colorJade());
        if (version.getValue()) drawSegment(context, VERSION_SEGMENT, x, y, COLOR_WHITE);
    }

    private int drawSegment(DrawContext context, String text, int x, int y, int color) {
        Fonts.drawText(context, mc.textRenderer, text, x, y, color);
        return x + Fonts.width(mc.textRenderer, text);
    }

    @Override
    public int getHudX(int screenWidth, int screenHeight) { return hudX.getValue(); }

    @Override
    public int getHudY(int screenWidth, int screenHeight) { return hudY.getValue(); }

    @Override
    public int getHudWidth() { return Fonts.width(mc.textRenderer, currentText()); }

    @Override
    public int getHudHeight() { return Fonts.height(mc.textRenderer); }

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
        return Arrays.asList(version, hudX, hudY);
    }
}
