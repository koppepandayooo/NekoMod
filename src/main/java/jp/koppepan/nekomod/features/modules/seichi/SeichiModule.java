package jp.koppepan.nekomod.features.modules.seichi;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.ModuleCategory;
import net.fabricmc.loader.api.FabricLoader;

import java.util.Locale;

/**
 * 整地サーバー(Gigantic☆Seichi)接続中だけ有効になるモジュールの土台。
 * 1.18.2本体に含まれるが、整地サーバー以外(他サーバー・シングルプレイ・タイトル画面)では
 * ClickGUI/ArrayList/HUDから隠れ、キーバインドも無反応で、ONにもできない(OFFは常に可能)。
 * 設定ファイルから有効状態で読み込まれても、isActive()がfalseの間は各モジュールが一切動作しない。
 * 例外として、開発環境(runClient)でシングルプレイの時だけテスト用に有効になる。
 * 配布jarでは開発環境にならないため、この例外は効かない。
 */
public abstract class SeichiModule extends Module {

    protected SeichiModule(String name, String description) {
        super(name, description, ModuleCategory.SEICHI);
    }

    /**
     * 接続先が整地サーバーかどうか。アドレスのホスト部分が seichi.click 本体か
     * そのサブドメイン(play.seichi.click等)の時だけtrue。
     * "seichi.click.evil.example"や"evilseichi.click"のような含むだけのアドレスは弾く。
     * シングルプレイ/未接続ではgetCurrentServerEntry()がnullになるためfalse。
     * ただし開発環境(runClient)のシングルプレイだけはテスト用にtrue。
     */
    public static boolean isConnected() {
        if (mc.isInSingleplayer()) {
            return FabricLoader.getInstance().isDevelopmentEnvironment();
        }
        if (mc.getCurrentServerEntry() == null) return false;
        String address = mc.getCurrentServerEntry().address;
        if (address == null) return false;
        String host = address.trim().toLowerCase(Locale.ROOT);
        int portSep = host.lastIndexOf(':');
        if (portSep > 0 && host.substring(portSep + 1).matches("[0-9]+")) {
            host = host.substring(0, portSep);
        }
        if (host.endsWith(".")) host = host.substring(0, host.length() - 1);
        return host.equals("seichi.click") || host.endsWith(".seichi.click");
    }

    @Override
    public boolean isHidden() {
        return super.isHidden() || !isConnected();
    }

    @Override
    public void toggle() {
        if (!isEnabled() && !isConnected()) return;
        super.toggle();
    }

    /** 実際に動作してよい状態か。各モジュールの全入口でこれを確認する。 */
    protected boolean isActive() {
        return isEnabled() && isConnected();
    }
}
