package jp.koppepan.nekomod.features.modules;

import jp.koppepan.nekomod.features.setting.BoolSetting;
import jp.koppepan.nekomod.features.setting.Setting;
import jp.koppepan.nekomod.util.DrawContext;
import jp.koppepan.nekomod.util.Lang;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;

import java.util.Collections;
import java.util.List;

public abstract class Module {
    protected static final MinecraftClient mc = MinecraftClient.getInstance();

    private final String name;
    private final String description;
    // Lang引きのキーは表示のたびに組み立て直さないよう、生成時に一度だけ作る。
    private final String displayNameKey;
    private final String descriptionKey;
    private final ModuleCategory category;

    private boolean enabled = false;
    private String stateText = "";
    private boolean hidden = false;
    private boolean silent = false;
    private boolean bindable = true;

    public float slideProgress = 0.0f;
    public long lastTime = System.currentTimeMillis();

    private int keyBind = -1;
    public boolean wasKeyPressed = false;

    // ON(true)のとき、このモジュールをモジュール一覧から隠す。全モジュール共通の項目なので
    // 各モジュールのgetSettings()には含めず、ClickGuiScreenが全モジュール共通の最終行として
    // 自動的に表示する。保存もConfigManagerがmod_/key_と同様に直接扱う。
    public final BoolSetting drawn = new BoolSetting("drawn", false);

    public Module(String name, String description, ModuleCategory category) {
        this.name = name;
        this.description = description;
        this.displayNameKey = "module." + name;
        this.descriptionKey = "description." + name;
        this.category = category;
    }

    public void toggle() {
        this.enabled = !this.enabled;
        if (this.enabled) onEnable();
        else onDisable();
    }

    /** trueの間、キー配置のキーはトグルではなく長押し(押してる間だけON)として扱う。 */
    public boolean isHoldBind() { return false; }

    /**
     * trueの間、このモジュールのON/OFF・設定はClickGUIではなくHudEditorScreen側で扱う
     * (HUDカテゴリ以外でもDraggableHudを実装するHUD要素が対象)。DraggableHudを実装していても
     * 設定はClickGUIに置きたいモジュール(Notification等)はfalseを返してオプトアウトできる。
     * 位置ドラッグ自体(HudDragManager)はこの判定とは無関係にDraggableHud全般へ効く。
     */
    public boolean isHudEditorModule() { return this instanceof DraggableHud; }

    public void onEnable() {}
    public void onDisable() {}
    public void onTick() {}

    public void onRenderHUD(DrawContext context, int screenWidth, int screenHeight) {}

    /**
     * HUDを描画する順番(小さいほど先=他のHUDより下に描かれる)。同じ値同士は登録順。
     * 位置が重なった時にどれが上に載るかを、登録順への暗黙の依存ではなくここで明示的に決める。
     */
    public int getHudLayer() { return 0; }

    private List<Setting<?>> settingsCache;
    private List<jp.koppepan.nekomod.features.setting.ColorSetting> colorSettingsCache;

    /**
     * このモジュールが持つ設定項目の一覧。GUI表示中は毎フレーム引かれるため、
     * 初回にcreateSettings()で作ったリストを使い回す(中身のSetting自体は可変で問題ない)。
     * 呼び出し側は返ったリストを変更しないこと。
     */
    public final List<Setting<?>> getSettings() {
        if (settingsCache == null) settingsCache = createSettings();
        return settingsCache;
    }

    /** 設定項目の一覧を作る。設定を持たないモジュールはオーバーライド不要(デフォルトで空リスト)。 */
    protected List<Setting<?>> createSettings() {
        return Collections.emptyList();
    }

    /**
     * このモジュールが持つColorSetting(色設定一式)の一覧。ClickGUIが「Color ...」見出し行を
     * 自動的に描画するために使う(getSettings()には各ColorSettingのleafSettings()を含めること)。
     * getSettings()と同じく初回だけ作って使い回す。
     */
    public final List<jp.koppepan.nekomod.features.setting.ColorSetting> getColorSettings() {
        if (colorSettingsCache == null) colorSettingsCache = createColorSettings();
        return colorSettingsCache;
    }

    /** 色設定の一覧を作る。色設定を持たないモジュールはオーバーライド不要(デフォルトで空リスト)。 */
    protected List<jp.koppepan.nekomod.features.setting.ColorSetting> createColorSettings() {
        return Collections.emptyList();
    }

    public void updateAnimation() {
        long now = System.currentTimeMillis();
        float delta = (now - lastTime) / 1000.0f;
        this.lastTime = now;

        if (delta > 0.1f) delta = 0.1f;
        float speed = 15.0f;
        if (this.enabled) {
            this.slideProgress += (1.0f - this.slideProgress) * speed * delta;
            if (this.slideProgress > 0.99f) this.slideProgress = 1.0f;
        } else {
            this.slideProgress += (0.0f - this.slideProgress) * speed * delta;
            if (this.slideProgress < 0.01f) this.slideProgress = 0.0f;
        }
    }

    public int getFullWidth(TextRenderer renderer) {
        if (stateText == null || stateText.isEmpty()) return renderer.getWidth(name);
        return renderer.getWidth(name) + renderer.getWidth("[") + renderer.getWidth(stateText) + renderer.getWidth("]");
    }

    public String getName() { return name; }

    /** 表示用の名前。翻訳が登録されていれば言語設定に応じて訳語を返し、無ければgetName()と同じ。 */
    public String getDisplayName() { return Lang.get(displayNameKey, name); }
    /** 説明文(ツールチップ用)。翻訳が登録されていれば言語設定に応じて訳語を返し、無ければコンストラクタに渡した既定文(英語)のまま。 */
    public String getDescription() { return Lang.get(descriptionKey, description); }
    public ModuleCategory getCategory() { return category; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getStateText() { return stateText; }
    public void setStateText(String stateText) { this.stateText = stateText; }
    public int getKeyBind() { return keyBind; }
    public void setKeyBind(int key) { this.keyBind = key; }
    public boolean isHidden() { return hidden; }
    public void setHidden(boolean hidden) { this.hidden = hidden; }
    public boolean isSilent() { return silent; }
    public void setSilent(boolean silent) { this.silent = silent; }
    /** falseなら設定パネルにBind行を出さない(toggle()が無効化されているモジュール向け、例: Interface)。 */
    public boolean isBindable() { return bindable; }
    public void setBindable(boolean bindable) { this.bindable = bindable; }
}
