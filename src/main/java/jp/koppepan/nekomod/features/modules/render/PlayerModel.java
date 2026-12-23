package jp.koppepan.nekomod.features.modules.render;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.ModuleCategory;
import jp.koppepan.nekomod.features.setting.BoolSetting;
import jp.koppepan.nekomod.features.setting.EnumSetting;
import jp.koppepan.nekomod.features.setting.IntSetting;
import jp.koppepan.nekomod.features.setting.Setting;

import java.util.List;

/**
 * プレイヤーモデルの見た目変更(頭・全体の大きさ、スニーク姿勢)。自分の画面だけ。
 * 対象はTarget設定で自分/自分以外/両方を選べる。
 * フックはPlayerEntityRendererMixin(全体スケール)とBipedEntityModelMixin(頭スケール/スニーク姿勢)。
 */
public class PlayerModel extends Module {

    public enum Target implements EnumSetting.Id {
        SELF("Self"), OTHERS("Others"), BOTH("Both");

        private final String id;
        Target(String id) { this.id = id; }
        @Override public String saveId() { return id; }
        @Override public String toString() { return id; }
    }

    public final EnumSetting<Target> target = new EnumSetting<>("target", Target.SELF);
    public final IntSetting headScale = new IntSetting("headScale", 100, 50, 200).format(v -> v + "%");
    public final IntSetting skinScale = new IntSetting("skinScale", 100, 50, 200).format(v -> v + "%");
    public final BoolSetting sneakPose = new BoolSetting("sneakPose", false);

    public PlayerModel() {
        super("PlayerModel", "Changes player model size and pose (your screen only).", ModuleCategory.RENDER);
    }

    /** self=trueが自分のプレイヤー。Target設定で対象かどうかを返す。 */
    public boolean appliesTo(boolean self) {
        return switch (target.getValue()) {
            case SELF -> self;
            case OTHERS -> !self;
            case BOTH -> true;
        };
    }

    @Override
    protected List<Setting<?>> createSettings() {
        return List.of(target, headScale, skinScale, sneakPose);
    }
}
