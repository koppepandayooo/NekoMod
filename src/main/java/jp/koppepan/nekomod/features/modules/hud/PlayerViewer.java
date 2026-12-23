package jp.koppepan.nekomod.features.modules.hud;

import jp.koppepan.nekomod.features.modules.DraggableHud;
import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.ModuleCategory;
import jp.koppepan.nekomod.features.setting.IntSetting;
import jp.koppepan.nekomod.features.setting.Setting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.joml.Quaternionf;
import org.joml.Vector3f;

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
    public void onRenderHUD(GuiGraphicsExtractor context, int screenWidth, int screenHeight) {
        if (mc.player == null || mc.level == null) return;
        int x = getHudX(screenWidth, screenHeight);
        int y = getHudY(screenWidth, screenHeight);
        float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        EntityRenderState state = mc.getEntityRenderDispatcher().extractEntity(mc.player, partialTick);
        float boundingHeight = state.boundingBoxHeight > 0f ? state.boundingBoxHeight : 1.8f;
        float scale = BASE_SCALE * (size.getValue() / 100f);
        Vector3f translation = new Vector3f(0f, boundingHeight / 2f + 0.0625f, 0f);
        // この描画経路は座標系が反転しているため、バニラと同じくrotateZ(180°)が土台
        Quaternionf rotation = new Quaternionf().rotateZ((float) Math.PI)
                .rotateY((float) Math.toRadians(ROTATION_Y_DEG));
        context.entity(state, scale, translation, rotation, null, x, y, x + getHudWidth(), y + getHudHeight());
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
