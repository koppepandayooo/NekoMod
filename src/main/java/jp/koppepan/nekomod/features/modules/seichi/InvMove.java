package jp.koppepan.nekomod.features.modules.seichi;

import jp.koppepan.nekomod.features.setting.BoolSetting;
import jp.koppepan.nekomod.features.setting.Setting;
import net.minecraft.client.gui.screen.ingame.AnvilScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;

import java.util.Arrays;
import java.util.List;

/**
 * インベントリ/コンテナ画面を開いている間も移動キーで動けるようにする。
 * 実際のキー状態の反映はClientPlayerEntityMixinから呼ばれるupdateKeys()で行う。
 * 文字入力のある画面(チャット・看板・本・金床等)では一切触らない。
 */
public class InvMove extends SeichiModule {

    public final BoolSetting jump = new BoolSetting("jump", true);
    public final BoolSetting sneak = new BoolSetting("sneak", true);
    public final BoolSetting sprint = new BoolSetting("sprint", true);

    /** Mixinから参照するためのインスタンス(ModuleManager登録時に生成される)。 */
    public static InvMove instance;

    public InvMove() {
        super("InvMove", "Move while your inventory is open.");
        instance = this;
    }

    /** 今開いている画面で移動を許可してよいか。コンテナ系画面だけを対象にする。 */
    public boolean shouldMove() {
        if (!isActive() || mc.player == null) return false;
        if (!(mc.currentScreen instanceof HandledScreen)) return false;
        // 金床は名前入力欄があるので除外
        return !(mc.currentScreen instanceof AnvilScreen);
    }

    /** 物理キーの押下状態を移動系キーバインドへ反映する。 */
    public void updateKeys() {
        if (!shouldMove()) return;
        long window = mc.getWindow().getHandle();
        apply(window, mc.options.forwardKey);
        apply(window, mc.options.backKey);
        apply(window, mc.options.leftKey);
        apply(window, mc.options.rightKey);
        if (jump.getValue()) apply(window, mc.options.jumpKey);
        if (sneak.getValue()) apply(window, mc.options.sneakKey);
        if (sprint.getValue()) apply(window, mc.options.sprintKey);
    }

    private static void apply(long window, KeyBinding binding) {
        InputUtil.Key key = binding.getDefaultKey();
        // バインドがマウスボタン等の場合は対象外(キーコードが負になる)
        if (key.getCode() < 0) return;
        // 現在のバインド先キーを見るため、bound keyからコードを取る
        int code = InputUtil.fromTranslationKey(binding.getBoundKeyTranslationKey()).getCode();
        if (code < 0) return;
        binding.setPressed(InputUtil.isKeyPressed(window, code));
    }

    @Override
    protected List<Setting<?>> createSettings() {
        return Arrays.asList(jump, sneak, sprint);
    }
}
