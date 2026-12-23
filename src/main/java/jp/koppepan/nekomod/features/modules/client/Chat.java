package jp.koppepan.nekomod.features.modules.client;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.ModuleCategory;
import jp.koppepan.nekomod.features.setting.BoolSetting;
import jp.koppepan.nekomod.features.setting.Setting;

import java.util.List;

/**
 * チャットまわりの改善。タイムスタンプ表示、新着メッセージのスライドアニメーションと、
 * 履歴の上限撤廃。フックはChatHudMixin側にある。
 */
public class Chat extends Module {

    public final BoolSetting timestamps = new BoolSetting("timestamps", true);
    public final BoolSetting animation = new BoolSetting("animation", true);
    public final BoolSetting infiniteHistory = new BoolSetting("infiniteHistory", true);

    public Chat() {
        super("Chat", "Chat timestamps, slide-in animation and unlimited history.", ModuleCategory.CLIENT);
        setBindable(false); // Clientカテゴリでキー割り当てが要るのはClickGUIだけ
    }

    public boolean isTimestampsEnabled() { return isEnabled() && timestamps.getValue(); }
    public boolean isAnimationEnabled() { return isEnabled() && animation.getValue(); }
    public boolean isInfiniteEnabled() { return isEnabled() && infiniteHistory.getValue(); }

    @Override
    protected List<Setting<?>> createSettings() {
        return List.of(timestamps, animation, infiniteHistory);
    }
}
