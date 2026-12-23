package jp.koppepan.nekomod.features.modules.client;

import jp.koppepan.nekomod.features.gui.HudEditorScreen;
import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.ModuleCategory;
import jp.koppepan.nekomod.features.setting.BoolSetting;
import jp.koppepan.nekomod.features.setting.IntSetting;
import jp.koppepan.nekomod.features.setting.ButtonSetting;
import jp.koppepan.nekomod.features.setting.Setting;
import jp.koppepan.nekomod.manager.ModuleManager;

import java.util.Arrays;
import java.util.List;

/**
 * HUD表示全体のマスタースイッチ。OFFの間は、HudEditorで個別にONにしてあるHUDモジュール
 * (ModuleCategory.HUD: Watermark等)も一切描画しない。
 * 個別モジュール自身のON/OFF(enabled)は書き換えないので、マスターを戻せば元の状態で再表示される
 * (「フラグは保持し、実際の動作だけ別条件で止める」方針)。
 * 設定はHudEditorを開くボタンだけ(ClickGUIでこのモジュールを右クリックすると出る。旧ClickGUI左下のHudEditorボタンの代わり)。
 * クラス名がHudModuleなのは、バニラのnet.minecraft.client.gui.hud.InGameHudと紛らわしいため(モジュール名は"HUD")。
 */
public class HudModule extends Module {

    public final ButtonSetting openHudEditor = new ButtonSetting("openHudEditor",
            () -> mc.setScreen(new HudEditorScreen()));
    // 視点を動かすとHUD要素が慣性で少しずれて戻る(HudParallax参照)。
    public final BoolSetting parallax = new BoolSetting("parallax", false);
    public final IntSetting parallaxStrength = new IntSetting("parallaxStrength", 5, 1, 10).visible(parallax::getValue);
    // バニラのHUD(ホットバー・体力・チャット等)も一緒に揺らす。照準・全面オーバーレイ・睡眠中の暗転は固定のまま(HudParallaxMixin)。
    public final BoolSetting parallaxOverride = new BoolSetting("parallaxOverride", false).visible(parallax::getValue);

    public HudModule() {
        super("HUD", "Master switch for all HUD elements. When off, HUD modules are hidden even if enabled in the HUD editor. Right-click to open the HUD editor.", ModuleCategory.CLIENT);
        setBindable(false); // Clientカテゴリでキー割り当てが要るのはClickGUIだけ
        this.setEnabled(true);
    }

    @Override
    protected List<Setting<?>> createSettings() {
        return Arrays.asList(openHudEditor, parallax, parallaxStrength, parallaxOverride);
    }

    /**
     * このモジュールをHUDとして描画してよいか。HUDカテゴリ以外はこのスイッチの対象外なので
     * 常にtrue。HUDカテゴリのモジュールは、Hudモジュールが見つからない(想定外)場合も従来どおり描画する。
     */
    public static boolean allowsRender(Module module) {
        if (module.getCategory() != ModuleCategory.HUD) return true;
        Module hud = ModuleManager.INSTANCE.getModuleByName("HUD");
        return !(hud instanceof HudModule) || hud.isEnabled();
    }
}
