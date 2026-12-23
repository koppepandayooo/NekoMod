package jp.koppepan.nekomod.features.modules.render;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.ModuleCategory;
import jp.koppepan.nekomod.features.setting.BoolSetting;
import jp.koppepan.nekomod.features.setting.Setting;

import java.util.List;

/**
 * 視界に割り込んでくる描画をカットする。実際のフックは各Mixin側
 * (NoRenderMixin / ToastManagerMixin / BossBarHudMixin 等)。
 */
public class NoRender extends Module {

    public final BoolSetting cameraOverlays = new BoolSetting("cameraOverlays", true);
    public final BoolSetting sleepOverlay = new BoolSetting("sleepOverlay", false);
    public final BoolSetting toast = new BoolSetting("toast", true);
    public final BoolSetting potionIcons = new BoolSetting("potionIcons", false);
    public final BoolSetting armor = new BoolSetting("armor", false);
    public final BoolSetting weather = new BoolSetting("weather", false);
    public final BoolSetting fog = new BoolSetting("fog", false);
    public final BoolSetting eating = new BoolSetting("eating", false);
    public final BoolSetting blockBreak = new BoolSetting("blockBreak", false);
    public final BoolSetting potionParticles = new BoolSetting("potionParticles", false);
    public final BoolSetting bossbar = new BoolSetting("bossbar", false);

    public NoRender() {
        super("NoRender", "Cuts camera overlays, sleep darkening, toast notifications, potion icons, armor, weather, fog, eating/block-break/potion particles, and the boss bar.", ModuleCategory.RENDER);
    }

    public boolean isHidingCameraOverlays() { return isEnabled() && cameraOverlays.getValue(); }
    public boolean isHidingSleepOverlay() { return isEnabled() && sleepOverlay.getValue(); }
    public boolean isHidingToast() { return isEnabled() && toast.getValue(); }
    public boolean isHidingPotionIcons() { return isEnabled() && potionIcons.getValue(); }
    public boolean isHidingArmor() { return isEnabled() && armor.getValue(); }
    public boolean isHidingWeather() { return isEnabled() && weather.getValue(); }
    public boolean isHidingFog() { return isEnabled() && fog.getValue(); }
    public boolean isHidingEating() { return isEnabled() && eating.getValue(); }
    public boolean isHidingBlockBreak() { return isEnabled() && blockBreak.getValue(); }
    public boolean isHidingPotionParticles() { return isEnabled() && potionParticles.getValue(); }
    public boolean isHidingBossbar() { return isEnabled() && bossbar.getValue(); }

    @Override
    protected List<Setting<?>> createSettings() {
        return List.of(cameraOverlays, sleepOverlay, toast, potionIcons, armor,
                weather, fog, eating, blockBreak, potionParticles, bossbar);
    }
}
