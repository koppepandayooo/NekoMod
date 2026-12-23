package jp.koppepan.nekomod.client;

import jp.koppepan.nekomod.api.NekoAddon;
import jp.koppepan.nekomod.features.modules.ModuleCategory;
import jp.koppepan.nekomod.util.DrawContext;
import jp.koppepan.nekomod.util.HudParallax;
import jp.koppepan.nekomod.features.gui.ClickGUIScreen;
import jp.koppepan.nekomod.features.gui.HudEditorScreen;
import jp.koppepan.nekomod.features.modules.DraggableHud;
import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.client.HudModule;
import jp.koppepan.nekomod.features.modules.client.Interface;
import jp.koppepan.nekomod.manager.ConfigManager;
import jp.koppepan.nekomod.manager.ModuleManager;
import jp.koppepan.nekomod.manager.NotificationManager;
import jp.koppepan.nekomod.util.Lang;
import jp.koppepan.nekomod.util.DarkTitleBar;
import jp.koppepan.nekomod.util.WindowTitle;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.ChatHud;
import net.minecraft.client.util.InputUtil;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.config.Configurator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class NekoModClient implements ClientModInitializer {

    public static final Logger LOGGER = LoggerFactory.getLogger("NekoMod");

    private boolean isFirstRun = false;

    @Override
    public void onInitializeClient() {
        ModuleManager.INSTANCE.init();
        loadAddons();
        isFirstRun = ConfigManager.load();

        // ChatHud.addMessage() はバニラ側で毎回 LOGGER.info("[CHAT] {}", ...) しているため、
        // Notificationのトグル通知(Chatモード)を送るたびにログが埋まってしまう。
        // チャット表示自体はそのまま残したいので、ChatHud専用のロガーだけ黙らせる。
        // ロガー名はChatHudの実行時クラス名なので、Yarn名を文字列で決め打ちすると
        // 配布版(intermediary名)では一致せず効かない。ChatHud.class.getName()なら参照が
        // remapJarで正しく書き換わり、開発・配布どちらでも実際のロガー名と一致する。
        Configurator.setLevel(ChatHud.class.getName(), Level.WARN);

        Module clickGuiMod = ModuleManager.INSTANCE.getModuleByName("ClickGUI");
        if (clickGuiMod != null) clickGuiMod.setEnabled(false);

        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> ConfigManager.save());

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            if (isFirstRun) {
                isFirstRun = false;
                NotificationManager.sendChatNotification(Lang.get("firstRunTip"));
            }
        });

        // タイトル画面の時点から表示したいので、プレイヤー不在(ワールド未参加)でも毎tick動かす
        ClientTickEvents.END_CLIENT_TICK.register(client -> { WindowTitle.update(); DarkTitleBar.update(); });

        // disableNarratorはタイトル画面でも効かせたいので、プレイヤー不在でもInterfaceだけtickする
        // (ワールド内ではModuleManager.onTick()側でも呼ばれるが、冪等なので問題ない)。
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            Module iface = ModuleManager.INSTANCE.getModuleByName("Interface");
            if (iface instanceof Interface && iface.isEnabled()) iface.onTick();
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null) return;

            long windowHandle = client.getWindow().getHandle();
            for (Module m : ModuleManager.INSTANCE.getModules()) {
                if (m.getKeyBind() > 0 && client.currentScreen == null) {
                    boolean isPressed = InputUtil.isKeyPressed(windowHandle, m.getKeyBind());
                    // isHidden()中のモジュールはUIからも操作できないので、キーバインドも無反応にする
                    // (隠れている間にトグルすると、isEnabled()が変化しないまま「OFF」通知だけ出る
                    // 不具合があった)。wasKeyPressed自体は隠れている間も追跡を続け、押しっぱなしの
                    // まま表示状態が変わった時に誤発火しないようにする。
                    if (m.isHoldBind() && !m.isHidden()) {
                        // 長押しバインド: 押してる間だけON、離すとOFF(通知・保存なし)
                        if (isPressed != m.isEnabled()) m.toggle();
                    } else if (isPressed && !m.wasKeyPressed && !m.isHidden()) {
                        m.toggle();
                        if (!m.isSilent()) {
                            NotificationManager.sendToggleNotification(m.getDisplayName(), m.isEnabled());
                        }
                        ConfigManager.save();
                    }
                    m.wasKeyPressed = isPressed;
                }
            }
            ModuleManager.INSTANCE.onTick();
        });

        HudRenderCallback.EVENT.register((matrices, tickDelta) -> {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.player == null) return;
            DrawContext context = DrawContext.wrap(matrices, 0, 0, tickDelta);
            int screenWidth = client.getWindow().getScaledWidth();
            int screenHeight = client.getWindow().getScaledHeight();
            // ClickGUIを開いている間(閉じるフェード中も含む)は、裏でHUD要素が透けて見えて
            // 見づらくなるのを避けるため一時的に非表示にする。HudEditorScreenはHUD要素自体を
            // ドラッグして動かす専用の画面なので、こちらは対象外(今まで通り表示し続ける)。
            boolean hudHidden = client.currentScreen instanceof ClickGUIScreen;
            // HudEditorを開いている間は、ドラッグで動かせる要素だと分かるように背景を敷いてから描画する
            boolean editingHud = client.currentScreen instanceof HudEditorScreen;
            for (Module m : ModuleManager.INSTANCE.getModulesInHudOrder()) {
                if (!m.isEnabled() || m.isHidden()) continue;
                if (hudHidden) continue;
                // HUDマスタースイッチ(Hudモジュール)がOFFの間は、HudEditorでONにしてあってもHUD要素は描かない。
                if (!HudModule.allowsRender(m)) continue;
                if (editingHud && m instanceof DraggableHud) {
                    DraggableHud d = (DraggableHud) m;
                    if (!d.isHudDraggable()) {
                        m.onRenderHUD(context, screenWidth, screenHeight);
                        continue;
                    }
                    int x = d.getHudX(screenWidth, screenHeight);
                    int y = d.getHudY(screenWidth, screenHeight);
                    int w = d.getHudWidth();
                    int h = d.getHudHeight();
                    context.fill(x - 2, y - 2, x + w + 2, y + h + 2, 0x99000000);
                }
                // HUDモジュールのParallax(視点の動きに合わせてHUDが少しずれて戻る、HudParallax参照)。
                // ずれの計算はHudParallaxMixin(このコールバックを呼ぶInGameHud#renderの先頭)で済んでいる。
                boolean parallax = m.getCategory() == ModuleCategory.HUD ? HudParallax.push(context) : HudParallax.pushFixed(context);
                m.onRenderHUD(context, screenWidth, screenHeight);
                HudParallax.pop(context, parallax);
            }
            boolean fixedNotifications = HudParallax.pushFixed(context);
            NotificationManager.renderNotifications(context, screenWidth, screenHeight);
            HudParallax.pop(context, fixedNotifications);
        });
    }

    /**
     * アドオンの読み込み。本体モジュールの登録後、設定ファイルの読み込み前に呼ぶ
     * (アドオンのモジュールにも設定保存が効くようにするため)。
     * アドオン側はfabric.mod.jsonのエントリポイント"nekomod"にNekoAddon実装を指定する。
     * 1つのアドオンが落ちても本体は起動を続ける。
     */
    private void loadAddons() {
        for (NekoAddon addon : FabricLoader.getInstance().getEntrypoints("nekomod", NekoAddon.class)) {
            try {
                addon.onInitialize();
                LOGGER.info("Loaded NekoMod addon: {}", addon.getClass().getName());
            } catch (Throwable t) {
                LOGGER.error("Failed to load NekoMod addon: {}", addon.getClass().getName(), t);
            }
        }
    }
}
