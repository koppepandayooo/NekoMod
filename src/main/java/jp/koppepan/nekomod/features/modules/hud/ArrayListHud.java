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
import jp.koppepan.nekomod.util.DrawContext;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 有効なモジュールの一覧を表示する(KoppeModのArrayListを参考)。
 * ON/OFFで横にスライドしながら出入りし、行の増減で上下にずれる時も縦に滑らかに移動する。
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
    // モジュールごとの現在描画Y(目標行位置へ毎フレーム指数関数的に近づく)
    private final Map<Module, Float> animY = new HashMap<>();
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
        list.sort(Comparator.comparingInt((Module m) -> Fonts.hud().width(mc.textRenderer, displayText(m))).reversed());
        return list;
    }

    @Override
    public void onRenderHUD(DrawContext context, int screenWidth, int screenHeight) {
        long now = System.currentTimeMillis();
        float dt = Math.min((now - lastFrameTime) / 1000f, 0.1f);
        lastFrameTime = now;

        List<Module> modules = visibleModules();
        int width = 0;
        for (Module m : modules) width = Math.max(width, Fonts.hud().width(mc.textRenderer, displayText(m)) + 6);
        int baseX = hudX.getValue() == AUTO ? screenWidth - width - MARGIN : hudX.getValue();
        float ease = Math.min(1f, dt * 12f);

        // 表示されなくなったモジュールの縦アニメーション状態は捨てる
        // (次に出る時はその時点の目標行位置から始まる)。
        animY.keySet().retainAll(modules);

        int targetY = hudY.getValue();
        for (Module m : modules) {
            float target = m.isEnabled() ? 1f : 0f;
            float progress = slide.getOrDefault(m, 0f);
            progress += (target - progress) * ease;
            if (Math.abs(target - progress) < 0.01f) progress = target;
            slide.put(m, progress);
            if (progress <= 0.01f) continue;

            // 新しく出た行は目標位置から始める(横スライドで入場は表現済み)。
            // 既存行は目標行位置へ滑らかに寄るので、上の行が消えた時は下の行が
            // 瞬間移動せずに詰め上がる。消えかけの行は枠を占有せず、その場で
            // 横に消えていく間に下の行が先に詰め上がる(多少重なってよい)。
            float rowY = animY.getOrDefault(m, (float) targetY);
            if (m.isEnabled()) {
                rowY += (targetY - rowY) * ease;
                if (Math.abs(targetY - rowY) < 0.1f) rowY = targetY;
            }
            animY.put(m, rowY);

            String text = displayText(m);
            int textWidth = Fonts.hud().width(mc.textRenderer, text);
            int rowWidth = textWidth + 6;
            int x = baseX + (width - rowWidth) + (int) ((1f - progress) * (rowWidth + MARGIN));
            Fonts.hud().drawText(context, mc.textRenderer, text, x + 3, Math.round(rowY), Theme.rgbOpaque());
            if (m.isEnabled()) targetY += LINE_HEIGHT;
        }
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
            width = Math.max(width, Fonts.hud().width(mc.textRenderer, displayText(m)) + 6);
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
