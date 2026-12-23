package jp.koppepan.nekomod.util;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.client.Interface;
import jp.koppepan.nekomod.manager.ModuleManager;

import java.util.HashMap;
import java.util.Map;

/**
 * 表示言語の簡易的な多言語対応。キーごとに英語/日本語を登録しておき、Lang.get(key)で
 * 現在の言語に応じた文字列を取得する。未登録キーはそのままキー文字列を返す。
 * 言語はInterfaceモジュールのmode設定("English"/"Japanese")で決まる。
 */
public final class Lang {
    private static final Map<String, String> EN = new HashMap<>();
    private static final Map<String, String> JA = new HashMap<>();

    private Lang() {}

    public static boolean isJapanese() {
        Module iface = ModuleManager.INSTANCE.getModuleByName("Interface");
        return iface instanceof Interface && ((Interface) iface).isJapanese();
    }

    public static String get(String key) {
        return get(key, key);
    }

    /** 未登録キーの場合にキー文字列ではなくfallbackを返すバージョン(モジュール名など)。 */
    public static String get(String key, String fallback) {
        Map<String, String> table = isJapanese() ? JA : EN;
        String value = table.get(key);
        if (value != null) return value;
        return EN.getOrDefault(key, fallback);
    }

    /**
     * 翻訳を登録する(アドオン用)。設定ラベルは"setting.<設定名>"、モジュール名は
     * "module.<モジュール名>"、説明は"description.<モジュール名>"、カテゴリは
     * "category.<カテゴリid>"というキーで引かれる。未登録だとキーや設定名がそのまま出る。
     */
    public static void register(String key, String en, String ja) {
        EN.put(key, en);
        JA.put(key, ja);
    }

