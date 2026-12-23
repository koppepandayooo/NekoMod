/*
 * AutoSwitch module for NekoMod (Minecraft 1.18.2 build).
 *
 * Tool-selection behaviour ported/adapted from Fabric-Autoswitch
 * (https://github.com/dexman545/Fabric-Autoswitch) by dexman545,
 * licensed under the GNU Lesser General Public License v3.0 (LGPL-3.0).
 * This file is distributed under the terms of the LGPL-3.0.
 */
package jp.koppepan.nekomod.features.modules.seichi;

import jp.koppepan.nekomod.features.setting.BoolSetting;
import jp.koppepan.nekomod.features.setting.Setting;
import net.minecraft.block.BlockState;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.Entity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.MiningToolItem;
import net.minecraft.item.ShearsItem;
import net.minecraft.item.SwordItem;
import net.minecraft.util.math.BlockPos;

import java.util.Arrays;
import java.util.List;

/**
 * ブロックを掘り始めた時/敵を攻撃した時に、ホットバー内で一番適した道具へ持ち替える。
 * 選定の考え方(採掘速度・エンチャント・適正ツールを総合評価し、同点なら現在の持ち物、
 * 次に左のスロットを優先)はFabric-Autoswitchの挙動を移植したもの。
 * 設定ファイル方式は使わず、整地向けの既定値+ClickGUI設定に簡略化している。
 */
public class AutoSwitch extends SeichiModule {

    public final BoolSetting switchBack = new BoolSetting("switchBack", true);
    public final BoolSetting preferSilkTouch = new BoolSetting("preferSilkTouch", false);
    public final BoolSetting preferFortune = new BoolSetting("preferFortune", false);
    public final BoolSetting forEntities = new BoolSetting("forEntities", true);
    public final BoolSetting keepDurability = new BoolSetting("keepDurability", false);

    private int previousSlot = -1;
    private int restoreDelay = 0;

    /** Mixinから参照するためのインスタンス(ModuleManager登録時に生成される)。 */
    public static AutoSwitch instance;

    public AutoSwitch() {
        super("AutoSwitch", "Switches to the best tool automatically.");
        instance = this;
    }

    /** ブロック攻撃開始時に呼ばれる(ClientPlayerInteractionManagerMixin)。 */
    public void onAttackBlock(BlockPos pos) {
        if (!isActive() || mc.player == null || mc.world == null) return;
        BlockState state = mc.world.getBlockState(pos);
        int best = bestSlotForBlock(state);
        switchTo(best);
    }

    /** エンティティ攻撃時に呼ばれる(ClientPlayerInteractionManagerMixin)。 */
    public void onAttackEntity(Entity target) {
        if (!isActive() || !forEntities.getValue() || mc.player == null) return;
        int best = bestSlotForEntity();
        switchTo(best);
    }

    private void switchTo(int slot) {
        if (slot < 0) return;
        PlayerInventory inv = mc.player.getInventory();
        if (inv.selectedSlot == slot) return;
        if (switchBack.getValue() && previousSlot < 0) {
            previousSlot = inv.selectedSlot;
        }
        inv.selectedSlot = slot;
        restoreDelay = 20;
    }

    @Override
    public void onTick() {
        // 整地サーバー外では持ち戻しも含め一切動かない(切断・他サーバー移動時の残留防止)
        if (!isActive()) {
            previousSlot = -1;
            return;
        }
        if (!switchBack.getValue() || previousSlot < 0 || mc.player == null) return;
        // 攻撃ボタンを押している間は戻さない
        if (mc.options.attackKey.isPressed()) {
            restoreDelay = 20;
            return;
        }
        if (--restoreDelay <= 0) {
            mc.player.getInventory().selectedSlot = previousSlot;
            previousSlot = -1;
        }
    }

    @Override
    public void onDisable() {
        previousSlot = -1;
    }

    private int bestSlotForBlock(BlockState state) {
        PlayerInventory inv = mc.player.getInventory();
        int bestSlot = -1;
        double bestScore = -1;
        for (int i = 0; i < 9; i++) {
            ItemStack stack = inv.getStack(i);
            double score = scoreForBlock(stack, state);
            if (score <= 0) continue;
            // 同点なら現在の持ち物を優先し、それ以外は左のスロットを優先する
            boolean tie = Math.abs(score - bestScore) < 0.0001;
            if (score > bestScore || (tie && i == inv.selectedSlot)) {
                bestScore = score;
                bestSlot = i;
            }
        }
        return bestSlot;
    }

    private double scoreForBlock(ItemStack stack, BlockState state) {
        if (stack.isEmpty()) return 0;
        if (keepDurability.getValue() && stack.isDamageable()
                && stack.getMaxDamage() - stack.getDamage() <= 1) {
            return 0;
        }
        float speed = stack.getMiningSpeedMultiplier(state);
        boolean suitable = stack.isSuitableFor(state);
        boolean isTool = stack.getItem() instanceof MiningToolItem || stack.getItem() instanceof ShearsItem;
        if (!isTool && speed <= 1.0f) return 0;

        double score = speed;
        if (suitable) score += 100;
        int efficiency = EnchantmentHelper.getLevel(Enchantments.EFFICIENCY, stack);
        if (efficiency > 0 && speed > 1.0f) {
            score += efficiency * efficiency + 1;
        }
        if (preferSilkTouch.getValue()) {
            score += EnchantmentHelper.getLevel(Enchantments.SILK_TOUCH, stack) * 50;
        }
        if (preferFortune.getValue()) {
            score += EnchantmentHelper.getLevel(Enchantments.FORTUNE, stack) * 10;
        }
        return score;
    }

    private int bestSlotForEntity() {
        PlayerInventory inv = mc.player.getInventory();
        int bestSlot = -1;
        double bestScore = -1;
        for (int i = 0; i < 9; i++) {
            ItemStack stack = inv.getStack(i);
            if (stack.isEmpty()) continue;
            if (!(stack.getItem() instanceof SwordItem) && !(stack.getItem() instanceof MiningToolItem)) continue;
            if (keepDurability.getValue() && stack.isDamageable()
                    && stack.getMaxDamage() - stack.getDamage() <= 1) continue;
            double score = attackDamage(stack);
            score += EnchantmentHelper.getLevel(Enchantments.SHARPNESS, stack) * 0.5;
            boolean tie = Math.abs(score - bestScore) < 0.0001;
            if (score > bestScore || (tie && i == inv.selectedSlot)) {
                bestScore = score;
                bestSlot = i;
            }
        }
        return bestSlot;
    }

    private double attackDamage(ItemStack stack) {
        double[] damage = {1.0};
        stack.getAttributeModifiers(net.minecraft.entity.EquipmentSlot.MAINHAND)
                .get(EntityAttributes.GENERIC_ATTACK_DAMAGE)
                .forEach(modifier -> damage[0] += modifier.getValue());
        return damage[0];
    }

    @Override
    protected List<Setting<?>> createSettings() {
        return Arrays.asList(switchBack, preferSilkTouch, preferFortune, forEntities, keepDurability);
    }
}
