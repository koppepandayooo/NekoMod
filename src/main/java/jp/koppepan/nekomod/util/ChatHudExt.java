package jp.koppepan.nekomod.util;

import net.minecraft.text.Text;

/**
 * ChatHudMixinが実装する拡張インターフェース(ダックタイピング用、mixins.jsonには登録しない)。
 * ChatHudインスタンスをこの型にキャストすると、mixinが生やしたメソッドを呼べる。
 */
public interface ChatHudExt {
    /**
     * チャット履歴からcontentが参照として一致する行を1つだけ取り除く。NotificationManagerが
     * 「Mod通知は常に最新の1行だけ表示」を実現するために使う。
     *
     * 判定はTextオブジェクトの参照の同一性で行う。1.18.2のChatHud#addMessage(Text, int)の
     * idは同じidの行を置き換える仕様で、通知行の特定には使えない(通常のチャット行と
     * 衝突しうる)ため、参照そのもので見分ける。
     */
    void nekomod$removeMostRecentByContent(Text content);
}
