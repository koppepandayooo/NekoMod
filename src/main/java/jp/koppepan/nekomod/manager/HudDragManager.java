package jp.koppepan.nekomod.manager;

import jp.koppepan.nekomod.features.modules.DraggableHud;
import jp.koppepan.nekomod.features.modules.Module;
import net.minecraft.client.MinecraftClient;

/**
 * HudEditorScreenを開いている間、DraggableHud を実装したモジュールをマウスドラッグで
 * 動かせるようにする。実際のマウスイベントの捕捉はHudEditorScreen側で行い、
 * ここには状態と当たり判定だけを持たせている。
 */
public class HudDragManager {
    public static final HudDragManager INSTANCE = new HudDragManager();

    private DraggableHud dragging = null;
    private int offsetX = 0;
    private int offsetY = 0;

    private HudDragManager() {}

    /** クリック位置がドラッグ可能なHUD要素の上なら、ドラッグを開始してtrueを返す。 */
    public boolean tryStartDrag(double mouseX, double mouseY) {
        MinecraftClient mc = MinecraftClient.getInstance();
        int screenWidth = mc.getWindow().getScaledWidth();
        int screenHeight = mc.getWindow().getScaledHeight();

        for (Module m : ModuleManager.INSTANCE.getModules()) {
            if (!m.isEnabled() || m.isHidden() || !(m instanceof DraggableHud)) continue;

            DraggableHud d = (DraggableHud) m;
            if (!d.isHudDraggable()) continue;
            int x = d.getHudX(screenWidth, screenHeight);
            int y = d.getHudY(screenWidth, screenHeight);
            int w = d.getHudWidth();
            int h = d.getHudHeight();

            if (mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h) {
                dragging = d;
                offsetX = (int) mouseX - x;
                offsetY = (int) mouseY - y;
                return true;
            }
        }
        return false;
    }

    public boolean isDragging() {
        return dragging != null;
    }

    public void updateDrag(double mouseX, double mouseY) {
        if (dragging == null) return;
        dragging.setHudPos((int) mouseX - offsetX, (int) mouseY - offsetY);
    }

    public void stopDrag() {
        if (dragging != null) {
            ConfigManager.save();
        }
        dragging = null;
    }

    /** 全てのDraggableHudモジュールの位置をデフォルトに戻す(HUD Resetボタンから呼ばれる)。 */
    public void resetAll() {
        for (Module m : ModuleManager.INSTANCE.getModules()) {
            if (m instanceof DraggableHud) {
                ((DraggableHud) m).resetHudPos();
            }
        }
        ConfigManager.save();
    }
}
