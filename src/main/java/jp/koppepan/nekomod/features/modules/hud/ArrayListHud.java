package jp.koppepan.nekomod.features.modules.hud;

import jp.koppepan.nekomod.features.modules.DraggableHud;
import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.ModuleCategory;
import jp.koppepan.nekomod.features.setting.BoolSetting;
import jp.koppepan.nekomod.features.setting.IntSetting;
import jp.koppepan.nekomod.features.setting.Setting;
import jp.koppepan.nekomod.manager.ModuleManager;
import jp.koppepan.nekomod.util.Fonts;
import jp.koppepan.nekomod.util.Theme;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 有効なモジュールの一覧を表示する(KoppeModのArrayListを参考)。
 * ON/OFFで横にスライドしながら出入りし、行の増減では縦にも滑らかに詰める/空ける。
 * デフォルトは画面右上。
 */
public class ArrayListHud extends Module implements DraggableHud {

    private static final int AUTO = Integer.MIN_VALUE;
    private static final int LINE_HEIGHT = 11;
    private static final int MARGIN = 0;

    public final BoolSetting showInfo = new BoolSetting("showInfo", true);
    public final IntSetting hudX = new IntSetting("hudX", AUTO);
    public final IntSetting hudY = new IntSetting("hudY", 2);

    // モジュールごとのスライド進捗(0=非表示, 1=完全表示)
    private final Map<Module, Float> slide = new HashMap<>();
    // モジュールごとの現在の描画Y(目標の行Yへ滑らかに近づく。行の出入りで下の行が
    // 瞬間移動せず、詰める/空ける動きになる)。
    private final Map<Module, Float> animatedY = new HashMap<>();
    private long lastFrameTime = System.currentTimeMillis();

    public ArrayListHud() {
        super("ArrayList", "Shows a list of enabled modules.", ModuleCategory.HUD);
    }

    private String displayText(Module m) {
        String name = m.getDisplayName();
        if (!showInfo.getValue()) return name;
        String info = m.getStateText();
        return (info == null || info.isEmpty()) ? name : name + "[" + info + "]";
    }

    private List<Module> visibleModules() {
        List<Module> list = new ArrayList<>();
        for (Module m : ModuleManager.INSTANCE.getModules()) {
            if (m == this || m.isHidden() || m.drawn.getValue()) continue;
            if (m.isEnabled() || slide.getOrDefault(m, 0f) > 0.01f) list.add(m);
        }
        list.sort(Comparator.comparingInt((Module m) -> Fonts.hud().width(mc.font, displayText(m))).reversed());
        return list;
    }

    @Override
    public void onRenderHUD(GuiGraphicsExtractor context, int screenWidth, int screenHeight) {
        long now = System.currentTimeMillis();
        float dt = Math.min((now - lastFrameTime) / 1000f, 0.1f);
        lastFrameTime = now;

        List<Module> modules = visibleModules();
        int width = 0;
        for (Module m : modules) width = Math.max(width, Fonts.hud().width(mc.font, displayText(m)) + 6);
        int baseX = hudX.getValue() == AUTO ? screenWidth - width - MARGIN : hudX.getValue();

        // まず横スライドを進め、描く行とその目標Yを決める。OFFにした行はスロットを
        // 保持せずその場で消えていくので、下の行は横スライド中から先に詰め上がる
        // (多少重なってよい)。
        Map<Module, Float> targetY = new HashMap<>();
        int y = hudY.getValue();
        for (Module m : modules) {
            float target = m.isEnabled() ? 1f : 0f;
            float progress = slide.getOrDefault(m, 0f);
            progress += (target - progress) * Math.min(1f, dt * 12f);
            if (Math.abs(target - progress) < 0.01f) progress = target;
            slide.put(m, progress);
            if (progress <= 0.01f) continue;
            if (m.isEnabled()) {
                targetY.put(m, (float) y);
                y += LINE_HEIGHT;
            } else {
                targetY.put(m, animatedY.getOrDefault(m, (float) y));
            }
        }

        for (Module m : modules) {
            Float rowTargetY = targetY.get(m);
            if (rowTargetY == null) continue;
            float progress = slide.getOrDefault(m, 0f);

            // 新しく現れた行は目標Yから始める(縦には飛んでこない)。既存の行だけが
            // 目標Yの変化に追従して滑らかに移動する。
            float currentY = animatedY.getOrDefault(m, rowTargetY);
            currentY += (rowTargetY - currentY) * Math.min(1f, dt * 12f);
            if (Math.abs(rowTargetY - currentY) < 0.5f) currentY = rowTargetY;
            animatedY.put(m, currentY);

            String text = displayText(m);
            int textWidth = Fonts.hud().width(mc.font, text);
            int rowWidth = textWidth + 6;
            int x = baseX + (width - rowWidth) + (int) ((1f - progress) * (rowWidth + MARGIN));
            Fonts.hud().drawText(context, mc.font, text, x + 3, Math.round(currentY), Theme.rgbOpaque());
        }

        // 一覧から外れた(スライドアウト完了/非表示化した)モジュールの状態は捨てる。
        slide.keySet().retainAll(modules);
        animatedY.keySet().retainAll(targetY.keySet());
    }

    @Override
    public int getHudX(int screenWidth, int screenHeight) {
        return hudX.getValue() == AUTO ? screenWidth - getHudWidth() - MARGIN : hudX.getValue();
    }

    @Override
    public int getHudY(int screenWidth, int screenHeight) { return hudY.getValue(); }

    @Override
    public int getHudWidth() {
        int width = 0;
        for (Module m : visibleModules()) {
            width = Math.max(width, Fonts.hud().width(mc.font, displayText(m)) + 6);
        }
        return Math.max(width, 40);
    }

    @Override
    public int getHudHeight() {
        return Math.max(visibleModules().size(), 1) * LINE_HEIGHT;
    }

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
        return List.of(showInfo, hudX, hudY);
    }
}
