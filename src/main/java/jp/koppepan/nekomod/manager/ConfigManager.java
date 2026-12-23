package jp.koppepan.nekomod.manager;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.setting.Setting;
import jp.koppepan.nekomod.util.ModVersion;
import net.fabricmc.loader.api.FabricLoader;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.nio.file.Path;

/**
 * 設定の自動保存/読み込みを担当するクラス。
 *
 * 「どのモジュールがどんな設定を持っているか」はここには一切書かない。
 * 全モジュールを回して、各モジュールが持っている Setting<?> を
 * 機械的に読み書きするだけの汎用処理。
 * → 新しいモジュールを追加してもこのファイルは触らなくてよい。
 *
 * 1ファイルにまとめず、NekoMod/<MCバージョン>/<カテゴリ名>/<モジュール名>.json という
 * モジュール単位のファイルに分けて保存している。ゲームディレクトリ直下(config/の中ではなく、
 * 開発環境ではrunの直下、実際のMinecraftでは.minecraft直下)に置く。
 * MCバージョンでフォルダを分けているのは、同じ.minecraftで複数バージョンを行き来した際に
 * 設定ファイルが衝突しないようにするため。
 * モジュール1つぶんの設定だけ他の人と共有したい時に、そのファイルだけコピーして渡せるように
 * するため、というのがモジュール単位に分けている理由。
 */
public class ConfigManager {

    private static Path getRootDir() {
        return FabricLoader.getInstance().getGameDir().resolve("NekoMod").resolve(ModVersion.MC);
    }

    private static File getModuleFile(Module m) {
        return getRootDir().resolve(m.getCategory().getConfigDirName()).resolve(m.getName().toLowerCase() + ".json").toFile();
    }

    public static void save() {
        for (Module m : ModuleManager.INSTANCE.getModules()) {
            saveModule(m);
        }
    }

    private static void saveModule(Module m) {
        try {
            JsonObject json = new JsonObject();
            json.addProperty("enabled", m.isEnabled());
            json.addProperty("keyBind", m.getKeyBind());
            json.addProperty("drawn", m.drawn.getValue());

            JsonObject settings = new JsonObject();
            for (Setting<?> setting : m.getSettings()) {
                setting.save(settings);
            }
            json.add("settings", settings);

            File file = getModuleFile(m);
            file.getParentFile().mkdirs();
            Gson gson = new GsonBuilder().setPrettyPrinting().create();
            try (FileWriter writer = new FileWriter(file)) {
                gson.toJson(json, writer);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /** @return どのモジュールの設定ファイルも見つからず読み込みが行われなかった場合はtrue(初回起動の判定に使う)。 */
    public static boolean load() {
        if (!getRootDir().toFile().isDirectory()) return true;

        boolean anyLoaded = false;
        for (Module m : ModuleManager.INSTANCE.getModules()) {
            if (loadModule(m)) anyLoaded = true;
        }
        return !anyLoaded;
    }

    /** このモジュールの保存ファイルが既にあるか。設定を別モジュールから移した時の「初回だけ引き継ぐ」判定に使う。 */
    public static boolean hasSavedFile(Module m) {
        return getModuleFile(m).exists();
    }

    /**
     * 指定モジュールの保存済み設定("settings"オブジェクト)を読み取り専用で返す(無ければnull)。
     * 設定を別モジュールへ移した際に、旧モジュール側に残っている旧値を読むための入口。
     */
    public static JsonObject readSavedSettings(String moduleName) {
        Module m = ModuleManager.INSTANCE.getModuleByName(moduleName);
        if (m == null) return null;
        File file = getModuleFile(m);
        if (!file.exists()) return null;
        try (FileReader reader = new FileReader(file)) {
            JsonObject json = new Gson().fromJson(reader, JsonObject.class);
            return (json != null && json.has("settings")) ? json.getAsJsonObject("settings") : null;
        } catch (Exception e) {
            return null;
        }
    }

    /** @return このモジュールの設定ファイルが存在し読み込めた場合はtrue。 */
    private static boolean loadModule(Module m) {
        try {
            File file = getModuleFile(m);
            if (!file.exists()) return false;

            Gson gson = new Gson();
            try (FileReader reader = new FileReader(file)) {
                JsonObject json = gson.fromJson(reader, JsonObject.class);
                if (json == null) return false;

                if (json.has("enabled")) m.setEnabled(json.get("enabled").getAsBoolean());
                if (json.has("keyBind")) m.setKeyBind(json.get("keyBind").getAsInt());
                if (json.has("drawn")) m.drawn.setValue(json.get("drawn").getAsBoolean());

                JsonObject settings = json.has("settings") ? json.getAsJsonObject("settings") : null;
                if (settings != null) {
                    for (Setting<?> setting : m.getSettings()) {
                        setting.load(settings);
                    }
                }
            }
            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

}
