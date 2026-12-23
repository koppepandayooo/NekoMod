package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.features.modules.seichi.BreakTimer;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.sound.SoundManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 整地スキルのクールダウン完了音(entity.arrow.hit_player)をBreakTimerへ知らせる。 */
@Mixin(SoundManager.class)
public class SoundManagerMixin {

    @Inject(method = "play(Lnet/minecraft/client/sound/SoundInstance;)V", at = @At("HEAD"))
    private void nekomod$onPlay(SoundInstance sound, CallbackInfo ci) {
        if (BreakTimer.instance == null) return;
        if ("entity.arrow.hit_player".equals(sound.getId().getPath())) {
            BreakTimer.instance.onArrowHitPlayer();
        }
    }
}
