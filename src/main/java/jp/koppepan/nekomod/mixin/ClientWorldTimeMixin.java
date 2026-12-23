package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.render.Ambience;
import jp.koppepan.nekomod.manager.ModuleManager;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Ambienceの時刻固定(見た目だけ)。空の色・太陽/月の角度・星などは全て
 * World#getTimeOfDay()から計算されるので、ここで日内の時刻部分だけ差し替えれば
 * バニラの計算がそのまま追従する。日数(月齢)は実際の経過日数のまま。
 * サーバー同期される実時刻には触れない。
 *
 * 1.18.2ではgetTimeOfDay()の実体はClientWorldではなく親クラスWorldにある
 * (ClientWorldはオーバーライドしていない)ため、Worldへミックスインしたうえで
 * 実行時に対象がClientWorld(=クライアント側)かどうかをチェックする。
 * ServerWorld(シングルプレイの内蔵サーバー側の実時刻)はこのチェックで弾かれる。
 * 26.4版ClientClockManagerMixinの1.18.2相当。
 */
@Mixin(World.class)
public class ClientWorldTimeMixin {

    @Inject(method = "getTimeOfDay", at = @At("RETURN"), cancellable = true)
    private void nekomod$overrideTime(CallbackInfoReturnable<Long> cir) {
        if (!((Object) this instanceof ClientWorld)) return;
        Module m = ModuleManager.INSTANCE.getModuleByName("Ambience");
        if (!(m instanceof Ambience ambience) || !ambience.isTimeOverrideEnabled()) return;

        long day = Math.floorDiv(cir.getReturnValue(), 24000L);
        cir.setReturnValue(day * 24000L + ambience.getTimeTicks());
    }

}
