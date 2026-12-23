package jp.koppepan.nekomod.features.modules;

import jp.koppepan.nekomod.util.Lang;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * モジュールのカテゴリ。ClickGUIの列はこの登録順に並ぶ(HUDはClickGUIの列自体に出ない)。
 *
 * 標準カテゴリはClient/Render/HUDと、1.18.2のみの整地サーバー専用Seichi。
 * アドオンはregister()で自分のカテゴリ(Combat/Movement等)を追加できる。
 * 同じidで再登録した場合は既存のものを返す(アドオン同士でカテゴリを共有できる)。
 */
public final class ModuleCategory {

    private static final List<ModuleCategory> REGISTRY = new ArrayList<>();

    public static final ModuleCategory CLIENT = register("client", "categoryClient", "Client");
    public static final ModuleCategory RENDER = register("render", "categoryRender", "Render");
    public static final ModuleCategory HUD = register("hud", "categoryHud", "HUD");
    // 整地サーバー専用モジュール用(1.18.2のみ)。接続中以外はSeichiModule側で隠れる。
    public static final ModuleCategory SEICHI = register("seichi", "Seichi");

    private final String id;
    private final String langKey;
    private final String displayName;

    private ModuleCategory(String id, String langKey, String displayName) {
        this.id = id;
        this.langKey = langKey;
        this.displayName = displayName;
    }

    /**
     * カテゴリを登録する。idは設定フォルダ名にもなるため、小文字英数字とアンダースコアのみ。
     * 表示名は言語ファイルに"category.<id>"があればそれを使い、無ければdisplayNameをそのまま出す。
     */
    public static ModuleCategory register(String id, String displayName) {
        return register(id, "category." + id, displayName);
    }

    private static ModuleCategory register(String id, String langKey, String displayName) {
        String normalized = id.toLowerCase(Locale.ROOT);
        for (ModuleCategory existing : REGISTRY) {
            if (existing.id.equals(normalized)) return existing;
        }
        ModuleCategory category = new ModuleCategory(normalized, langKey, displayName);
        REGISTRY.add(category);
        return category;
    }

    /** 登録済みカテゴリ全部(登録順)。ClickGUIの列の並びはこの順。 */
    public static ModuleCategory[] values() {
        return REGISTRY.toArray(new ModuleCategory[0]);
    }

    /** 旧enum時代のname()相当。列位置設定のキー("col" + name() + "X")等で使う。 */
    public String name() {
        return id.toUpperCase(Locale.ROOT);
    }

    public String getName() {
        return Lang.get(langKey, displayName);
    }

    /** 設定ファイルの保存フォルダ名(小文字固定)。表示名(getName())とは別で、言語に依存しない。 */
    public String getConfigDirName() {
        return id;
    }

    @Override
    public String toString() {
        return id;
    }
}
