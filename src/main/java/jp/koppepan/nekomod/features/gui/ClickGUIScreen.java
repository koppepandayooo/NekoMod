package jp.koppepan.nekomod.features.gui;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.ModuleCategory;
import jp.koppepan.nekomod.features.modules.client.ClickGUI;
import jp.koppepan.nekomod.features.gui.rows.RowSupport;
import jp.koppepan.nekomod.features.setting.BoolSetting;
import jp.koppepan.nekomod.features.setting.ButtonSetting;
import jp.koppepan.nekomod.features.setting.ColorSetting;
import jp.koppepan.nekomod.features.setting.EnumSetting;
import jp.koppepan.nekomod.features.setting.GroupSetting;
import jp.koppepan.nekomod.features.setting.FeatureSetting;
import jp.koppepan.nekomod.features.setting.IntSetting;
import jp.koppepan.nekomod.features.setting.IntRangeSetting;
import jp.koppepan.nekomod.features.setting.KeySetting;
import jp.koppepan.nekomod.features.setting.Setting;
import jp.koppepan.nekomod.features.setting.StringSetting;
import jp.koppepan.nekomod.manager.ConfigManager;
import jp.koppepan.nekomod.manager.ModuleManager;
import jp.koppepan.nekomod.manager.NotificationManager;
import jp.koppepan.nekomod.util.Fonts;
import jp.koppepan.nekomod.util.Lang;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import com.mojang.blaze3d.platform.InputConstants;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntFunction;
import java.util.stream.Collectors;

/**
 * カテゴリーごとに列を分けて横並びに表示するClickGUI。
 * 各列の一番上(見出し行)がその列のタイトルバーを兼ねていて、そこをクリック&ドラッグすると
 * その列(カテゴリー)だけを個別に動かせる。右クリックで列ごと折りたたむこともできる。
 */
public class ClickGUIScreen extends ModuleSettingsScreen {


    // 現在ドラッグ中のカテゴリー列(nullならドラッグ中ではない)。ドラッグ中の位置とのズレは
    // 基底クラスのpanelDragが持つ。
    private ModuleCategory draggingCategory = null;

    // 折りたたみ中のカテゴリー列(見出しだけ表示、中身は非表示)
    private final Set<ModuleCategory> collapsedCategories = new HashSet<>();

    // モジュールの設定パネルの中で、さらに右クリックで展開する入れ子サブパネル(例: モジュールの「Color ...」)。
    // ColorSettingインスタンス自身をキーにする(GroupSettingは自分の値で持つのでここには入らない)。
    final Set<Object> expandedSubPanels = new HashSet<>();

    // 現在キーバインド入力待ちのモジュール名(nullなら誰も待っていない)
    private String bindingModuleName = null;

    // 現在キーバインド入力待ちのKeySetting(モジュール単位のBINDとは別、機能単位のKEYBIND行用)。
    // bindingModuleNameと同時に待ち状態になることはない(片方を開始する時はもう片方をnullにする)。
    private KeySetting bindingKeySetting = null;

    private IntRangeSetting draggingRangeSlider = null;
    private boolean draggingRangeUpper = false;

    // 列(カテゴリー)ごとのスクロール量(下方向が正)。中身が画面下端をはみ出す時だけ、
    // マウスホイールでその列の上にカーソルがある時にスクロールできる。見出し行自体は動かさず、
    // 中身の行だけをこの分だけ上へずらして描く。buildLayout()側で画面高さに収まるようクランプする。
    // scrollOffsetは即座に更新される「目標値」、scrollAnimatedはそこへ毎フレーム
    // 指数関数的に近づく「実際に描画する値」(Module.updateAnimation()と同じ減衰の考え方)。
    private final Map<ModuleCategory, Integer> scrollOffset = new HashMap<>();
    private final Map<ModuleCategory, Float> scrollAnimated = new HashMap<>();
    private long lastScrollAnimTime = System.currentTimeMillis();

    // --- フェードアニメーション用 ---
    private static final long FADE_DURATION_MS = 150;
    private final long openStartTime = System.currentTimeMillis();
    private boolean closing = false;
    private long closeStartTime = 0;

    private String guiResetLabel() { return Lang.get("guiReset"); }

    private final ClickGUI clickGuiModule;

    @Override
    protected ClickGUI clickGuiModule() { return clickGuiModule; }

    public ClickGUIScreen() {
        super(Component.literal("NekoMod ClickGUI"));
        Module m = ModuleManager.INSTANCE.getModuleByName("ClickGUI");
        this.clickGuiModule = (m instanceof ClickGUI) ? (ClickGUI) m : null;
    }

    // HUDカテゴリと、他カテゴリでもHudEditor対象のモジュール(HUD要素)は
    // HudEditorScreenでのみ設定できるようにしており、ClickGUIの一覧には一切出さない。
    // 同じカテゴリの非HUDモジュールは今まで通りClickGUIの列に出る。
    // NotificationのようにDraggableHudでもisHudEditorModule()=falseの物はここに出る。
    private List<Module> visibleModules() {
        return ModuleManager.INSTANCE.getModules().stream()
                .filter(mod -> !mod.isHidden())
                .filter(mod -> mod.getCategory() != ModuleCategory.HUD)
                .filter(mod -> !mod.isHudEditorModule())
                .collect(Collectors.toList());
    }

