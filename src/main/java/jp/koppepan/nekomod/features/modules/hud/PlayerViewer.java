package jp.koppepan.nekomod.features.modules.hud;

import jp.koppepan.nekomod.features.modules.DraggableHud;
import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.ModuleCategory;
import jp.koppepan.nekomod.features.setting.IntSetting;
import jp.koppepan.nekomod.features.setting.Setting;
import jp.koppepan.nekomod.util.DrawContext;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;

import java.util.List;

/** HUDに自キャラの3Dプレビューを表示する(装備・ポーズ込みの実状態)。 */
public class PlayerViewer extends Module implements DraggableHud {

    private static final int AUTO = Integer.MIN_VALUE;
    private static final int DEFAULT_WIDTH = 76;
    private static final int DEFAULT_HEIGHT = 104;
    // バニラのインベントリプレビューが使っている固定scale値
    private static final float BASE_SCALE = 30f;
    private static final float ROTATION_Y_DEG = 30f;

    public final IntSetting size = new IntSetting("size", 100, 50, 200).format(v -> v + "%");
    public final IntSetting hudX = new IntSetting("hudX", AUTO);
    public final IntSetting hudY = new IntSetting("hudY", AUTO);

    public PlayerViewer() {
        super("PlayerViewer", "Shows a live 3D preview of your character on the HUD.", ModuleCategory.HUD);
    }

    @Override
    public void onRenderHUD(DrawContext context, int screenWidth, int screenHeight) {
        if (mc.player == null || mc.world == null) return;
        int x = getHudX(screenWidth, screenHeight);
        int y = getHudY(screenWidth, screenHeight);
        int scale = Math.round(BASE_SCALE * (size.getValue() / 100f));
        // InventoryScreen.drawEntityは中心X・足元Y・scaleで描く。枠の中央に来るよう変換する
        // (身長約1.8ブロック×scaleが描画高さの目安)。
        int centerX = x + getHudWidth() / 2;
        int feetY = y + Math.round((getHudHeight() + 1.8f * scale) / 2f);
        // drawEntityはマウスオフセットから向きを決める(atan(mouseX/40)*20度)。
        // 固定のROTATION_Y_DEGを向かせるため、逆算したmouseXを渡す(mouseY=0で水平)。
        float mouseX = (float) (40.0 * Math.tan(ROTATION_Y_DEG / 20.0));
        InventoryScreen.drawEntity(centerX, feetY, scale, mouseX, 0f, mc.player);
    }

    @Override
    public int getHudX(int screenWidth, int screenHeight) {
        return hudX.getValue() == AUTO ? screenWidth - getHudWidth() - 12 : hudX.getValue();
    }

    @Override
    public int getHudY(int screenWidth, int screenHeight) {
        return hudY.getValue() == AUTO ? (screenHeight - getHudHeight()) / 2 : hudY.getValue();
    }

    @Override
    public int getHudWidth() { return Math.round(DEFAULT_WIDTH * (size.getValue() / 100f)); }

    @Override
    public int getHudHeight() { return Math.round(DEFAULT_HEIGHT * (size.getValue() / 100f)); }

    @Override
    public void setHudPos(int x, int y) { hudX.setValue(x); hudY.setValue(y); }

    @Override
    public void resetHudPos() { hudX.resetToDefault(); hudY.resetToDefault(); }

    @Override
    protected List<Setting<?>> createSettings() {
        return List.of(size, hudX, hudY);
    }
}