    static {
        register("firstRunTip", "Press K to open the ClickGUI.", "Kキーを押すとClickGUIが開きます。");

        register("guiReset", "GUI Reset", "GUI位置リセット");
        register("hudReset", "HUD Reset", "HUD位置リセット");
        register("settingsReset", "Reset", "設定リセット");
        register("bindPrefix", "Bind: ", "キー: ");
        register("bindListening", "Listening...", "入力待ち...");
        register("modePrefix", "Mode: ", "モード: ");
        // ClickGUIScreenの汎用CHOICE行が、Setting名(getName())から自動でprefixを引く時に使う。
        // 未登録なら"modePrefix"にフォールバックする(setting.<name>Prefixという命名規則)。
        register("setting.stylePrefix", "Style: ", "スタイル: ");
        register("setting.gradientDirectionPrefix", "Direction: ", "向き: ");
        register("bindNone", "None", "なし");
        register("languageModeEnglish", "English", "英語");
        register("languageModeJapanese", "Japanese", "日本語");
        register("notifInfoTitle", "Info", "情報");
        register("notifErrorTitle", "Error", "エラー");

        register("categoryClient", "Client", "クライアント");
        register("categoryHud", "HUD", "HUD");
        register("categoryRender", "Render", "描画");

        register("toggleEnabledSuffix", " has been enabled", "が有効になりました");
        register("toggleDisabledSuffix", " has been disabled", "が無効になりました");

        register("modName", "NekoMod", "NekoMod");

        register("module.ClickGUI", "ClickGUI", "クリックGUI");
        register("hudEditorEscHint", "Press ESC to return to ClickGUI", "ESCキーでClickGUI画面に戻ります");
        register("module.Notification", "Notification", "通知");
        register("module.Watermark", "Watermark", "ウォーターマーク");
        register("module.Information", "Information", "情報表示");
        register("module.ArmorHud", "ArmorHud", "防具表示");
        register("module.ArrayList", "ArrayList", "モジュール一覧");
        register("module.Fullbright", "Fullbright", "フルブライト");
        register("module.NoRender", "NoRender", "描画カット");
        register("module.Zoom", "Zoom", "ズーム");
        register("module.Interface", "Interface", "インターフェース");
        register("module.Font", "Font", "フォント");
        register("module.HUD", "HUD", "HUD");

        // モジュール説明文(ホバーツールチップ用)。module.xxxと同じくキーはモジュール名固定。
        register("description.ClickGUI", "Opens the module list and settings screen.", "モジュール一覧・設定画面を開きます。");
        register("description.Notification", "Notifies module ON/OFF toggles in chat and/or on the HUD.", "モジュールのON/OFF切り替えをチャットやHUDに通知します。");
        register("description.Watermark", "Shows the mod name and version on screen.", "画面にMod名とバージョンを表示します。");
        register("description.Interface", "Misc UI settings: window title, theme color, UI animations.", "UI寄りの雑多な設定をまとめます(ウィンドウタイトル・テーマカラー・UIアニメーションなど)。");
        register("description.HUD", "Master switch for all HUD elements. When off, HUD modules are hidden even if enabled in the HUD editor. Right-click to open the HUD editor.", "HUD表示全体のマスタースイッチ。OFFの間は、HUD編集画面でONにしたHUDモジュールも表示されません。右クリックでHUD編集画面を開けます。");
        register("description.Font", "Renders text with an installed system font (size, style, spacing, and where it applies).", "インストール済みのフォントで文字を描画します(サイズ・スタイル・文字間隔・適用範囲を設定できます)。");

        // ClickGUIScreen/HudEditorScreenの汎用行はラベルをSetting.getName()から
        // "setting.<name>"で引く。保存名(save key)と表示したい文言が異なる設定はここで
        // 個別に登録する(既存設定ファイルとの互換のため保存名自体は変えられない)。
        register("setting.mode", "Mode", "モード");
        register("setting.description", "Description", "説明文");
        register("setting.disableNarrator", "Disable Narrator", "ナレーター無効化");
        register("setting.durationTenths", "Duration", "表示時間");
        register("setting.uiAnimation", "UI Animation", "UIアニメーション");
        register("setting.fontName", "Font Name", "フォント名");
        register("setting.fontYOffset", "Font Y Offset", "フォントYオフセット");
        register("setting.fontShadow", "Font Shadow", "フォント影");
        register("setting.fontSize", "Font Size", "フォントサイズ");
        register("setting.fontBold", "Bold", "太字");
        register("setting.fontItalic", "Italic", "斜体");
        register("setting.fontSpacing", "Letter Spacing", "文字間隔");
        register("setting.fontAntialias", "Anti-Aliasing", "アンチエイリアス");
        register("setting.fontMinecraftUi", "Minecraft UI", "Minecraft UI");
        register("setting.fontClickGui", "ClickGUI", "ClickGUI");
        register("setting.fontHud", "HUD", "HUD");
        register("setting.openHudEditor", "Open HUD Editor", "HUD編集を開く");
        register("setting.parallax", "Parallax", "パララックス");
        register("setting.parallaxStrength", "Parallax Strength", "パララックスの強さ");
        register("setting.parallaxOverride", "Override (Minecraft UI)", "オーバーライド(マイクラのUIも)");
        register("setting.blur", "Blur", "ぼかし");
        register("setting.windowTitle", "Window Title", "ウィンドウタイトル");
        register("setting.windowIcon", "Window Icon", "ウィンドウアイコン");
        register("setting.darkTitleBar", "Title Bar", "タイトルバー");
        register("setting.version", "Version", "バージョン");
        register("setting.fps", "FPS", "FPS");
        register("setting.ping", "Ping", "Ping");
        register("setting.coordinates", "Coordinates", "座標");
        register("setting.ip", "IP", "IP");
        register("setting.potionEffects", "Potion Effects", "ポーション効果");
        register("setting.durabilityMode", "Durability", "耐久表示");
        register("setting.vertical", "Vertical", "縦並び");
        register("setting.showInfo", "Show Info", "補足情報");
        register("setting.cameraOverlays", "Camera Overlays", "カメラオーバーレイ");
        register("setting.sleepOverlay", "Sleep Overlay", "睡眠暗転");
        register("description.NoRender", "Cuts camera overlays, sleep darkening, toast notifications, potion icons, armor, weather, fog, eating/block-break/potion particles, and the boss bar.", "カメラオーバーレイ・睡眠暗転・トースト通知・ポーションアイコン・防具・天候・霧・食事/ブロック破壊/ポーションパーティクル・ボスバーの描画をカットします。");
        register("setting.toast", "Toast", "トースト通知");
        register("setting.potionIcons", "Potion Icons", "ポーションアイコン");
        register("setting.armor", "Armor", "防具");
        register("setting.weather", "Weather", "天候");
        register("setting.fog", "Fog", "霧");
        register("setting.eating", "Eating Particles", "食事パーティクル");
        register("setting.blockBreak", "Block Break Particles", "ブロック破壊パーティクル");
        register("setting.potionParticles", "Potion Particles", "ポーションパーティクル");
        register("setting.bossbar", "Boss Bar", "ボスバー");
        register("setting.zoomFov", "Zoom FOV", "ズームFOV");
        register("setting.hold", "Hold", "長押し");
        register("module.DiscordRPC", "DiscordRPC", "Discord RPC");
        register("description.DiscordRPC", "Discord Rich Presence.", "Discordにプレイ状態を表示。");
        register("setting.showServer", "Show Server", "サーバー名表示");
        register("setting.buttons", "Buttons", "ボタン");
        register("module.Chat", "Chat", "チャット");
        register("description.Chat", "Chat timestamps, slide-in animation and unlimited history.", "チャットのタイムスタンプ・スライドアニメーション・履歴無制限。");
        register("setting.timestamps", "Timestamps", "タイムスタンプ");
        register("setting.animation", "Animation", "アニメーション");
        register("setting.infiniteHistory", "Infinite History", "履歴無制限");
        register("module.BlockHighlight", "BlockHighlight", "ブロックハイライト");
        register("description.BlockHighlight", "Replaces the selected block outline with a custom color.", "注視ブロックの枠線を好きな色に変えます。");
        register("setting.mode", "Mode", "モード");
        register("setting.alpha", "Alpha", "透明度");
        register("setting.lineWidth", "Line Width", "線の太さ");
        register("setting.fillAlpha", "Fill Alpha", "塗りの透明度");
        register("setting.throughWalls", "Through Walls", "壁越し表示");
        register("module.Ambience", "Ambience", "雰囲気");
        register("description.Ambience", "Falling snow/rain atmosphere and a fake sky time (cosmetic only).", "雪/雨の雰囲気と、空の見た目だけの時刻固定。");
        register("setting.weatherPrefix", "Weather: ", "天候: ");
        register("setting.opacity", "Opacity", "濃さ");
        register("setting.timePrefix", "Time: ", "時刻: ");
        register("module.BreadCrumbs", "BreadCrumbs", "軌跡");
        register("description.BreadCrumbs", "Shows a short fading trail behind you.", "歩いた軌跡を短く残します。");
        register("setting.duration", "Duration", "残る時間");
        register("module.PlayerViewer", "PlayerViewer", "自キャラ表示");
        register("description.PlayerViewer", "Shows a live 3D preview of your character on the HUD.", "HUDに自キャラの3Dプレビューを表示します。");
        register("setting.size", "Size", "大きさ");
        register("module.PlayerModel", "PlayerModel", "自キャラモデル");
        register("description.PlayerModel", "Changes player model size and pose (your screen only).", "プレイヤーモデルの大きさと姿勢を変えます(自分の画面だけ)。");
        register("setting.headScale", "Head Size", "頭の大きさ");
        register("setting.skinScale", "Body Size", "体の大きさ");
        register("setting.sneakPose", "Sneak Pose", "スニーク姿勢");
        register("setting.target", "Target", "対象");
        register("setting.targetPrefix", "Target: ", "対象: ");
        register("module.Cape", "Cape", "マント");
        register("description.Cape", "Changes your cape on your screen only.", "自分の画面だけマントを変えます。");
        register("module.SkinChanger", "SkinChanger", "スキン変更");
        register("description.SkinChanger", "Changes your skin on your screen only.", "自分の画面だけスキンを変えます。");
        register("setting.username", "Username", "ユーザー名");
        register("setting.filePath", "File Path", "ファイルパス");
        register("setting.model", "Model", "モデル");
        register("setting.keepCape", "Keep Cape", "マント維持");
        register("module.Keystrokes", "Keystrokes", "キー表示");
        register("description.Keystrokes", "Shows WASD, mouse buttons and jump key presses.", "WASD・マウスボタン・ジャンプの押下状態を表示します。");
        register("setting.catEars", "Cat Ears", "猫耳");
        register("setting.showMouse", "Mouse Buttons", "マウスボタン");
        register("setting.showJump", "Jump", "ジャンプ");
        register("module.Scoreboard", "Scoreboard", "スコアボード");
        register("description.Scoreboard", "Custom sidebar scoreboard with movable placement.", "位置を動かせる自前サイドバースコアボード。");
        register("setting.arrayListFollow", "Follow ArrayList", "ArrayListに追従");
        register("setting.outline", "Outline", "枠線");
        register("setting.drawn", "Hidden", "非表示");
        register("setting.red", "Red", "赤");
        register("setting.green", "Green", "緑");
        register("setting.blue", "Blue", "青");
        register("setting.colorSettings", "Color", "色");
        register("setting.globalColorSettings", "Global Color", "グローバル色");
        register("setting.gradientSpeed", "Gradient Speed", "グラデーション速度");
        register("setting.gradientDirection", "Direction", "向き");
        register("setting.modePrefix", "Mode: ", "モード: ");
        register("category.seichi", "Seichi", "整地");
        register("module.Info", "Info", "Info");
        register("description.Info", "Shows your level and remaining amount from the seichi boss bar.", "整地サーバーのBossbarから現在のレベルと次のレベルまでの残り量を表示します。");
        register("module.BreakTimer", "BreakTimer", "BreakTimer");
        register("description.BreakTimer", "Measures the interval between block breaks.", "ブロックを連続で壊した間隔（秒数）を計測します。");
        register("module.AutoSwitch", "AutoSwitch", "AutoSwitch");
        register("description.AutoSwitch", "Switches to the best tool automatically.", "一番適した道具へ自動で持ち替えます。");
        register("module.Refill", "Refill", "Refill");
        register("description.Refill", "Refills hotbar items from your inventory.", "ホットバーのアイテムが減ったらインベントリから自動補充します。");
        register("module.InvMove", "InvMove", "InvMove");
        register("description.InvMove", "Move while your inventory is open.", "インベントリを開きながら移動できます。");
        register("module.StickMenu", "StickMenu", "StickMenu");
        register("description.StickMenu", "Opens the stick menu. Hold Shift for the B menu.", "木の棒メニューを開きます。Shift同時押しでBメニュー。");
        register("stickMenuSuccessSuffix", " opened", "を開きました");
        register("setting.progressBar", "Progress Bar", "進捗バー");
        register("setting.sampleSize", "Sample Size", "サンプル数");
        register("setting.outlierThreshold", "Outlier Threshold", "外れ値除外(%)");
        register("setting.freezeSeconds", "Freeze Seconds", "停止秒数");
        register("setting.skillCooldown", "Skill Cooldown", "スキルクールダウン");
        register("setting.timerStop", "Timer Stop", "タイマー停止");
        register("setting.maxTimers", "Max Timers", "最大タイマー数");
        register("setting.stackCooldownSeconds", "Stack Cooldown", "積み重ね間隔(秒)");
        register("setting.predictCountdown", "Predict Countdown", "予測カウントダウン");
        register("setting.threshold", "Threshold", "しきい値");
        register("setting.tickDelay", "Tick Delay", "遅延(tick)");
        register("setting.jump", "Jump", "ジャンプ");
        register("setting.sneak", "Sneak", "スニーク");
        register("setting.sprint", "Sprint", "ダッシュ");
        register("setting.switchBack", "Switch Back", "持ち戻す");
        register("setting.preferSilkTouch", "Prefer Silk Touch", "シルクタッチ優先");
        register("setting.preferFortune", "Prefer Fortune", "幸運優先");
        register("setting.forEntities", "For Entities", "敵にも使う");
        register("setting.keepDurability", "Keep Durability", "耐久を残す");
    }
}
