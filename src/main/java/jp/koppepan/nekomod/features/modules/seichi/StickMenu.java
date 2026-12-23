package jp.koppepan.nekomod.features.modules.seichi;


import jp.koppepan.nekomod.manager.NotificationManager;
import jp.koppepan.nekomod.util.Lang;
import org.lwjgl.glfw.GLFW;

/**
 * 棒メニューを開く(/stickmenu)。バインドしたキーをShiftと同時押しすると
 * /stickmenu b(Bメニュー)を送る。別モジュールに分けず修飾キーだけで切り替えているのは、
 * A/Bどちらも「棒メニューを開く」という同じ一瞬の動作のバリエーションでしかなく、
 * わざわざ2つ目のキーバインドを覚えてもらうほどのものではないと判断したため。
 */
public class StickMenu extends SeichiModule {
    public StickMenu() {
        super("StickMenu", "Opens the stick menu.");
        this.setSilent(true); // 自分でonEnable内で通知するので汎用通知は不要
    }

    @Override
    public void onEnable() {
        // 整地サーバー外ではコマンドを送らない(toggle経由でなくても効くよう二重に防ぐ)
        if (mc.player != null && isConnected()) {
            boolean shiftHeld = isShiftHeld();
            mc.player.sendChatMessage(shiftHeld ? "/stickmenu b" : "/stickmenu");
            String label = shiftHeld ? getDisplayName() + " B" : getDisplayName();
            NotificationManager.sendNotification(label + Lang.get("stickMenuSuccessSuffix"));
        }
        this.setEnabled(false);
    }

    private boolean isShiftHeld() {
        long window = mc.getWindow().getHandle();
        return GLFW.glfwGetKey(window, GLFW.GLFW_KEY_LEFT_SHIFT) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(window, GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS;
    }
}