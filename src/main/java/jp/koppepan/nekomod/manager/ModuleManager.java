package jp.koppepan.nekomod.manager;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.ModuleCategory;
import jp.koppepan.nekomod.features.modules.client.Chat;
import jp.koppepan.nekomod.features.modules.client.ClickGUI;
import jp.koppepan.nekomod.features.modules.client.DiscordRPC;
import jp.koppepan.nekomod.features.modules.client.FontModule;
import jp.koppepan.nekomod.features.modules.client.HudModule;
import jp.koppepan.nekomod.features.modules.client.Interface;
import jp.koppepan.nekomod.features.modules.client.Notification;
import jp.koppepan.nekomod.features.modules.hud.ArmorHud;
import jp.koppepan.nekomod.features.modules.hud.ArrayListHud;
import jp.koppepan.nekomod.features.modules.hud.Information;
import jp.koppepan.nekomod.features.modules.hud.Keystrokes;
import jp.koppepan.nekomod.features.modules.hud.Scoreboard;
import jp.koppepan.nekomod.features.modules.hud.PlayerViewer;
import jp.koppepan.nekomod.features.modules.hud.Watermark;
import jp.koppepan.nekomod.features.modules.render.Ambience;
import jp.koppepan.nekomod.features.modules.render.BlockHighlight;
import jp.koppepan.nekomod.features.modules.render.Cape;
import jp.koppepan.nekomod.features.modules.render.BreadCrumbs;
import jp.koppepan.nekomod.features.modules.render.Fullbright;
import jp.koppepan.nekomod.features.modules.render.NoRender;
import jp.koppepan.nekomod.features.modules.render.PlayerModel;
import jp.koppepan.nekomod.features.modules.render.SkinChanger;
import jp.koppepan.nekomod.features.modules.render.Zoom;
import jp.koppepan.nekomod.features.modules.seichi.AutoSwitch;
import jp.koppepan.nekomod.features.modules.seichi.BreakTimer;
import jp.koppepan.nekomod.features.modules.seichi.Info;
import jp.koppepan.nekomod.features.modules.seichi.InvMove;
import jp.koppepan.nekomod.features.modules.seichi.Refill;
import jp.koppepan.nekomod.features.modules.seichi.StickMenu;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class ModuleManager {
    public static final ModuleManager INSTANCE = new ModuleManager();

    private final List<Module> modules = new ArrayList<>();
    // getModuleByName()は描画のたびに呼ばれる(Theme/Lang/Fonts等)ため、名前引きはMapで引く。
    // キーは小文字化した名前(従来のequalsIgnoreCaseと同じ大小無視)。
    private final Map<String, Module> modulesByName = new HashMap<>();
    // カテゴリ別一覧もGUI表示中に毎フレーム引かれるため、登録時に作って使い回す。
    private final Map<ModuleCategory, List<Module>> modulesByCategory = new HashMap<>();

    /**
     * HUD描画用の並び: getHudLayer()の小さい順(=下に敷くものが先)、同じ値同士は登録順のまま
     * (Listのsortは安定ソート)。毎フレーム呼ばれるので、結果はキャッシュしてaddModule()で登録が増えた時だけ作り直す。
     */
    public List<Module> getModulesInHudOrder() {
        if (hudOrder == null) {
            List<Module> sorted = new ArrayList<>(modules);
            sorted.sort(java.util.Comparator.comparingInt(Module::getHudLayer));
            hudOrder = sorted;
        }
        return hudOrder;
    }

    private List<Module> hudOrder = null;

    public void init() {
        addModule(new ClickGUI());
        addModule(new Interface());
        addModule(new FontModule());
        addModule(new HudModule());
        addModule(new Notification());
        addModule(new Watermark());
        addModule(new Information());
        addModule(new ArmorHud());
        addModule(new ArrayListHud());
        addModule(new Fullbright());
        addModule(new NoRender());
        addModule(new Zoom());
        addModule(new Chat());
        addModule(new BlockHighlight());
        addModule(new Ambience());
        addModule(new BreadCrumbs());
        addModule(new PlayerViewer());
        addModule(new PlayerModel());
        addModule(new SkinChanger());
        addModule(new Cape());
        addModule(new Keystrokes());
        addModule(new Scoreboard());
        addModule(new DiscordRPC());
        // 整地サーバー専用(接続中以外は隠れて動作しない。SeichiModule参照)
        addModule(new Info());
        addModule(new BreakTimer());
        addModule(new AutoSwitch());
        addModule(new Refill());
        addModule(new InvMove());
        addModule(new StickMenu());
    }

    /** モジュールを登録する(本体・アドオン共通)。同名が既にある場合は登録せず警告する。 */
    public void addModule(Module module) {
        String key = module.getName().toLowerCase(Locale.ROOT);
        if (modulesByName.containsKey(key)) {
            org.slf4j.LoggerFactory.getLogger("NekoMod").warn("Duplicate module name ignored: {}", module.getName());
            return;
        }
        modules.add(module);
        modulesByName.put(key, module);
        modulesByCategory.computeIfAbsent(module.getCategory(), c -> new ArrayList<>()).add(module);
        hudOrder = null;
    }

    public List<Module> getModules() {
        return modules;
    }

    public List<Module> getModulesByCategory(ModuleCategory category) {
        return modulesByCategory.getOrDefault(category, List.of());
    }

    public Module getModuleByName(String name) {
        return modulesByName.get(name.toLowerCase(Locale.ROOT));
    }

    public void onTick() {
        for (Module m : modules) {
            if (m.isEnabled()) m.onTick();
        }
    }
}