    /** カテゴリ順(enum宣言順)→カテゴリ内は名前順でグルーピングする。モジュールが無いカテゴリは列を作らない。 */
    private Map<ModuleCategory, List<Module>> groupByCategory() {
        Map<ModuleCategory, List<Module>> map = new LinkedHashMap<>();
        for (ModuleCategory cat : ModuleCategory.values()) map.put(cat, new ArrayList<>());
        for (Module m : visibleModules()) map.get(m.getCategory()).add(m);
        for (List<Module> list : map.values()) {
            list.sort((a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        }
        return map;
    }

    // モジュール一覧の各行の種類。設定行は展開中のモジュールの直下にスライドして挿入される。
    // CATEGORY_HEADERはその列のタイトルバーを兼ねる見出し行(クリックでドラッグ開始、右クリックで折りたたみ)。
    enum RowType { CATEGORY_HEADER, MODULE, CHOICE, FEATURE_HEADER, GROUP_HEADER, COLOR_HEADER, CHECKBOX, SLIDER, RANGE_SLIDER, TEXT_INPUT, BIND, KEYBIND, BUTTON, RESET_SETTINGS }

    /**
     * 展開する設定行1つぶんの定義(どのSettingを、何という名前で表示するか)。
     * heightScaleは行そのものの入れ子アニメーション用(例: 従属設定の行が
     * 親設定の値に応じて自分自身も滑らかに折りたたまれる)。通常は1.0(常時フル表示)。
     */
    static class SubRowSpec {
        final RowType type;
        final IntSetting intSetting; // SLIDER行のみ使用
        final BoolSetting boolSetting; // CHECKBOX/GROUP_HEADER/BUTTON行のみ使用(GroupSetting/ButtonSettingはBoolSettingのサブクラス)
        final String label; // SLIDER/CHECKBOX/GROUP_HEADER/CHOICE行のみ使用
        final float heightScale;
        // SLIDER行の値の表示変換(nullなら生のint値をそのまま表示)。例: 0.1秒単位の内部値→「3.0s」
        final IntFunction<String> valueFormat;
        final ColorSetting colorSetting; // COLOR_HEADER行のみ使用
        final StringSetting stringSetting; // TEXT_INPUT行のみ使用
        final EnumSetting<?> enumSetting; // CHOICE行のみ使用
        final KeySetting keySetting; // KEYBIND行のみ使用
        final IntRangeSetting rangeSetting; // RANGE_SLIDER行のみ使用
        SubRowSpec(RowType type) { this(type, null, null, null, 1f, null, null, null, null, null, null); }
        SubRowSpec(RowType type, IntSetting intSetting, String label) {
            this(type, intSetting, null, label, 1f, null, null, null, null, null, null);
        }
        SubRowSpec(RowType type, IntSetting intSetting, String label, IntFunction<String> valueFormat) {
            this(type, intSetting, null, label, 1f, valueFormat, null, null, null, null, null);
        }
        static SubRowSpec checkbox(BoolSetting boolSetting, String label) {
            return new SubRowSpec(RowType.CHECKBOX, null, boolSetting, label, 1f, null, null, null, null, null, null);
        }
        static SubRowSpec checkbox(BoolSetting boolSetting, String label, float heightScale) {
            return new SubRowSpec(RowType.CHECKBOX, null, boolSetting, label, heightScale, null, null, null, null, null, null);
        }
        static SubRowSpec slider(IntSetting intSetting, String label, float heightScale) {
            return new SubRowSpec(RowType.SLIDER, intSetting, null, label, heightScale, null, null, null, null, null, null);
        }
        static SubRowSpec slider(IntSetting intSetting, String label, float heightScale, IntFunction<String> valueFormat) {
            return new SubRowSpec(RowType.SLIDER, intSetting, null, label, heightScale, valueFormat, null, null, null, null, null);
        }
        static SubRowSpec rangeSlider(IntRangeSetting rangeSetting, String label, float heightScale) {
            return new SubRowSpec(RowType.RANGE_SLIDER, null, null, label, heightScale, null, null, null, null, null, rangeSetting);
        }
        static SubRowSpec of(RowType type, float heightScale) {
            return new SubRowSpec(type, null, null, null, heightScale, null, null, null, null, null, null);
        }
        /** 色を持たない、ただの折りたたみ見出し(ShorelineのConfigGroup相当)。 */
        static SubRowSpec groupHeader(GroupSetting groupSetting, String label) {
            return new SubRowSpec(RowType.GROUP_HEADER, null, groupSetting, label, 1f, null, null, null, null, null, null);
        }
        static SubRowSpec featureHeader(FeatureSetting featureSetting, String label) {
            return new SubRowSpec(RowType.FEATURE_HEADER, null, featureSetting, label, 1f, null, null, null, null, null, null);
        }
        /** ColorSetting一式(Mode+RGBスライダー)をまとめた「Color ...」見出し行。 */
        static SubRowSpec colorHeader(ColorSetting colorSetting, String label) {
            return colorHeader(colorSetting, label, 1f);
        }
        static SubRowSpec colorHeader(ColorSetting colorSetting, String label, float heightScale) {
            return new SubRowSpec(RowType.COLOR_HEADER, null, null, label, heightScale, null, colorSetting, null, null, null, null);
        }
        static SubRowSpec textInput(StringSetting stringSetting, String label) {
            return new SubRowSpec(RowType.TEXT_INPUT, null, null, label, 1f, null, null, stringSetting, null, null, null);
        }
        static SubRowSpec textInput(StringSetting stringSetting, String label, float heightScale) {
            return new SubRowSpec(RowType.TEXT_INPUT, null, null, label, heightScale, null, null, stringSetting, null, null, null);
        }
        /** モード/スタイルなど、固定の選択肢を左右クリックで順に切り替える設定用の汎用行。 */
        static SubRowSpec choice(EnumSetting<?> enumSetting, String label) {
            return new SubRowSpec(RowType.CHOICE, null, null, label, 1f, null, null, null, enumSetting, null, null);
        }
        static SubRowSpec choice(EnumSetting<?> enumSetting, String label, float heightScale) {
            return new SubRowSpec(RowType.CHOICE, null, null, label, heightScale, null, null, null, enumSetting, null, null);
        }
        /** モジュール自身のON/OFFキーとは別の、機能単位のキーバインド行(BINDと同じ「クリックして待受」UI)。 */
        static SubRowSpec keyBind(KeySetting keySetting, String label) {
            return new SubRowSpec(RowType.KEYBIND, null, null, label, 1f, null, null, null, null, keySetting, null);
        }
        static SubRowSpec keyBind(KeySetting keySetting, String label, float heightScale) {
            return new SubRowSpec(RowType.KEYBIND, null, null, label, heightScale, null, null, null, null, keySetting, null);
        }
        /** 押すとアクションを1回実行するボタン行(ButtonSettingはboolSetting枠に乗せて渡す)。 */
        static SubRowSpec button(ButtonSetting buttonSetting, String label, float heightScale) {
            return new SubRowSpec(RowType.BUTTON, null, buttonSetting, label, heightScale, null, null, null, null, null, null);
        }
        private SubRowSpec(RowType type, IntSetting intSetting, BoolSetting boolSetting, String label, float heightScale, IntFunction<String> valueFormat, ColorSetting colorSetting, StringSetting stringSetting, EnumSetting<?> enumSetting, KeySetting keySetting, IntRangeSetting rangeSetting) {
            this.type = type;
            this.intSetting = intSetting;
            this.boolSetting = boolSetting;
            this.label = label;
            this.heightScale = heightScale;
            this.valueFormat = valueFormat;
            this.colorSetting = colorSetting;
            this.stringSetting = stringSetting;
            this.enumSetting = enumSetting;
            this.keySetting = keySetting;
            this.rangeSetting = rangeSetting;
        }
    }

    /** 展開中1モジュールぶんの、レイアウト計算済みの1行。 */
    private static class LayoutRow {
        final RowType type;
        final Module module;
        final ModuleCategory category; // CATEGORY_HEADER行で、どの列に属するかの特定に使う
        final IntSetting intSetting; // SLIDER行のみ使用
        final BoolSetting boolSetting; // CHECKBOX/GROUP_HEADER/BUTTON行のみ使用(BUTTONの実体はButtonSetting)
        final String label; // SLIDER/CHECKBOX/CATEGORY_HEADER/GROUP_HEADER/CHOICE/BUTTON行のみ使用
        final IntFunction<String> valueFormat; // SLIDER行のみ使用(nullなら生の値を表示)
        final ColorSetting colorSetting; // COLOR_HEADER行のみ使用
        final StringSetting stringSetting; // TEXT_INPUT行のみ使用
        final EnumSetting<?> enumSetting; // CHOICE行のみ使用
        final KeySetting keySetting; // KEYBIND行のみ使用
        final IntRangeSetting rangeSetting; // RANGE_SLIDER行のみ使用
        final int x;
        final int y;
        final float coverage; // 1.0=完全に見えている。展開/収納アニメーション中の設定行は0.0〜1.0。
        LayoutRow(RowType type, Module module, ModuleCategory category, IntSetting intSetting, BoolSetting boolSetting, String label, IntFunction<String> valueFormat, ColorSetting colorSetting, StringSetting stringSetting, EnumSetting<?> enumSetting, KeySetting keySetting, IntRangeSetting rangeSetting, int x, int y, float coverage) {
            this.type = type;
            this.module = module;
            this.category = category;
            this.intSetting = intSetting;
            this.boolSetting = boolSetting;
            this.label = label;
            this.valueFormat = valueFormat;
            this.colorSetting = colorSetting;
            this.stringSetting = stringSetting;
            this.enumSetting = enumSetting;
            this.keySetting = keySetting;
            this.rangeSetting = rangeSetting;
            this.x = x;
            this.y = y;
            this.coverage = coverage;
        }
        boolean isInteractive() { return coverage >= 0.999f; }
    }

    /**
     * モジュールごとの設定パネルは、getSettings()を型ごとに機械的に振り分けるだけで組み立てる
     * (BoolSetting→チェックボックス、範囲付きIntSetting→スライダー、StringSetting→テキスト入力、
     * EnumSetting→モード切替、GroupSetting→折りたたみ見出し)。各Settingの表示可否は
     * Setting自身のisVisible()(モジュール側が.visible(...)で宣言する)が握っているため、
     * 「このモジュールはこの設定を出す/出さない」という判断をこのファイルに書く必要がない。
     * 新しいモジュールを追加しても、このメソッドは一切変更しなくてよい。
     */
    private List<SubRowSpec> subRowSpecsFor(Module m) {
        List<SubRowSpec> specs = new ArrayList<>();

        Set<Setting<?>> colorLeaves = new HashSet<>();
        for (ColorSetting cs : m.getColorSettings()) colorLeaves.addAll(cs.leafSettings());

        for (Setting<?> s : m.getSettings()) {
            if (colorLeaves.contains(s)) continue; // ColorSettingの中身はaddColorSpecs側で描く
            FeatureSetting parent = s.getParentFeature();
            boolean visible = s.isVisible() && (parent == null || parent.getValue());
            float progress = nestedProgress(s, visible);
            if (progress <= 0.001f) continue; // 完全に隠れて静止している行はそもそも作らない
            SubRowSpec spec = rowFor(s, progress);
            if (spec != null) specs.add(spec);
        }

        for (ColorSetting cs : m.getColorSettings()) {
            addColorSpecs(specs, cs);
        }

        if (m.isBindable()) specs.add(new SubRowSpec(RowType.BIND));
        specs.add(SubRowSpec.checkbox(m.drawn, Lang.get("setting.drawn")));
        // ボタン行だけ持つモジュール(HUD等)は、リセットする値が無いのでResetを出さない
        if (m.getSettings().stream().anyMatch(s -> !(s instanceof ButtonSetting))) specs.add(new SubRowSpec(RowType.RESET_SETTINGS));
        return specs;
    }

    /** 1つのSettingを、その具象型に応じたSubRowSpecへ変換する(対応する行が無い型はnull)。 */
    private SubRowSpec rowFor(Setting<?> s, float progress) {
        String label = Lang.get("setting." + s.getName(), s.getName());
        if (s instanceof FeatureSetting fs) {
            return SubRowSpec.featureHeader(fs, label);
        }
        if (s instanceof GroupSetting gs) {
            return SubRowSpec.groupHeader(gs, label);
        }
        if (s instanceof ButtonSetting btn) {
            return SubRowSpec.button(btn, label, progress); // BoolSettingのサブクラスなので、下の汎用チェックボックスより先に判定する
        }
        if (s instanceof BoolSetting bs) {
            return SubRowSpec.checkbox(bs, label, progress);
        }
        if (s instanceof IntRangeSetting range) {
            return SubRowSpec.rangeSlider(range, label, progress);
        }
        if (s instanceof IntSetting is) {
            if (!is.hasRange()) return null; // HUD座標やハイスコアのような内部値は行を出さない
            if (is.getDisplayFormat() != null) return SubRowSpec.slider(is, label, progress, is.getDisplayFormat());
            return SubRowSpec.slider(is, label, progress);
        }
        if (s instanceof StringSetting ss) {
            return SubRowSpec.textInput(ss, label, 2f * progress);
        }
        if (s instanceof EnumSetting<?> es) {
            String prefix = Lang.get("setting." + s.getName() + "Prefix", Lang.get("modePrefix"));
            return SubRowSpec.choice(es, prefix, progress);
        }
        if (s instanceof KeySetting ks) {
            return SubRowSpec.keyBind(ks, label, progress);
        }
        return null;
    }

    /**
     * 「Color ...」行(右クリックでモード+RGBスライダーを展開)をspecsに追加する。
     * ColorSetting1個につき、展開状態はColorSettingインスタンス自身をキーに
     * expandedSubPanelsで管理する(複数持つモジュールでもそれぞれ独立して展開できる)。
     */
    void addColorSpecs(List<SubRowSpec> specs, ColorSetting cs) {
        FeatureSetting parent = cs.getParentFeature();
        float parentProgress = nestedProgress(cs,
                parent == null || parent.getValue());
        if (parentProgress <= 0.001f) return;
        String headerLabel = cs.getHeaderLabel() != null
                ? cs.getHeaderLabel()
                : Lang.get(cs.hasGlobal() ? "setting.colorSettings" : "setting.globalColorSettings");
        specs.add(SubRowSpec.colorHeader(cs, headerLabel, parentProgress));
        float colorPanelProgress = nestedProgress(cs.getPanelAnimationKey(), expandedSubPanels.contains(cs)) * parentProgress;
        if (colorPanelProgress > 0.001f) {
            specs.add(SubRowSpec.choice(cs.mode, Lang.get("modePrefix"), colorPanelProgress));
            float colorStaticProgress = nestedProgress(cs.red, cs.isStaticMode()) * colorPanelProgress;
            if (colorStaticProgress > 0.001f) {
                specs.add(SubRowSpec.slider(cs.red, Lang.get("setting.red"), colorStaticProgress));
                specs.add(SubRowSpec.slider(cs.green, Lang.get("setting.green"), colorStaticProgress));
                specs.add(SubRowSpec.slider(cs.blue, Lang.get("setting.blue"), colorStaticProgress));
            }
            float colorGradientProgress = nestedProgress(cs.red1, cs.isGradientMode()) * colorPanelProgress;
            if (colorGradientProgress > 0.001f) {
                specs.add(SubRowSpec.slider(cs.red1, Lang.get("setting.red") + " 1", colorGradientProgress));
                specs.add(SubRowSpec.slider(cs.green1, Lang.get("setting.green") + " 1", colorGradientProgress));
                specs.add(SubRowSpec.slider(cs.blue1, Lang.get("setting.blue") + " 1", colorGradientProgress));
                specs.add(SubRowSpec.slider(cs.red2, Lang.get("setting.red") + " 2", colorGradientProgress));
                specs.add(SubRowSpec.slider(cs.green2, Lang.get("setting.green") + " 2", colorGradientProgress));
                specs.add(SubRowSpec.slider(cs.blue2, Lang.get("setting.blue") + " 2", colorGradientProgress));
                specs.add(SubRowSpec.slider(cs.gradientSpeed, Lang.get("setting.gradientSpeed"), colorGradientProgress,
                        v -> String.format("%.1fx", v / 10f)));
                EnumSetting<?> extra = cs.getExtraGradientSetting();
                if (extra != null) {
                    String prefix = Lang.get("setting." + extra.getName() + "Prefix", Lang.get("modePrefix"));
                    specs.add(SubRowSpec.choice(extra, prefix, colorGradientProgress));
                }
            }
        }
    }

    /**
     * モジュール一覧を実際の描画/クリック判定用の行に変換する。カテゴリごとに列を分け、
     * 各列は自分専用の座標(ClickGuiのカテゴリ別Setting)を持つので個別にドラッグできる。
     * 折りたたみ中の列はCATEGORY_HEADER行だけを返す。展開中のモジュールがあれば、
     * その直下に設定行をアニメーション付きで挟み込む。
     * render()とmouseClicked()の両方がこれを使うことで、見た目とクリック判定を一致させている。
     */
    private List<LayoutRow> buildLayout() {
        List<LayoutRow> rows = new ArrayList<>();
        if (clickGuiModule == null) return rows;

        long scrollNow = System.currentTimeMillis();
        float scrollDelta = Math.min(0.1f, (scrollNow - lastScrollAnimTime) / 1000f);
        lastScrollAnimTime = scrollNow;

        for (Map.Entry<ModuleCategory, List<Module>> entry : groupByCategory().entrySet()) {
            ModuleCategory cat = entry.getKey();
            List<Module> mods = entry.getValue();
            if (mods.isEmpty()) continue;

            int colX = clickGuiModule.getColumnX(cat).getValue();
            int colY = clickGuiModule.getColumnY(cat).getValue();

            rows.add(new LayoutRow(RowType.CATEGORY_HEADER, null, cat, null, null, cat.getName(), null, null, null, null, null, null, colX, colY, 1.0f));

            if (collapsedCategories.contains(cat)) continue;

            // 中身の行はいったんスクロール量0(bodyTop起点)で組み立て、最後にまとめて
            // クランプ済みのスクロール量を引く(見出し行だけは動かさないため、ここでは別リストに積む)。
            List<LayoutRow> bodyRows = new ArrayList<>();
            int bodyTop = colY + TITLE_HEIGHT;
            int curY = bodyTop;
            for (Module m : mods) {
                bodyRows.add(new LayoutRow(RowType.MODULE, m, cat, null, null, null, null, null, null, null, null, null, colX, curY, 1.0f));
                curY += ROW_HEIGHT;

                float progress = getExpandProgress(m.getName());
                if (progress > 0.001f) {
                    // heightScale<1のspec(従属設定の行)は、それ自体が
                    // 折りたたみアニメーション中なのでスロットの高さも縮む。行の高さが可変なため、
                    // fullHeightは単純な size()*ROW_HEIGHT ではなく各スロットの実高さの合計にする。
                    List<SubRowSpec> subSpecs = subRowSpecsFor(m);
                    int fullHeight = 0;
                    for (SubRowSpec spec : subSpecs) fullHeight += Math.round(ROW_HEIGHT * spec.heightScale);
                    int revealHeight = Math.round(fullHeight * progress);

                    int blockTop = curY;
                    int subY = curY;
                    for (SubRowSpec spec : subSpecs) {
                        int slotHeight = Math.round(ROW_HEIGHT * spec.heightScale);
                        float coverage;
                        if (slotHeight <= 0) {
                            coverage = 0f;
                        } else {
                            float raw = (revealHeight - (subY - blockTop)) / (float) slotHeight;
                            coverage = Math.max(0f, Math.min(1f, raw)) * spec.heightScale;
                        }
                        bodyRows.add(new LayoutRow(spec.type, m, cat, spec.intSetting, spec.boolSetting, spec.label, spec.valueFormat, spec.colorSetting, spec.stringSetting, spec.enumSetting, spec.keySetting, spec.rangeSetting, colX, subY, coverage));
                        subY += slotHeight;
                    }
                    curY += revealHeight;
                }
            }

            int contentHeight = curY - bodyTop;
            int visibleHeight = Math.max(0, this.minecraft.getWindow().getGuiScaledHeight() - bodyTop);
            int maxScroll = Math.max(0, contentHeight - visibleHeight);
            int clampedOffset = Math.max(0, Math.min(maxScroll, scrollOffset.getOrDefault(cat, 0)));
            scrollOffset.put(cat, clampedOffset);

            // 目標値(clampedOffset)へ指数関数的に近づける。差が小さくなったら丸め誤差で
            // 永遠に近づき続けないよう、そのままスナップする。
            float animated = scrollAnimated.getOrDefault(cat, (float) clampedOffset);
            animated += (clampedOffset - animated) * Math.min(1f, 18f * scrollDelta);
            if (Math.abs(clampedOffset - animated) < 0.5f) animated = clampedOffset;
            scrollAnimated.put(cat, animated);
            int appliedOffset = Math.round(animated);

            for (LayoutRow row : bodyRows) {
                rows.add(appliedOffset == 0 ? row : new LayoutRow(row.type, row.module, row.category, row.intSetting, row.boolSetting, row.label, row.valueFormat, row.colorSetting, row.stringSetting, row.enumSetting, row.keySetting, row.rangeSetting, row.x, row.y - appliedOffset, row.coverage));
            }
        }
        return rows;
    }

    /** 列ごとの背景/縁取り描画に使う、X座標→その列の(上端Y, 最下端Y)のマップ。 */
    private Map<Integer, int[]> computeColumnBounds(List<LayoutRow> rows) {
        Map<Integer, int[]> bounds = new LinkedHashMap<>();
        for (LayoutRow row : rows) {
            int top = row.type == RowType.CATEGORY_HEADER ? row.y : bounds.getOrDefault(row.x, new int[]{row.y, row.y})[0];
            int bottom = row.y + (row.type == RowType.CATEGORY_HEADER ? TITLE_HEIGHT : ROW_HEIGHT);
            int[] existing = bounds.get(row.x);
            if (existing == null) {
                bounds.put(row.x, new int[]{top, bottom});
            } else {
                existing[0] = Math.min(existing[0], top);
                existing[1] = Math.max(existing[1], bottom);
            }
        }
        return bounds;
    }

    private void renderRangeSlider(GuiGraphicsExtractor context, int panelX, int rowY,
                                   IntRangeSetting setting, String label, float fade, float coverage) {
        int trackX = panelX + RowSupport.SLIDER_MARGIN;
        int trackWidth = PANEL_WIDTH - RowSupport.SLIDER_MARGIN * 2;
        int trackY = rowY + ROW_HEIGHT - RowSupport.SLIDER_MARGIN - RowSupport.SLIDER_TRACK_HEIGHT;
        int span = Math.max(1, setting.getMax() - setting.getMin());
        float lowerFrac = (setting.lower() - setting.getMin()) / (float) span;
        float upperFrac = (setting.upper() - setting.getMin()) / (float) span;
        int lowerX = trackX + Math.round(trackWidth * lowerFrac);
        int upperX = trackX + Math.round(trackWidth * upperFrac);

        context.fill(trackX, trackY, trackX + trackWidth, trackY + RowSupport.SLIDER_TRACK_HEIGHT,
                withAlpha(RGB_BODY_BG, ALPHA_BODY_BG * coverage, fade));
        context.fill(lowerX, trackY, Math.max(lowerX + 1, upperX), trackY + RowSupport.SLIDER_TRACK_HEIGHT,
                withAlpha(themeColor(rowY), coverage, fade));
        int handleColor = withAlpha(RGB_HOVER, coverage, fade);
        context.fill(lowerX - 1, trackY - 1, lowerX + 1, trackY + RowSupport.SLIDER_TRACK_HEIGHT + 1, handleColor);
        context.fill(upperX - 1, trackY - 1, upperX + 1, trackY + RowSupport.SLIDER_TRACK_HEIGHT + 1, handleColor);
        renderPanelOutline(context, trackX, trackY, trackWidth, RowSupport.SLIDER_TRACK_HEIGHT,
                fade * coverage, ALPHA_OUTLINE_SLIDER);

        String valueText = ": " + setting.lower() + "–" + setting.upper();
        drawLabelWithFixedValue(context, label, valueText, panelX + 15,
                rowY + RowSupport.SLIDER_LABEL_Y_OFFSET, PANEL_WIDTH - 20, withAlpha(RGB_GRAY, coverage, fade));
    }

    private void beginRangeSliderDrag(IntRangeSetting setting, int trackXBase, double mouseX) {
        int trackX = trackXBase + RowSupport.SLIDER_MARGIN;
        int trackWidth = PANEL_WIDTH - RowSupport.SLIDER_MARGIN * 2;
        double lowerX = trackX + trackWidth * (setting.lower() - setting.getMin())
                / (double) Math.max(1, setting.getMax() - setting.getMin());
        double upperX = trackX + trackWidth * (setting.upper() - setting.getMin())
                / (double) Math.max(1, setting.getMax() - setting.getMin());
        if (Math.abs(mouseX - lowerX) == Math.abs(mouseX - upperX)) {
            draggingRangeUpper = mouseX >= lowerX;
        } else {
            draggingRangeUpper = Math.abs(mouseX - upperX) < Math.abs(mouseX - lowerX);
        }
        draggingRangeSlider = setting;
        draggingSliderX = trackXBase;
        updateRangeSliderValue(setting, trackXBase, mouseX, draggingRangeUpper);
    }

    private void updateRangeSliderValue(IntRangeSetting setting, int trackXBase, double mouseX, boolean upper) {
        int trackX = trackXBase + RowSupport.SLIDER_MARGIN;
        int trackWidth = PANEL_WIDTH - RowSupport.SLIDER_MARGIN * 2;
        float fraction = (float) ((mouseX - trackX) / trackWidth);
        fraction = Math.max(0.0F, Math.min(1.0F, fraction));
        int value = Math.round(setting.getMin() + fraction * (setting.getMax() - setting.getMin()));
        if (upper) setting.setUpper(value);
        else setting.setLower(value);
    }

    // ---------------- CHOICE行のドロップダウン(基底クラスと共有) ----------------

    /** ドロップダウンの元になっているCHOICE行(スクロール等で消えていればnull)。 */
    private LayoutRow dropdownRow(List<LayoutRow> rows) {
        if (dropdown.current() == null) return null;
        for (LayoutRow row : rows) {
            if (row.type == RowType.CHOICE && row.enumSetting == dropdown.current() && row.isInteractive()) return row;
        }
        return null;
    }

    private void renderEnumDropdown(GuiGraphicsExtractor context, List<LayoutRow> rows, int mouseX, int mouseY, float fade) {
        LayoutRow row = dropdownRow(rows);
        renderDropdown(context, row != null, row != null ? row.enumSetting : null,
                row != null ? row.x : 0, row != null ? row.y : 0, mouseX, mouseY, fade);
    }

    /**
     * ドロップダウンが開いている間のクリックを先に処理する。項目を選んだらその値に確定し、
     * 外側をクリックしたら閉じるだけ(裏の行を巻き込んで押さないよう、どちらの場合も消費する)。
     */
    private boolean handleDropdownClick(List<LayoutRow> rows, double mouseX, double mouseY) {
        LayoutRow row = dropdownRow(rows);
        return handleDropdownClick(row != null, row != null ? row.enumSetting : null,
                row != null ? row.x : 0, row != null ? row.y : 0, mouseX, mouseY);
    }

    /**
     * この行が「他のSettingの値に応じて現れ消えする従属行」かどうか(例: BlurがONの時だけ現れる
     * Blur Strength)。従属行は親設定と一体のグループとして
     * 見せたいので、直前の行との仕切り線を描かない(親設定自身の行は独立した設定なので線を残す)。
     */
    private boolean isNestedReveal(LayoutRow row) {
        return switch (row.type) {
            case CHECKBOX -> hasVisibilityDependency(row.boolSetting);
            case SLIDER -> hasVisibilityDependency(row.intSetting);
            case RANGE_SLIDER -> hasVisibilityDependency(row.rangeSetting);
            case TEXT_INPUT -> hasVisibilityDependency(row.stringSetting);
            case CHOICE -> hasVisibilityDependency(row.enumSetting);
            default -> false;
        };
    }

    /**
     * 開閉フェードの現在の進捗(0=透明、1=全開)。GameRendererMixinがBlurの強度をこの値で
     * スケールするために公開している(render()と同じ式だが、renderBackground()経由でのブラー
     * 適用はrender()より前のタイミングで走るため、closing/openStartTime/closeStartTimeから
     * 毎回独立に計算し直す。前フレームの値をキャッシュしていない)。
     */
    public float currentFade() {
        long now = System.currentTimeMillis();
        if (closing) {
            long elapsed = now - closeStartTime;
            return Math.max(0f, 1f - Math.min(1f, elapsed / (float) FADE_DURATION_MS));
        }
        long elapsed = now - openStartTime;
        return Math.min(1f, elapsed / (float) FADE_DURATION_MS);
    }

    /** 閉じるアニメーションを開始する(即座には閉じない)。 */
    private void requestClose() {
        if (!closing) {
            closing = true;
            closeStartTime = System.currentTimeMillis();
            dropdown.close();
        }
    }

    /** アニメーション完了後に実際に画面を閉じてモジュールを無効化する。 */
    private void finalizeClose() {
        if (this.minecraft != null && this.minecraft.gui.screen() == this) {
            this.minecraft.gui.setScreen(null);
        }
        if (clickGuiModule != null) clickGuiModule.setEnabled(false);
    }

    // 強制的に(アニメーションなしで)閉じられるケース用の保険
    @Override
    public void onClose() {
        super.onClose();
        if (clickGuiModule != null) clickGuiModule.setEnabled(false);
    }

    private String getKeyName(int key) {
        if (key <= 0) return Lang.get("bindNone");
        return InputConstants.Type.KEYBOARD.getOrCreate(key).getDisplayName().getString().toUpperCase();
    }

    @Override
    public boolean keyPressed(KeyEvent input) {
        int keyCode = input.key();
        if (bindingModuleName != null) {
            Module m = ModuleManager.INSTANCE.getModuleByName(bindingModuleName);
            if (m != null) {
                if (keyCode == InputConstants.KEY_ESCAPE || keyCode == InputConstants.KEY_DELETE) {
                    m.setKeyBind(-1);
                } else {
                    m.setKeyBind(keyCode);
                }
            }
            bindingModuleName = null;
            ConfigManager.save();
            return true;
        }
        if (bindingKeySetting != null) {
            if (keyCode == InputConstants.KEY_ESCAPE || keyCode == InputConstants.KEY_DELETE) {
                bindingKeySetting.setValue(-1);
            } else {
                bindingKeySetting.setValue(keyCode);
            }
            bindingKeySetting = null;
            ConfigManager.save();
            return true;
        }

        if (handleTextEditKey(input)) return true;

        if (clickGuiModule != null && keyCode == clickGuiModule.getKeyBind()) {
            requestClose();
            return true;
        }
        if (keyCode == InputConstants.KEY_ESCAPE) {
            requestClose();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context) {
        // 26.4からはマウス位置とpartial tickはcontext側から取る
        int mouseX = context.mouseX();
        int mouseY = context.mouseY();
        float delta = context.partialTicks();
        long now = System.currentTimeMillis();
        float fade;

        if (closing) {
            long elapsed = now - closeStartTime;
            float t = Math.min(1f, elapsed / (float) FADE_DURATION_MS);
            fade = 1f - t;
            if (t >= 1f) {
                finalizeClose();
                return; // 閉じる途中なのでこのフレームはもう描画しない
            }
        } else {
            long elapsed = now - openStartTime;
            fade = Math.min(1f, elapsed / (float) FADE_DURATION_MS);
        }

        if (draggingCategory != null && clickGuiModule != null) {
            clickGuiModule.getColumnX(draggingCategory).setValue(panelDrag.x(mouseX));
            clickGuiModule.getColumnY(draggingCategory).setValue(panelDrag.y(mouseY));
        }

        List<LayoutRow> rows = buildLayout();
        Map<Integer, int[]> columnBounds = computeColumnBounds(rows);

        // 列ごとの背景+縁取りを先に描く
        for (Map.Entry<Integer, int[]> col : columnBounds.entrySet()) {
            int colX = col.getKey();
            int colTop = col.getValue()[0];
            int colBottom = col.getValue()[1];
            int bodyTop = colTop + TITLE_HEIGHT;
            context.fill(colX, bodyTop, colX + PANEL_WIDTH, colBottom,
                    withAlpha(RGB_BODY_BG, ALPHA_BODY_BG, fade));
            // 見出し行のタイトル文字と同じ位相(colTop = そのCATEGORY_HEADER行のy)を使うことで、
            // Gradientで色が流れていても、見出しの文字色と枠線の色が揃って見えるようにする。
            renderPanelOutlineWithColor(context, colX, colTop, PANEL_WIDTH, colBottom - colTop, themeColor(colTop), fade, ALPHA_OUTLINE);
        }

        // ホバー中のモジュール行の説明文を、パネルの上に(スクロール用scissorの影響を受けない
        // このループの外で)最後にツールチップとして描くための記録先。
        Module hoveredModuleForTooltip = null;

        int screenBottom = this.minecraft.getWindow().getGuiScaledHeight();
        for (LayoutRow row : rows) {
            // 見出し行以外はスクロールで見出しの上や画面下端を突き抜けうるので、その列の
            // 中身の可視範囲(見出し直下〜画面下端)でクリップしてから描く。
            boolean scissored = row.type != RowType.CATEGORY_HEADER;
            if (scissored) {
                int bodyTop = clickGuiModule.getColumnY(row.category).getValue() + TITLE_HEIGHT;
                context.enableScissor(row.x, bodyTop, row.x + PANEL_WIDTH, screenBottom);
            }

            if (row.type != RowType.CATEGORY_HEADER && !isNestedReveal(row)) {
                renderSeparator(context, row.x, row.y, PANEL_WIDTH, fade);
            }

            if (row.type == RowType.MODULE && row.module.isEnabled()) {
                context.fill(row.x, row.y, row.x + PANEL_WIDTH, row.y + ROW_HEIGHT, withAlpha(themeColor(row.y), ALPHA_MODULE_ENABLED_TINT, fade));
            }

            boolean hover = row.type != RowType.CATEGORY_HEADER && row.isInteractive()
                    && mouseX >= row.x && mouseX <= row.x + PANEL_WIDTH && mouseY >= row.y && mouseY < row.y + ROW_HEIGHT;
            if (hover && row.type != RowType.BUTTON) {
                context.fill(row.x, row.y, row.x + PANEL_WIDTH, row.y + ROW_HEIGHT, withAlpha(RGB_HOVER, ALPHA_HOVER * row.coverage, fade));
            }
            if (hover && row.type == RowType.MODULE && clickGuiModule != null && clickGuiModule.description.getValue()) {
                hoveredModuleForTooltip = row.module;
            }

            switch (row.type) {
                case CATEGORY_HEADER: {
                    boolean headerHover = mouseX >= row.x && mouseX <= row.x + PANEL_WIDTH && mouseY >= row.y && mouseY < row.y + TITLE_HEIGHT;
                    context.fill(row.x, row.y, row.x + PANEL_WIDTH, row.y + TITLE_HEIGHT, withAlpha(RGB_BODY_BG, ALPHA_TITLE_BG, fade));
                    context.fill(row.x, row.y, row.x + PANEL_WIDTH, row.y + TITLE_HEIGHT, withAlpha(themeColor(row.y), ALPHA_TITLE_TINT, fade));
                    if (headerHover) {
                        context.fill(row.x, row.y, row.x + PANEL_WIDTH, row.y + TITLE_HEIGHT, withAlpha(RGB_HOVER, ALPHA_HOVER, fade));
                    }
                    drawMarqueeText(context, row.label, row.x + 5, row.y + 4, PANEL_WIDTH - 10, withAlpha(themeColor(row.y), 1.0f, fade));
                    break;
                }
                case MODULE: {
                    renderModuleRow(context, row.module, row.x, row.y, fade);
                    break;
                }
                case CHOICE: {
                    renderChoiceRow(context, row.enumSetting, row.label, row.x, row.y, row.coverage, fade);
                    break;
                }
                case TEXT_INPUT: {
                    renderTextInputRow(context, row.stringSetting, row.label, row.x, row.y, row.coverage, fade);
                    break;
                }
                case FEATURE_HEADER: {
                    int textColor = row.boolSetting.getValue() ? withAlpha(themeColor(row.y), row.coverage, fade) : withAlpha(RGB_GRAY, row.coverage, fade);
                    drawMarqueeText(context, row.label, row.x + 15, row.y + 4, PANEL_WIDTH - 20, textColor);
                    break;
                }
                case GROUP_HEADER: {
                    int dotsWidth = Fonts.gui().width(this.font,"...");
                    int dotsX = row.x + PANEL_WIDTH - dotsWidth - 5;
                    drawMarqueeText(context, row.label, row.x + 15, row.y + 4, dotsX - 3 - (row.x + 15), withAlpha(RGB_GRAY, row.coverage, fade));
                    Fonts.gui().drawText(context, this.font,"...", dotsX, row.y + 4, withAlpha(RGB_GRAY, row.coverage, fade));
                    break;
                }
                case COLOR_HEADER: {
                    String headerLabel = row.label != null ? row.label : Lang.get("setting.colorSettings");
                    int dotsWidth = Fonts.gui().width(this.font,"...");
                    int dotsX = row.x + PANEL_WIDTH - dotsWidth - 5;
                    int swatchSize = 6;
                    int swatchY = row.y + (ROW_HEIGHT - swatchSize) / 2;
                    int swatchX = dotsX - 4 - swatchSize;
                    drawMarqueeText(context, headerLabel, row.x + 15, row.y + 4, swatchX - 3 - (row.x + 15), withAlpha(RGB_GRAY, row.coverage, fade));
                    Fonts.gui().drawText(context, this.font,"...", dotsX, row.y + 4, withAlpha(RGB_GRAY, row.coverage, fade));
                    context.fill(swatchX, swatchY, swatchX + swatchSize, swatchY + swatchSize, withAlpha(row.colorSetting.currentRgb(), row.coverage, fade));
                    break;
                }
                case CHECKBOX: {
                    renderCheckboxRow(context, row.boolSetting, row.label, row.x, row.y, row.coverage, fade);
                    break;
                }
                case SLIDER: {
                    renderSlider(context, row.x, row.y, row.intSetting, row.label, row.valueFormat, fade, row.coverage);
                    break;
                }
                case RANGE_SLIDER: {
                    renderRangeSlider(context, row.x, row.y, row.rangeSetting, row.label, fade, row.coverage);
                    break;
                }
                case BIND: {
                    boolean listening = row.module.getName().equals(bindingModuleName);
                    String bindStr = listening ? Lang.get("bindListening") : Lang.get("bindPrefix") + getKeyName(row.module.getKeyBind());
                    drawMarqueeText(context, bindStr, row.x + 15, row.y + 4, PANEL_WIDTH - 20, listening ? withAlpha(RGB_RED, row.coverage, fade) : withAlpha(RGB_GRAY, row.coverage, fade));
                    break;
                }
                case KEYBIND: {
                    boolean listening = row.keySetting.equals(bindingKeySetting);
                    String bindStr = row.label + ": " + (listening ? Lang.get("bindListening") : getKeyName(row.keySetting.getValue()));
                    drawMarqueeText(context, bindStr, row.x + 15, row.y + 4, PANEL_WIDTH - 20, listening ? withAlpha(RGB_RED, row.coverage, fade) : withAlpha(RGB_GRAY, row.coverage, fade));
                    break;
                }
                case BUTTON: {
                    // 行内ボタンの寸法・配色。行全体のホバー塗りは出さず
                    // (上の判定でBUTTONは除外)、ボタンの矩形の中だけをホバー扱いにする。
                    int[] rect = RowSupport.rowButtonRect(row.x, row.y, PANEL_WIDTH, ROW_HEIGHT);
                    boolean buttonHover = row.isInteractive()
                            && mouseX >= rect[0] && mouseX <= rect[0] + rect[2] && mouseY >= rect[1] && mouseY <= rect[1] + rect[3];
                    RowSupport.renderRowButton(context, this.font, rect, row.label, buttonHover,
                            withAlpha(RGB_BODY_BG, ALPHA_BODY_BG * row.coverage, fade),
                            withAlpha(RGB_HOVER, ALPHA_HOVER, fade),
                            withAlpha(themeColor(row.y), ALPHA_OUTLINE * row.coverage, fade),
                            withAlpha(themeColor(row.y), row.coverage, fade));
                    break;
                }
                case RESET_SETTINGS: {
                    renderResetSettingsRow(context, row.x, row.y, row.coverage, fade);
                    break;
                }
            }

            if (scissored) {
                context.disableScissor();
            }
        }

        // --- 画面左下固定のResetボタン群 ---
        renderResetButtons(context, mouseX, mouseY, fade);

        // CHOICE行のドロップダウンは、パネル本体のscissorやスクロールに切られないよう行のループの
        // 外(=最前面)で描く。ツールチップよりは下。
        if (dropdown.current() != null) {
            renderEnumDropdown(context, rows, mouseX, mouseY, fade);
        }

        // モジュール行にホバー中なら、一番最後(=何にも隠れない最前面)に説明文をツールチップ表示する。
        // 展開/収納アニメーション中(coverage<1)はhoverさせていないので、ここでの重複チェックは不要。
        updateAndRenderModuleTooltip(context, hoveredModuleForTooltip, mouseX, mouseY, fade);

        super.extractRenderState(context);
    }

    private boolean isGuiResetHovered(double mouseX, double mouseY) {
        return isResetButtonHovered(mouseX, mouseY, guiResetLabel());
    }

    private void renderResetButtons(GuiGraphicsExtractor context, int mouseX, int mouseY, float fade) {
        renderResetButton(context, guiResetLabel(), mouseX, mouseY, fade);
    }

    // マウスカーソルが乗っている列(展開中かつ折りたたまれていないカテゴリー)の中身をスクロールする。
    // 実際のクランプはbuildLayout()側で毎フレーム行うので、ここでは生の値を足し引きするだけでよい。
    private static final int SCROLL_STEP = 24;

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (clickGuiModule == null) return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);

        for (ModuleCategory cat : ModuleCategory.values()) {
            // HUDカテゴリはClickGUIの一覧に一切出さない(HudEditorScreen専用)ので、
            // 座標だけ残っていて他の列と重なっていてもスクロール判定の対象にしない。
            if (cat == ModuleCategory.HUD || collapsedCategories.contains(cat)) continue;

            int colX = clickGuiModule.getColumnX(cat).getValue();
            int colY = clickGuiModule.getColumnY(cat).getValue();
            if (mouseX < colX || mouseX > colX + PANEL_WIDTH || mouseY < colY + TITLE_HEIGHT) continue;

            int current = scrollOffset.getOrDefault(cat, 0);
            scrollOffset.put(cat, current - (int) Math.round(verticalAmount * SCROLL_STEP));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean doubleClick) {
        // 閉じるフェードアニメーション中はまだこのScreenが表示され続けているだけで、
        // 実質的にはもう「閉じた」状態として扱いたい。ここでクリックを一切受け付けないようにしないと、
        // フェードアウト中に裏で見えているモジュール行をクリックしたつもりでON/OFFが切り替わってしまう。
        if (closing) return true;

        if (editingTextSetting != null) commitTextEdit();

        double mouseX = click.x();
        double mouseY = click.y();
        int button = click.button();
        if (button == InputConstants.MOUSE_BUTTON_LEFT && isGuiResetHovered(mouseX, mouseY)) {
            if (clickGuiModule != null) {
                clickGuiModule.resetColumnPositions();
                // HudEditorScreenのカテゴリ別パネルもClickGUIの列と同じ扱いなので、ここでまとめてリセットする
                clickGuiModule.resetHudPanelPositions();
            }
            collapsedCategories.clear();
            ConfigManager.save();
            return true;
        }

        List<LayoutRow> rows = buildLayout();

        // ドロップダウンが開いている間は、それが最前面にあるので他の当たり判定より先に処理する。
        if (dropdown.isOpen() && handleDropdownClick(rows, mouseX, mouseY)) {
            return true;
        }

        if (button == InputConstants.MOUSE_BUTTON_LEFT) {
            for (LayoutRow row : rows) {
                if (row.type != RowType.CATEGORY_HEADER) continue;
                if (mouseX >= row.x && mouseX <= row.x + PANEL_WIDTH && mouseY >= row.y && mouseY <= row.y + TITLE_HEIGHT) {
                    draggingCategory = row.category;
                    panelDrag.start(mouseX, mouseY, row.x, row.y);
                    return true;
                }
            }

            int screenBottom = this.minecraft.getWindow().getGuiScaledHeight();
            for (LayoutRow row : rows) {
                if (mouseX < row.x || mouseX > row.x + PANEL_WIDTH) continue;
                // スクロールで見出しの上や画面下端を突き抜けた行は、render()側でもscissorされて
                // 見えていない。見た目と当たり判定を一致させるため、見出し行以外はその可視範囲
                // (見出し直下〜画面下端)から外れていたらそもそも判定しない。
                if (row.type != RowType.CATEGORY_HEADER) {
                    int bodyTop = clickGuiModule.getColumnY(row.category).getValue() + TITLE_HEIGHT;
                    if (row.y < bodyTop || row.y >= screenBottom) continue;
                }
                // TEXT_INPUTはラベル+入力ボックスで2行ぶんの高さを使うため、クリック判定も2倍にする
                int rowClickHeight = row.type == RowType.TEXT_INPUT ? ROW_HEIGHT * 2 : ROW_HEIGHT;
                if (mouseY >= row.y && mouseY < row.y + rowClickHeight) {
                    if (row.type != RowType.MODULE && !row.isInteractive()) return true; // アニメーション中はクリック無効
                    switch (row.type) {
                        case MODULE: {
                            Module m = row.module;
                            if (m.getName().equals("ClickGUI")) {
                                requestClose();
                                return true;
                            }
                            m.toggle();
                            if (!m.isSilent()) {
                                NotificationManager.sendToggleNotification(m.getDisplayName(), m.isEnabled());
                            }
                            ConfigManager.save();
                            return true;
                        }
                        case CHOICE: {
                            EnumSetting<?> es = row.enumSetting;
                            beginModeSlide("CHOICE:" + System.identityHashCode(es), es.getValue().toString());
                            cycleNext(es);
                            ConfigManager.save();
                            return true;
                        }
                        case TEXT_INPUT: {
                            beginTextEdit(row.stringSetting);
                            return true;
                        }
                        case FEATURE_HEADER: {
                            row.boolSetting.setValue(!row.boolSetting.getValue());
                            ConfigManager.save();
                            return true;
                        }
                        case CHECKBOX: {
                            row.boolSetting.setValue(!row.boolSetting.getValue());
                            ConfigManager.save();
                            return true;
                        }
                        case SLIDER: {
                            draggingSlider = row.intSetting;
                            draggingSliderX = row.x;
                            updateSliderValue(draggingSlider, draggingSliderX, mouseX);
                            return true;
                        }
                        case RANGE_SLIDER: {
                            beginRangeSliderDrag(row.rangeSetting, row.x, mouseX);
                            return true;
                        }
                        case BIND: {
                            String name = row.module.getName();
                            bindingKeySetting = null;
                            bindingModuleName = name.equals(bindingModuleName) ? null : name;
                            return true;
                        }
                        case KEYBIND: {
                            bindingModuleName = null;
                            bindingKeySetting = row.keySetting.equals(bindingKeySetting) ? null : row.keySetting;
                            return true;
                        }
                        case BUTTON: {
                            // 見えているボタンの外(行の余白)は反応させない
                            int[] rect = RowSupport.rowButtonRect(row.x, row.y, PANEL_WIDTH, ROW_HEIGHT);
                            if (mouseX < rect[0] || mouseX > rect[0] + rect[2] || mouseY < rect[1] || mouseY > rect[1] + rect[3]) return true;
                            // アクションが別の画面へ切り替える場合(HudEditor等)もあるので、押したら何も触らず即returnする
                            ((ButtonSetting) row.boolSetting).press();
                            return true;
                        }
                        case RESET_SETTINGS: {
                            resetModuleSettings(row.module);
                            ConfigManager.save();
                            return true;
                        }
                        default:
                            break;
                    }
                }
            }
        } else if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
            for (LayoutRow row : rows) {
                if (row.type == RowType.CATEGORY_HEADER && mouseX >= row.x && mouseX <= row.x + PANEL_WIDTH
                        && mouseY >= row.y && mouseY < row.y + TITLE_HEIGHT) {
                    if (collapsedCategories.contains(row.category)) {
                        collapsedCategories.remove(row.category);
                    } else {
                        collapsedCategories.add(row.category);
                    }
                    return true;
                }
                if (row.type == RowType.MODULE && mouseX >= row.x && mouseX <= row.x + PANEL_WIDTH
                        && mouseY >= row.y && mouseY < row.y + ROW_HEIGHT) {
                    toggleModuleExpanded(row.module.getName());
                    bindingModuleName = null;
                    bindingKeySetting = null;
                    return true;
                }
                if (row.type == RowType.COLOR_HEADER && row.isInteractive() && mouseX >= row.x && mouseX <= row.x + PANEL_WIDTH
                        && mouseY >= row.y && mouseY < row.y + ROW_HEIGHT) {
                    if (expandedSubPanels.contains(row.colorSetting)) {
                        expandedSubPanels.remove(row.colorSetting);
                    } else {
                        expandedSubPanels.add(row.colorSetting);
                    }
                    return true;
                }
                if (row.type == RowType.GROUP_HEADER && row.isInteractive() && mouseX >= row.x && mouseX <= row.x + PANEL_WIDTH
                        && mouseY >= row.y && mouseY < row.y + ROW_HEIGHT) {
                    row.boolSetting.setValue(!row.boolSetting.getValue());
                    ConfigManager.save();
                    return true;
                }
                // Right-click on a CHOICE row opens the "..." dropdown listing every option, so a
                // setting with many modes can be picked directly instead of cycling one by one
                // (left-click still advances to the next value).
                if (row.isInteractive() && mouseX >= row.x && mouseX <= row.x + PANEL_WIDTH
                        && mouseY >= row.y && mouseY < row.y + ROW_HEIGHT) {
                    switch (row.type) {
                        case CHOICE: {
                            dropdown.toggle(row.enumSetting);
                            return true;
                        }
                        default:
                            break;
                    }
                }
            }
        }
        return super.mouseClicked(click, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent click, double deltaX, double deltaY) {
        int button = click.button();
        if (button == InputConstants.MOUSE_BUTTON_LEFT && draggingSlider != null) {
            updateSliderValue(draggingSlider, draggingSliderX, click.x());
            return true;
        }
        if (button == InputConstants.MOUSE_BUTTON_LEFT && draggingRangeSlider != null) {
            updateRangeSliderValue(draggingRangeSlider, draggingSliderX, click.x(), draggingRangeUpper);
            return true;
        }
        return super.mouseDragged(click, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent click) {
        int button = click.button();
        if (button == InputConstants.MOUSE_BUTTON_LEFT && draggingCategory != null) {
            ConfigManager.save();
            draggingCategory = null;
            panelDrag.stop();
        }
        if (button == InputConstants.MOUSE_BUTTON_LEFT && draggingSlider != null) {
            ConfigManager.save();
            draggingSlider = null;
        }
        if (button == InputConstants.MOUSE_BUTTON_LEFT && draggingRangeSlider != null) {
            ConfigManager.save();
            draggingRangeSlider = null;
        }
        return super.mouseReleased(click);
    }

    // 1.21.11では render() を呼ぶ前に renderWithTooltip() が自動で renderBackground()
    // (ぼかし+暗転)を呼ぶようになった(1.18.2では明示的に呼ばない限り発生しなかった)。
    // ClickGUIはゲーム画面に重ねて出す想定なので、バニラの自動暗転は使わない。ただしClickGUIの
    // blur設定がONの時だけ、ここで明示的にブラーをかける(強さはバニラのメニュー背景ぼかし設定に従う)。
    // context.applyBlur()は1フレームに1回しか呼べない
    // (2回目でIllegalStateException)ので、ここ以外では呼ばないこと。
    @Override
    public void extractBackground(GuiGraphicsExtractor context) {
        Module m = ModuleManager.INSTANCE.getModuleByName("ClickGUI");
        // 完全に閉じ切った(fade<=0)フレームでブラーパスを回してもどうせ強度0で無意味なので省く。
        if (m instanceof ClickGUI cg && cg.blur.getValue() && currentFade() > 0.001f) {
            context.blurBeforeThisStratum();
        }
    }
}
