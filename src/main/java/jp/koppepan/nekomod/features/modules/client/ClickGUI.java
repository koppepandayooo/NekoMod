package jp.koppepan.nekomod.features.modules.client;

import jp.koppepan.nekomod.features.gui.ClickGUIScreen;
import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.ModuleCategory;
import jp.koppepan.nekomod.features.setting.BoolSetting;
import jp.koppepan.nekomod.features.setting.ColorSetting;
import jp.koppepan.nekomod.features.setting.EnumSetting;
import jp.koppepan.nekomod.features.setting.IntSetting;
import jp.koppepan.nekomod.features.setting.Setting;
import com.mojang.blaze3d.platform.InputConstants;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ClickGUI extends Module {

    // モジュール行にホバーした時の説明文ツールチップ(ClickGUIScreen/HudEditorScreen参照)を
    // まるごと無効化するスイッチ。
    public final BoolSetting description = new BoolSetting("description", true);

    // ClickGUIを開いている間、背景のゲーム画面にブラー(ぼかし)をかける
    // (ClickGUIScreen#extractBackgroundでblurBeforeThisStratumを呼ぶ)。
    // 強さはバニラのメニュー背景ぼかし設定に従う(強さ設定は持たない)。
    public final BoolSetting blur = new BoolSetting("blur", true);

    // テーマ全体のGlobal ColorはInterfaceモジュールへ移動した(Theme.java参照)。ここではClickGUI
    // パネル自体だけの色を個別に指定できるようにする(デフォルトはGlobal追従=今まで通りの見た目)。
    public final ColorSetting color = new ColorSetting(ColorSetting.Mode.GLOBAL, 0, 255, 255);
    // Gradient中、行ごとに位相をずらして流れる向き。列挙型はInterfaceの物をそのまま流用する
    // (同じ「上/下」の概念なので、モジュールをまたいでも重複させる必要が無い)。
    public final EnumSetting<Interface.GradientDirection> gradientDirection =
            new EnumSetting<>("gradientDirection", Interface.GradientDirection.DOWN);

    // HudEditorScreenの「HUD」パネルの位置。HudEditorScreen自体はModuleを持たないため、
    // ここ(ClickGUIの設定)に間借りして保存している。AUTOのままなら画面右下に自動配置される。
    public static final int AUTO = Integer.MIN_VALUE;
    public final IntSetting hudPanelX = new IntSetting("hudPanelX", AUTO);
    public final IntSetting hudPanelY = new IntSetting("hudPanelY", AUTO);

    // カテゴリごとの列位置。列を個別にドラッグできるよう、カテゴリごとに座標を持つ。
    private final Map<ModuleCategory, IntSetting> columnX = new HashMap<>();
    private final Map<ModuleCategory, IntSetting> columnY = new HashMap<>();

    // HudEditorScreenのカテゴリ別パネル(HUD以外)の位置。HUDパネルは上のhudPanelX/Yを使う
    // (既存の保存設定を壊さないため)。AUTOのままならHudEditorScreen側で自動配置する。
    private final Map<ModuleCategory, IntSetting> hudPanelXs = new HashMap<>();
    private final Map<ModuleCategory, IntSetting> hudPanelYs = new HashMap<>();

    public ClickGUI() {
        super("ClickGUI", "Opens the module list and settings screen.", ModuleCategory.CLIENT);
        this.setKeyBind(InputConstants.KEY_K);
        // GUIの開閉は見れば分かるので通知は出さない
        this.setSilent(true);


        color.withExtraGradientSetting(gradientDirection);
    }

    public boolean isDirectionUp() { return gradientDirection.getValue() == Interface.GradientDirection.UP; }

    // アドオンが後からカテゴリを登録しても列位置を持てるよう、初回アクセス時に作る。
    // デフォルトXは登録順のslot(HUDは列に出ないため数えない)から決める。
    public IntSetting getColumnX(ModuleCategory category) {
        return columnX.computeIfAbsent(category, cat -> {
            int slot = 0;
            for (ModuleCategory c : ModuleCategory.values()) {
                if (c == cat) break;
                if (c != ModuleCategory.HUD) slot++;
            }
            return new IntSetting("col" + cat.name() + "X", 60 + slot * 104);
        });
    }

    public IntSetting getColumnY(ModuleCategory category) {
        return columnY.computeIfAbsent(category, cat -> new IntSetting("col" + cat.name() + "Y", 50));
    }

    // アドオンが後からカテゴリを登録してもHudEditorのパネル位置を持てるよう、初回アクセス時に作る。
    public IntSetting getHudPanelX(ModuleCategory category) {
        if (category == ModuleCategory.HUD) return hudPanelX;
        return hudPanelXs.computeIfAbsent(category,
                cat -> new IntSetting("hudPanel" + cat.name() + "X", AUTO));
    }

    public IntSetting getHudPanelY(ModuleCategory category) {
        if (category == ModuleCategory.HUD) return hudPanelY;
        return hudPanelYs.computeIfAbsent(category,
                cat -> new IntSetting("hudPanel" + cat.name() + "Y", AUTO));
    }

    public void resetHudPanelPositions() {
        hudPanelX.resetToDefault();
        hudPanelY.resetToDefault();
        for (IntSetting s : hudPanelXs.values()) s.resetToDefault();
        for (IntSetting s : hudPanelYs.values()) s.resetToDefault();
    }

    public void resetColumnPositions() {
        for (IntSetting s : columnX.values()) s.resetToDefault();
        for (IntSetting s : columnY.values()) s.resetToDefault();
    }

    @Override
    public void onEnable() {
        if (mc.gui.screen() == null) {
            mc.gui.setScreen(new ClickGUIScreen());
        }
    }

    @Override
    protected List<Setting<?>> createSettings() {
        List<Setting<?>> list = new ArrayList<>();
        list.add(description);
        list.add(blur);
        list.addAll(color.leafSettings());
        list.add(hudPanelX);
        list.add(hudPanelY);
        for (ModuleCategory cat : ModuleCategory.values()) {
            list.add(getColumnX(cat));
            list.add(getColumnY(cat));
            if (cat != ModuleCategory.HUD) {
                list.add(getHudPanelX(cat));
                list.add(getHudPanelY(cat));
            }
        }
        return list;
    }

    @Override
    protected List<ColorSetting> createColorSettings() {
        return List.of(color);
    }
}
