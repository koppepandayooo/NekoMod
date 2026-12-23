package jp.koppepan.nekomod.util;

import net.minecraft.network.chat.Component;

/**
 * ChatHudMixinが実装する拡張インターフェース(ダックタイピング用、mixins.jsonには登録しない)。
 * ChatHudインスタンスをこの型にキャストすると、mixinが生やしたメソッドを呼べる。
 */
public interface ChatHudExt {
    /**
     * チャット履歴からcontentが参照として一致する行を1つだけ取り除く。NotificationManagerが
     * 「Mod通知は常に最新の1行だけ表示」を実現するために使う。
     *
     * 判定はTextオブジェクトの参照の同一性で行う。ViaFabricPlus
     * (features.v1_18_2.MixinChatComponent)が接続先1.18.2以下のサーバーでは`addMessage(...)`の
     * tag引数をnullにする仕様があるため、タグ文字列での判定は使えない
     * (実機・ソース両方で確認済み)。参照自体はVFPがtagを消しても無傷なので影響を受けない。
     */
    void nekomod$removeMostRecentByContent(Component content);
}
