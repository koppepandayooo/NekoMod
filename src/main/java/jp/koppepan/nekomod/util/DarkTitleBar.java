package jp.koppepan.nekomod.util;

import com.sun.jna.Function;
import com.sun.jna.Memory;
import com.sun.jna.Pointer;
import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.client.Interface;
import jp.koppepan.nekomod.manager.ModuleManager;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFWNativeWin32;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * Windowsのウィンドウタイトルバーの色(InterfaceのdarkTitleBar設定)。
 * DWMのDWMWA_USE_IMMERSIVE_DARK_MODE(20)をJNA経由で設定する。
 * Autoの時はWindowsのアプリテーマ設定(AppsUseLightTheme)を読み、
 * Windows側で切り替えたら追従する。Windows以外では何もしない。
 */
public final class DarkTitleBar {
    private static Boolean lastApplied = null;
    private static boolean systemDark = false;
    private static int tickCounter = 0;

    private DarkTitleBar() {}

    public static void update() {
        Module m = ModuleManager.INSTANCE.getModuleByName("Interface");
        if (!(m instanceof Interface iface)) return;
        if (!System.getProperty("os.name", "").toLowerCase().contains("win")) return;

        boolean dark = switch (iface.darkTitleBar.getValue()) {
            case DARK -> true;
            case LIGHT -> false;
            case AUTO -> {
                // Windows設定の変更に追従するため、2秒ごとに読み直す
                if (tickCounter++ % 40 == 0) systemDark = readSystemDark();
                yield systemDark;
            }
        };
        if (lastApplied != null && lastApplied == dark) return;
        try {
            long handle = MinecraftClient.getInstance().getWindow().getHandle();
            long hwnd = GLFWNativeWin32.glfwGetWin32Window(handle);
            if (hwnd == 0) return;
            Memory value = new Memory(4);
            value.setInt(0, dark ? 1 : 0);
            Function fn = Function.getFunction("dwmapi", "DwmSetWindowAttribute");
            fn.invokeInt(new Object[]{new Pointer(hwnd), 20, value, 4});
            lastApplied = dark;
        } catch (Throwable ignored) {
            // DWMが使えない環境では諦める(見た目だけの機能なので落とさない)
            lastApplied = dark;
        }
    }

    /** Windowsの「アプリのモード」がダークかどうか。読めなければfalse(ライト扱い)。 */
    private static boolean readSystemDark() {
        try {
            Process p = new ProcessBuilder("reg", "query",
                    "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize",
                    "/v", "AppsUseLightTheme").redirectErrorStream(true).start();
            try (BufferedReader r = new BufferedReader(
                    new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) {
                    if (line.contains("AppsUseLightTheme")) {
                        return line.trim().endsWith("0x0");
                    }
                }
            }
            p.waitFor();
        } catch (Throwable ignored) {
        }
        return false;
    }
}
