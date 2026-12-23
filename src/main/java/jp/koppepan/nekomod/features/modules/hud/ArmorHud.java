package jp.koppepan.nekomod.features.modules.hud;

import jp.koppepan.nekomod.features.modules.DraggableHud;
import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.ModuleCategory;
import jp.koppepan.nekomod.features.setting.BoolSetting;
import jp.koppepan.nekomod.features.setting.EnumSetting;
import jp.koppepan.nekomod.features.setting.IntSetting;
import jp.koppepan.nekomod.features.setting.Setting;
import jp.koppepan.nekomod.util.Fonts;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.EquipmentSlot;
import jp.koppepan.nekomod.features.gui.HudEditorScreen;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

/** 装備中の防具と耐久値を表示する。 */
public class ArmorHud extends Module implements DraggableHud {

    private static final EquipmentSlot[] SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final int SLOT_SIZE = 18;
    private static final net.minecraft.world.item.Item[] SAMPLE = {
            Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS
    };
    private static final int COLOR_WHITE = 0xFFFFFFFF;

    public enum DurabilityMode implements EnumSetting.Id {
        PERCENT("Percent"), BAR("Bar"), VALUE("Value");
        private final String id;
        DurabilityMode(String id) { this.id = id; }
        @Override public String saveId() { return id; }
        @Override public String toString() { return id; }
    }

    public final EnumSetting<DurabilityMode> durabilityMode = new EnumSetting<>("durabilityMode", DurabilityMode.PERCENT);
    public final BoolSetting vertical = new BoolSetting("vertical", false);
    public final IntSetting hudX = new IntSetting("hudX", 2);
    public final IntSetting hudY = new IntSetting("hudY", 52);

    public ArmorHud() {
        super("ArmorHud", "Shows equipped armor and durability.", ModuleCategory.HUD);
    }

    @Override
    public void onRenderHUD(GuiGraphicsExtractor context, int screenWidth, int screenHeight) {
        if (mc.player == null) return;
        int x = hudX.getValue();
        int y = hudY.getValue();
        boolean editing = mc.gui.screen() instanceof HudEditorScreen;
        for (int i = 0; i < SLOTS.length; i++) {
            ItemStack stack = mc.player.getItemBySlot(SLOTS[i]);
            // HudEditorでは装備してなくてもサンプルを表示して、位置が分かるようにする
            if (stack.isEmpty() && editing) stack = new ItemStack(SAMPLE[i]);
            if (!stack.isEmpty()) {
                context.item(stack, x, y);
                // 耐久バーはBarモードの時だけ(itemDecorationsがバーを描くため)
                if (durabilityMode.getValue() == DurabilityMode.BAR) {
                    context.itemDecorations(mc.font, stack, x, y);
                }
                if (durabilityMode.getValue() != DurabilityMode.BAR && stack.isDamageableItem()) {
                    int remaining = stack.getMaxDamage() - stack.getDamageValue();
                    String text = durabilityMode.getValue() == DurabilityMode.PERCENT
                            ? Math.round(remaining * 100f / stack.getMaxDamage()) + "%"
                            : String.valueOf(remaining);
                    // アイコン幅に収まるよう文字を縮小して描く
                    float scale = 0.6f;
                    int textWidth = Fonts.hud().width(mc.font, text);
                    int tx = vertical.getValue() ? x + SLOT_SIZE : x + Math.round((16 - textWidth * scale) / 2);
                    int ty = vertical.getValue() ? y + 5 : y + 17;
                    context.pose().pushMatrix();
                    context.pose().translate(tx, ty);
                    context.pose().scale(scale, scale);
                    Fonts.hud().drawText(context, mc.font, text, 0, 0, COLOR_WHITE);
                    context.pose().popMatrix();
                }
            }
            if (vertical.getValue()) y += SLOT_SIZE;
            else x += SLOT_SIZE;
        }
    }

    @Override
    public int getHudX(int screenWidth, int screenHeight) { return hudX.getValue(); }

    @Override
    public int getHudY(int screenWidth, int screenHeight) { return hudY.getValue(); }

    @Override
    public int getHudWidth() { return vertical.getValue() ? SLOT_SIZE + 24 : SLOTS.length * SLOT_SIZE; }

    @Override
    public int getHudHeight() { return vertical.getValue() ? SLOTS.length * SLOT_SIZE : SLOT_SIZE + 11; }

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
        return List.of(durabilityMode, vertical, hudX, hudY);
    }
}
