package jp.koppepan.nekomod.mixin;

import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.client.multiplayer.chat.GuiMessageSource;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ChatComponent.class)
public interface ChatHudInvoker {
    // 非公開(private)なaddMessageメソッドを外部から呼び出せるようにする
    // (1.21.11ではint idの代わりにMessageSignatureData/MessageIndicatorを取る形になった。
    // どちらもシステムメッセージ扱いのnullで問題ない)
    @Invoker("addMessage")
    void invokeAddMessage(Component message, MessageSignature signature, GuiMessageSource source, GuiMessageTag indicator);
}
