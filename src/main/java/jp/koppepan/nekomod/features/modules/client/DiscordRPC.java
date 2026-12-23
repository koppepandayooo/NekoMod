package jp.koppepan.nekomod.features.modules.client;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.ModuleCategory;
import jp.koppepan.nekomod.features.setting.BoolSetting;
import jp.koppepan.nekomod.features.setting.Setting;
import jp.koppepan.nekomod.util.DiscordRpc;
import net.minecraft.SharedConstants;
import net.minecraft.client.multiplayer.ServerData;

import java.util.List;

/**
 * Discord Rich Presence。プレイ状態（メニュー/シングル/マルチ）と経過時間を表示する。
 * サーバー名は設定で出せる（初期OFF）。
 */
public class DiscordRPC extends Module {

    public final BoolSetting showServer = new BoolSetting("showServer", false);
    public final BoolSetting buttons = new BoolSetting("buttons", true);

    private final DiscordRpc rpc = new DiscordRpc();
    private long startEpochSeconds = System.currentTimeMillis() / 1000;
    private long lastUpdateMs;
    private long lastConnectAttemptMs;
    private String lastStateKey = "";

    public DiscordRPC() {
        super("DiscordRPC", "Discord Rich Presence.", ModuleCategory.CLIENT);
        setBindable(false);
        setEnabled(true); // 初期ON
    }

    @Override
    protected List<Setting<?>> createSettings() {
        return List.of(showServer, buttons);
    }

    @Override
    public void onEnable() {
        startEpochSeconds = System.currentTimeMillis() / 1000;
        lastStateKey = "";
        lastUpdateMs = 0;
        lastConnectAttemptMs = 0;
    }

    @Override
    public void onDisable() {
        rpc.disconnect();
    }

    @Override
    public void onTick() {
        long now = System.currentTimeMillis();
        if (!rpc.isConnected()) {
            if (now - lastConnectAttemptMs < 15_000) return;
            lastConnectAttemptMs = now;
            // 接続はブロックするので別スレッドで
            Thread thread = new Thread(() -> {
                if (rpc.connect()) {
                    lastStateKey = "";
                    lastUpdateMs = 0;
                }
            }, "NekoMod-DiscordRPC");
            thread.setDaemon(true);
            thread.start();
            return;
        }

        String details = "Minecraft " + SharedConstants.getCurrentVersion().id();
        String state;
        if (mc.level == null) {
            state = "Main Menu";
        } else {
            ServerData server = mc.getCurrentServer();
            if (server == null) {
                state = "Singleplayer";
            } else if (showServer.getValue()) {
                state = "Multiplayer: " + server.name;
            } else {
                state = "Multiplayer";
            }
        }

        String key = details + "|" + state + "|" + buttons.getValue();
        if (key.equals(lastStateKey) && now - lastUpdateMs < 60_000) return;
        lastStateKey = key;
        lastUpdateMs = now;
        rpc.setActivity(details, state, startEpochSeconds, buttons.getValue());
    }
}
