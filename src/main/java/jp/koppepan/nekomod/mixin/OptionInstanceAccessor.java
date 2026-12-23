package jp.koppepan.nekomod.mixin;

import net.minecraft.client.OptionInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * OptionInstance#set()は内部のonValueUpdateコールバックも呼んでしまう(ナレーター設定の場合、
 * これが新しい状態を音声で読み上げる処理に繋がっている)。無音で値だけ書き換えたい時は
 * こちらのAccessor経由でvalueフィールドへ直接書き込むことでコールバックを回避する。
 */
@Mixin(OptionInstance.class)
public interface OptionInstanceAccessor<T> {
    @Accessor("value")
    void nekomod$setValue(T value);
}
