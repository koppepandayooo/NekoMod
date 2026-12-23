package jp.koppepan.nekomod.features.modules.seichi;

import jp.koppepan.nekomod.features.setting.IntSetting;
import jp.koppepan.nekomod.features.setting.Setting;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.SlotActionType;

import java.util.Arrays;
import java.util.List;

/**
 * ホットバーのアイテムが減ったら、インベントリ内の同じアイテムで補充する。
 * スロット操作は通常のクリックと同じ種類のものだけを使う。
 */
public class Refill extends SeichiModule {

    public final IntSetting threshold = new IntSetting("threshold", 8, 1, 64);
    public final IntSetting tickDelay = new IntSetting("tickDelay", 1, 0, 20);

    private final ItemStack[] lastSeen = new ItemStack[9];
    private int delayLeft = 0;

    public Refill() {
        super("Refill", "Refills hotbar items from your inventory.");
        Arrays.fill(lastSeen, ItemStack.EMPTY);
    }

    @Override
    public void onEnable() {
        if (!isConnected()) return;
        remember();
        delayLeft = tickDelay.getValue();
    }

    private void remember() {
        if (mc.player == null) return;
        for (int i = 0; i < 9; i++) {
            lastSeen[i] = mc.player.getInventory().getStack(i).copy();
        }
    }

    @Override
    public void onTick() {
        if (!isActive() || mc.player == null || mc.interactionManager == null) return;
        // 画面を開いている間は手動操作と競合するので触らない
        if (mc.currentScreen != null) {
            remember();
            return;
        }
        if (delayLeft > 0) {
            delayLeft--;
            return;
        }

        for (int hotbar = 0; hotbar < 9; hotbar++) {
            ItemStack current = mc.player.getInventory().getStack(hotbar);
            ItemStack before = lastSeen[hotbar];
            boolean needsRefill = !before.isEmpty() && before.isStackable()
                    && (current.isEmpty()
                    || (ItemStack.canCombine(current, before) && current.getCount() <= threshold.getValue()
                    && current.getCount() < current.getMaxCount()));
            if (needsRefill && refillSlot(hotbar, before)) {
                delayLeft = tickDelay.getValue();
                break;
            }
        }
        remember();
    }

    /** メインインベントリから同じアイテムを探してホットバースロットへ移す。 */
    private boolean refillSlot(int hotbar, ItemStack wanted) {
        int syncId = mc.player.currentScreenHandler.syncId;
        // PlayerScreenHandler: 9-35=メインインベントリ, 36-44=ホットバー
        int targetSlot = 36 + hotbar;
        for (int i = 9; i < 36; i++) {
            ItemStack candidate = mc.player.getInventory().getStack(i);
            if (candidate.isEmpty() || !ItemStack.canCombine(candidate, wanted)) continue;
            int sourceSlot = i;
            mc.interactionManager.clickSlot(syncId, sourceSlot, 0, SlotActionType.PICKUP, mc.player);
            mc.interactionManager.clickSlot(syncId, targetSlot, 0, SlotActionType.PICKUP, mc.player);
            // 余りがカーソルに残っていたら元のスロットへ戻す
            if (!mc.player.currentScreenHandler.getCursorStack().isEmpty()) {
                mc.interactionManager.clickSlot(syncId, sourceSlot, 0, SlotActionType.PICKUP, mc.player);
            }
            return true;
        }
        return false;
    }

    @Override
    protected List<Setting<?>> createSettings() {
        return Arrays.asList(threshold, tickDelay);
    }
}
