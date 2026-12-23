package jp.koppepan.nekomod.util;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.client.Interface;
import jp.koppepan.nekomod.manager.ModuleManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.client.multiplayer.ServerData;

/**
 * OSのウィンドウタイトルバーに「NekoMod modバージョン - Fabric MCバージョン -
 * Main Menu/Loading/Connecting/Singleplayer/Multiplayer」を表示する。表示のON/OFFは
 * Interfaceモジュールのwindow title設定で決まり、ONの時はcomputeTitle()が実際の文字列を、
 * OFFの時はnullを返してバニラ本来のタイトルに戻る。
 *
 * MinecraftClient#updateWindowTitle()はsetScreen()やワールド参加/離脱のたびにバニラ側からも
 * 自動で呼ばれ、その中でgetWindowTitle()の計算結果をタイトルに上書きしてくる。以前は毎tick
 * Window#setTitle()を直接呼んで対抗していたため、これらのタイミングで一瞬バニラのタイトルに
 * 戻ってからこちらが直すまでチラつく可能性があった。MinecraftClientTitleMixinでgetWindowTitle()自体を
 * 差し替えることで、バニラ側の自動呼び出しも含めて常にこちらの文字列が使われるようにしている。
 *
 * Loading/Connecting中はSPINNER_FRAMESを2tick(=100ms)ごとに切り替えて回転バー風に見せる。
 * update()は毎tickスピナーの見た目も変わりうるため文字列比較で毎回updateWindowTitle()相当が
 * 呼ばれるが、ConnectScreen/LevelLoadingScreenが出ている短い間だけなので問題にならない。
 */
public final class WindowTitle {
    private static final String PREFIX = "NekoMod " + ModVersion.MOD + " - Fabric " + ModVersion.MC;
    private static final String[] SPINNER_FRAMES = {"|", "/", "-", "\\"};

    private static String lastAppliedTitle = null;
    private static int lastStateCode = Integer.MIN_VALUE;
    private static long tickCounter = 0;

    private WindowTitle() {}

    /**
     * MinecraftClientTitleMixin(getWindowTitleの差し替え)から呼ばれる。
     * windowTitle設定がOFF、またはInterfaceモジュールが見つからない(想定外)場合はnullを返し、
     * 呼び出し元にバニラ本来のタイトルを使わせる。ONの時は現在の画面/ワールド参加状況を見て
     * 文字列を組み立てる(Main Menu/シングルプレイ/マルチプレイの判定は
     * `world == null` → `getCurrentServerEntry() == null` の判定を使う。SplashOverlayは起動直後の
     * リソース読み込み中(メインメニューが出るまで)に表示されるオーバーレイ、ConnectScreen/
     * LevelLoadingScreenはそれぞれサーバー接続中/ワールド読み込み中に表示されるバニラの画面で、
     * ワールド参加より先にこちらを優先判定する)。
     */
    public static String computeTitle() {
        Module m = ModuleManager.INSTANCE.getModuleByName("Interface");
        if (!(m instanceof Interface)) return null;
        Interface iface = (Interface) m;
        if (!iface.windowTitle.getValue()) return null;

        Minecraft mc = Minecraft.getInstance();
        if (mc.gui == null) return PREFIX + " - Main Menu";
        if (mc.gui.overlay() instanceof LoadingOverlay) return PREFIX + " - Loading " + spinner();
        if (mc.gui.screen() instanceof ConnectScreen) return PREFIX + " - Connecting " + spinner();
        if (mc.gui.screen() instanceof LevelLoadingScreen) return PREFIX + " - Loading " + spinner();
        if (mc.level == null) return PREFIX + " - Main Menu";

        ServerData server = mc.getCurrentServer();
        return PREFIX + (server == null ? " - Singleplayer" : " - Multiplayer");
    }

    private static String spinner() {
        return SPINNER_FRAMES[(int) ((tickCounter / 2) % SPINNER_FRAMES.length)];
    }

    /**
     * 毎tick呼ばれる。表示すべき文字列が実際に変わった時だけ、バニラのupdateWindowTitle()を叩いて反映させる。
     * windowTitle設定がOFFの場合はcomputeTitle()がnullを返すが、その場合も
     * (直前まで独自タイトルを表示していたなら)一度だけupdateWindowTitle()を呼び、
     * バニラ本来のタイトルに戻す。
     */
    public static void update() {
        tickCounter++;
        // 文字列を毎tick組み立てて比べる代わりに、状態コードが変わった時だけ組み立てる。
        int stateCode = stateCode();
        if (stateCode == lastStateCode) return;
        lastStateCode = stateCode;
        String title = computeTitle();
        if (!java.util.Objects.equals(title, lastAppliedTitle)) {
            lastAppliedTitle = title;
            Minecraft.getInstance().updateTitle();
        }
    }

    /** computeTitle()の結果が変わりうる要因だけを数値化したもの(スピナー表示中はフレームも含む)。 */
    private static int stateCode() {
        Module m = ModuleManager.INSTANCE.getModuleByName("Interface");
        if (!(m instanceof Interface) || !((Interface) m).windowTitle.getValue()) return 0;
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui == null) return 1;
        int spinnerFrame = (int) ((tickCounter / 2) % SPINNER_FRAMES.length);
        if (mc.gui.overlay() instanceof LoadingOverlay) return 10 + spinnerFrame;
        if (mc.gui.screen() instanceof ConnectScreen) return 20 + spinnerFrame;
        if (mc.gui.screen() instanceof LevelLoadingScreen) return 30 + spinnerFrame;
        if (mc.level == null) return 1;
        return mc.getCurrentServer() == null ? 2 : 3;
    }
}
