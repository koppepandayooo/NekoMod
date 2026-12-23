package jp.koppepan.nekomod.features.gui;

import jp.koppepan.nekomod.features.gui.rows.EnumDropdown;
import jp.koppepan.nekomod.features.gui.rows.ModeSlideAnimator;
import jp.koppepan.nekomod.features.gui.rows.ModuleTooltip;
import jp.koppepan.nekomod.features.gui.rows.PanelDrag;
import jp.koppepan.nekomod.features.gui.rows.RevealAnimator;
import jp.koppepan.nekomod.features.gui.rows.RowSupport;
import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.client.ClickGUI;
import jp.koppepan.nekomod.features.setting.BoolSetting;
import jp.koppepan.nekomod.features.setting.EnumSetting;
import jp.koppepan.nekomod.features.setting.IntSetting;
import jp.koppepan.nekomod.features.setting.Setting;
import jp.koppepan.nekomod.features.setting.StringSetting;
import jp.koppepan.nekomod.manager.ConfigManager;
import jp.koppepan.nekomod.manager.ModuleManager;
import jp.koppepan.nekomod.util.Fonts;
import jp.koppepan.nekomod.util.Lang;
import jp.koppepan.nekomod.util.Theme;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import com.mojang.blaze3d.platform.InputConstants;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntFunction;

/**
 * ClickGUIScreenとHudEditorScreenに共通する「モジュール一覧+展開式の設定行」画面の基底クラス。
 * 両画面で値・挙動が一致していた色/寸法定数、展開アニメーション、入れ子行の折りたたみ、
 * CHOICE行のドロップダウン、ツールチップ、テキスト編集、スライダードラッグ、共通の行描画を
 * ここに集約する。画面ごとに違う部分(列/パネルのレイアウト、設定行の組み立て、入力の
 * 振り分け順、背景描画)は各サブクラスに残す。
 *
 * フェード係数(fade)を持つのはClickGUIScreenだけなので、共通メソッドはfadeを引数で受け取り、
 * HudEditorScreenからは常に1.0fを渡す(従来の「fade無し」計算と等価)。
 */
abstract class ModuleSettingsScreen extends Screen {

    // --- 共通の色(アルファは withAlpha() で毎フレーム計算するのでここでは含めない) ---
    protected static final int RGB_TITLE_BG = 0x2A2E2C;
    protected static final int RGB_BODY_BG = 0x000000;
    protected static final int RGB_HOVER = 0xFFFFFF;
    protected static final int RGB_GRAY = 0xAAAAAA;
    protected static final int RGB_RED = 0xFF5555;
    protected static final int RGB_SEPARATOR = 0x000000;

    protected static final float ALPHA_BODY_BG = 0xCC / 255f;   // 元々0x99だったのを暗めに変更
    protected static final float ALPHA_HOVER = 0x44 / 255f;    // 元々の 0x44FFFFFF 相当
    protected static final float ALPHA_OUTLINE = 0.6f;
    // スライダーのトラックは高さ3pxしかなく、パネル枠と同じ濃さの縁取りだと相対的に太く目立ちすぎるため
    // 薄めにする(1px幅自体はDrawContext.fillの最小単位でこれ以上細くできないので、濃さで軽く見せる)。
    protected static final float ALPHA_OUTLINE_SLIDER = 0.3f;
    protected static final float ALPHA_TITLE_TINT = 0.5f; // 見出しバーに重ねるテーマカラーの薄さ
    protected static final float ALPHA_TITLE_BG = 0.85f; // 見出しバーの下地(RGB_BODY_BGと同系統の薄い黒)
    protected static final float ALPHA_MODULE_ENABLED_TINT = 0.2f; // ONのモジュール行に重ねるテーマカラーの薄さ
    protected static final float ALPHA_SEPARATOR = 0.4f; // 行と行の間の薄い仕切り線

    // パネル寸法。両画面で統一済み(別々の画面なので値が独立してズレていたが、見比べると
    // 大きさが違って違和感があったため揃えた)。ClickGUI.javaの列間隔(60 + slot*104)も
    // この幅+4pxの隙間に合わせてある。
    protected static final int PANEL_WIDTH = 100;
    protected static final int TITLE_HEIGHT = 14;
    protected static final int ROW_HEIGHT = 14;

    protected static final int RESET_BTN_HEIGHT = 14;

    protected static final long EXPAND_DURATION_MS = 150;

    // 展開中の設定パネル(複数同時展開可)。値はアニメーション開始時刻。
    protected final Set<String> expandedModules = new HashSet<>();
    protected final Map<String, Long> expandAnimStart = new HashMap<>();

    // Settingインスタンスをトグル元とする入れ子行(Blur配下のblurStrength、
    // logoMode=FILEの時だけ出るlogoCustomPathなど)の
    // 折りたたみアニメーション用。モジュール展開(expandedModules)と違い設定値そのものが
    // トグル元になるため、キーごとに前回値+アニメーション開始時刻を持つ。キーはSettingインスタンス
    // そのもの(またはClickGUIScreenのexpandedSubPanels用のColorSettingインスタンス)。
    protected final RevealAnimator nestedReveal = new RevealAnimator(EXPAND_DURATION_MS);

    // CHOICE行を右クリックした時に開く、選択肢を全部並べたドロップダウン。選択肢が多い設定を
    // 左右クリックで1つずつ回すのが辛いため、一覧から直接選べるようにしたもの。表示位置は毎フレーム
    // 行一覧から引き直すので、スクロールや展開状態の変化にも追従する。
    protected final EnumDropdown dropdown = new EnumDropdown(EXPAND_DURATION_MS);

    // --- モジュール説明ツールチップ(ホバーしてから少し待ってフェードイン/アウト) ---
    protected final ModuleTooltip tooltip = new ModuleTooltip();

    // パネルのタイトルバードラッグ(ClickGUIのカテゴリー列/HudEditorのHUDパネル共通)。
    protected final PanelDrag panelDrag = new PanelDrag();

    // 現在編集中のTEXT_INPUT行のSetting(nullなら誰も編集していない)。編集中は
    // editBufferにだけ反映し、Enter/他行クリック時にcommitTextEdit()でSettingへ確定する。
    protected StringSetting editingTextSetting = null;
    protected StringBuilder editBuffer = new StringBuilder();
    protected boolean editTextAllSelected = false;

    // 現在ドラッグ中のスライダー設定と、そのスライダーが属する列/パネルのX座標(nullならドラッグ中ではない)
    protected IntSetting draggingSlider = null;
    protected int draggingSliderX = 0;

    protected ModuleSettingsScreen(Component title) {
        super(title);
    }

    /** ClickGUIモジュール(色設定と列位置の持ち主)。見つからなければnull。 */
    protected ClickGUI clickGuiModule() {
        Module m = ModuleManager.INSTANCE.getModuleByName("ClickGUI");
        return (m instanceof ClickGUI) ? (ClickGUI) m : null;
    }

    /**
     * テーマカラー(アルファなしRGB)。両画面ともGUIなので、ClickGUI自身の個別カラー設定を
     * 優先する。デフォルトはGlobalモードなので、設定を変えない限りInterfaceのGlobal Colorに
     * 追従する(Theme.rgb()と同じ結果になる)。
     */
    protected int themeColor() { return themeColor(0.0); }

    /**
     * 行のY座標に応じたテーマカラー。Gradientモード中、行ごとに位相をずらして流れるように
     * 見せる(y/15.0で位相をずらす)。特定の行に属さない要素はphase無しのthemeColor()を使う。
     */
    protected int themeColor(int y) { return themeColor(y / 15.0); }

    private int themeColor(double phaseOffset) {
        ClickGUI clickGui = clickGuiModule();
        if (clickGui == null) return Theme.rgb(phaseOffset);
        double directedPhase = clickGui.isDirectionUp() ? -phaseOffset : phaseOffset;
        return clickGui.color.currentRgb(directedPhase);
    }

    /**
     * 色(アルファなしRGB)にアルファを付与する。
     * TextRenderer.tweakTransparency() は色のアルファ上位6bitが0(=alpha 0〜3)だと
     * 「無指定」とみなして強制的に不透明にしてしまうため、最低でも4は残すようにしている。
     */
    protected static int withAlpha(int rgb, float alpha) {
        return RowSupport.withAlpha(rgb, alpha);
    }

    /** baseAlphaFraction はテーマ本来の透明度(0.0〜1.0)、fade は現在のアニメーション係数(0.0〜1.0)。 */
    protected static int withAlpha(int rgb, float baseAlphaFraction, float fade) {
        return RowSupport.withAlpha(rgb, baseAlphaFraction * fade);
    }

    /** モジュールの設定パネルの展開/折りたたみを切り替え、アニメーション開始時刻を記録する。 */
    protected void toggleModuleExpanded(String moduleName) {
        if (expandedModules.contains(moduleName)) {
            expandedModules.remove(moduleName);
        } else {
            expandedModules.add(moduleName);
        }
        expandAnimStart.put(moduleName, System.currentTimeMillis());
    }

    /** モジュールの設定パネルの展開度(0.0=収納済み 〜 1.0=完全展開)を、開始時刻からの経過時間で計算する。 */
    protected float getExpandProgress(String moduleName) {
        boolean target = expandedModules.contains(moduleName);
        Long start = expandAnimStart.get(moduleName);
        if (start == null) return target ? 1f : 0f;
        long elapsed = System.currentTimeMillis() - start;
        float t = Math.min(1f, elapsed / (float) EXPAND_DURATION_MS);
        return target ? t : 1f - t;
    }

    /**
     * あるSetting(または展開状態の管理キー)の入れ子行の折りたたみ度(0.0=収納済み 〜 1.0=完全展開)を
     * 計算する。getExpandProgress()と同じ考え方だが、対象がSetからではなく単一の値そのものなので、
     * 呼び出しのたびに前回値と比較して変化を検知し、変化した瞬間だけアニメーション開始時刻を記録する。
     * keyはSettingインスタンス自身、またはColorSettingインスタンス(expandedSubPanels用)。
     */
    protected float nestedProgress(Object key, boolean target) {
        return nestedReveal.progress(key, target);
    }

    /**
     * この行が「他のSettingの値に応じて現れ消えする従属行」かどうかを判定する部品。
     * 従属行は親設定と一体のグループとして見せたいので、直前の行との仕切り線を描かない
     * (親設定自身の行は独立した設定なので線を残す)。行の型(RowType)が画面ごとに違うため、
     * 型ごとの振り分け自体は各サブクラスのisNestedReveal()に残す。
     */
    protected static boolean hasVisibilityDependency(Setting<?> setting) {
        return setting != null && setting.hasVisibilityDependency();
    }

    // EnumSetting<E extends Enum<E> & Id>のような自己参照バウンドは、ローカル変数
    // EnumSetting<?>に対してes.setValue(es.next())と直接書くとjavacがes.next()とes.setValue()を
    // 別々のキャプチャとして扱い失敗することがあるため、呼び出しごとに型変数Eを1つ固定できる
    // ジェネリックメソッドを経由する(標準的な回避策)。
    // 巡回もドロップダウンと同じ表示順(A-Z)で行う。enumの宣言順のままだと、一覧の並びとクリックで
    // 進む順番が食い違って気持ち悪いため(EnumSetting#displayOrder()参照)。
    protected static <E extends Enum<E> & EnumSetting.Id> void cycleNext(EnumSetting<E> es) {
        RowSupport.cycleNext(es);
    }

    protected static <E extends Enum<E> & EnumSetting.Id> void cyclePrevious(EnumSetting<E> es) {
        RowSupport.cyclePrevious(es);
    }

    // Mode/style rows (Notification's style, etc.): when the value changes, the old
    // text slides out to the right while fading, and the new text slides in from the left to
    // replace it. Keyed per-row (RowType + identity of whatever holds the value) so unrelated rows
    // never share an animation.
    protected final ModeSlideAnimator modeSlide = new ModeSlideAnimator();

    /** Call right before changing a mode/style setting's value (forward/next), to start its slide transition. */
    protected void beginModeSlide(String key, String previousText) {
        modeSlide.begin(key, previousText);
    }

    /** Same as above, but reverse=true plays the transition backwards (for right-click/previous). */
    protected void beginModeSlide(String key, String previousText, boolean reverse) {
        modeSlide.begin(key, previousText, reverse);
    }

    /**
     * ラベルが列の幅に収まらない場合だけ、ピンポン球のように左右へ往復スクロールしながら描画する
     * (両端で少し停止してから折り返す)。収まる場合は普通に左詰めで描画するだけで、アニメーションは
     * 一切発生しない。スクロール位置は現在時刻だけから計算するので、行ごとの状態を覚える必要はない。
     */
    protected void drawMarqueeText(GuiGraphicsExtractor context, String text, int x, int y, int maxWidth, int color) {
        RowSupport.drawMarqueeText(context, this.font, text, x, y, maxWidth, color);
    }

    /**
     * Draws a static prefix ("Mode: ") followed by a value that slides when it changes. Only the
     * value part animates - the prefix never moves, so e.g. "Mode: " stays put while "Default"
     * slides out and "Custom" slides in to replace it. Forward transitions slide the new value in
     * from the left; reverse (right-click/previous) transitions slide it in from the right instead,
     * so the motion always matches which way the user just cycled. Everything is scissored to
     * x >= valueX so neither the outgoing nor incoming text can ever overlap the static prefix.
     */
    protected void drawSlidingText(GuiGraphicsExtractor context, String key, String prefix, String value, int x, int y, int color) {
        modeSlide.drawSlidingText(context, this.font, key, prefix, value, x, y, color);
    }

    /**
     * 「ラベル: 値」の値部分は常に右側の固定位置に表示し(数値が動くと読みづらいため)、
     * 収まらない時はラベル部分だけがピンポンスクロールする(値は動かない)。全体が収まる時は
     * 単純に連結して描画するだけで、アニメーションは発生しない。
     */
    protected void drawLabelWithFixedValue(GuiGraphicsExtractor context, String label, String valueText, int x, int y, int maxWidth, int color) {
        RowSupport.drawLabelWithFixedValue(context, this.font, label, valueText, x, y, maxWidth, color);
    }

    /** Integer設定用のスライダーを描画する(トラック全体を薄く塗り、現在値までをテーマカラーで塗る)。 */
    protected void renderSlider(GuiGraphicsExtractor context, int panelX, int rowY, IntSetting setting, String label, IntFunction<String> valueFormat, float fade, float coverage) {
        int trackBgColor = withAlpha(RGB_BODY_BG, ALPHA_BODY_BG * coverage, fade);
        int trackFilledColor = withAlpha(themeColor(rowY), coverage, fade);
        int outlineColor = withAlpha(themeColor(), ALPHA_OUTLINE_SLIDER, fade * coverage);
        int labelColor = withAlpha(RGB_GRAY, coverage, fade);
        RowSupport.renderSlider(context, this.font, panelX, rowY, PANEL_WIDTH, ROW_HEIGHT, setting, label, valueFormat,
                trackBgColor, trackFilledColor, outlineColor, labelColor);
    }

    /** マウスX座標からスライダーの値を計算してSettingに反映する。trackXBaseは対象スライダーが属する列/パネルのX座標。 */
    protected void updateSliderValue(IntSetting setting, int trackXBase, double mouseX) {
        RowSupport.updateSliderValue(setting, trackXBase, mouseX, PANEL_WIDTH);
    }

    /** パネル全体(タイトル+一覧)の輪郭を薄いテーマカラーで縁取る。 */
    protected void renderPanelOutline(GuiGraphicsExtractor context, int px, int py, int pw, int ph, float fade) {
        renderPanelOutline(context, px, py, pw, ph, fade, ALPHA_OUTLINE);
    }

    protected void renderPanelOutline(GuiGraphicsExtractor context, int px, int py, int pw, int ph, float fade, float alpha) {
        renderPanelOutlineWithColor(context, px, py, pw, ph, themeColor(), fade, alpha);
    }

    /**
     * 縁取りの基準色を呼び出し側から指定できる版。カテゴリ列の縁取り(colTopの位相を使う)のように
     * 「囲んでいる中身の一部と位相を合わせたい」場合に使う。それ以外(スライダー等、常に単色でよい
     * 場所)は上のthemeColor()固定の2つのオーバーロードのままでよい。
     */
    protected void renderPanelOutlineWithColor(GuiGraphicsExtractor context, int px, int py, int pw, int ph, int rgb, float fade, float alpha) {
        RowSupport.renderOutline(context, px, py, pw, ph, withAlpha(rgb, alpha, fade));
    }

    /** 行と行の間に入れる薄い仕切り線。 */
    protected void renderSeparator(GuiGraphicsExtractor context, int px, int rowY, int pw, float fade) {
        context.fill(px, rowY, px + pw, rowY + 1, withAlpha(RGB_SEPARATOR, ALPHA_SEPARATOR, fade));
    }

    /**
     * モジュール説明ツールチップの表示。ホバー遅延・フェード・表示中の切り替え制御は
     * {@link ModuleTooltip}に任せ、ここでは色の合成(テーマカラー×fade)だけを担当する。
     */
    protected void updateAndRenderModuleTooltip(GuiGraphicsExtractor context, Module hoveredModule, int mouseX, int mouseY, float fade) {
        float alpha = tooltip.update(hoveredModule);
        Module m = tooltip.current();
        if (m == null || alpha <= 0.01f) return;
        String d = m.getDescription();
        if (d == null || d.isEmpty()) return;
        List<String> lines = Fonts.gui().wrapText(this.font, d, 200);
        int screenWidth = this.minecraft.getWindow().getGuiScaledWidth();
        int screenHeight = this.minecraft.getWindow().getGuiScaledHeight();
        ModuleTooltip.render(context, this.font, screenWidth, screenHeight, lines, mouseX, mouseY,
            withAlpha(RGB_BODY_BG, ALPHA_BODY_BG, fade * alpha),
            withAlpha(themeColor(), ALPHA_OUTLINE, fade * alpha),
            withAlpha(RGB_GRAY, 1.0f, fade * alpha));
    }

    // ---------------- CHOICE行のドロップダウン(rows.EnumDropdown) ----------------
    // 元になっているCHOICE行の探し方(行の型・座標の持ち方)は画面ごとに違うため、
    // 各サブクラスが行を見つけて、見つかったかどうかと行の左上座標をここへ渡す。

    protected void renderDropdown(GuiGraphicsExtractor context, boolean rowFound, EnumSetting<?> enumSetting,
                                  int rowX, int rowY, int mouseX, int mouseY, float fade) {
        float progress = dropdown.progress();
        if (!rowFound || progress <= 0.001f) {
            // 元の行がスクロール/展開の収納で消えた、または閉じるアニメーションが終わった。
            // 開きっぱなしにしない。
            if (!rowFound) dropdown.forceClose();
            if (!dropdown.isOpen()) dropdown.forget();
            return;
        }

        int screenHeight = this.minecraft.getWindow().getGuiScaledHeight();
        int[] bounds = EnumDropdown.computeBounds(rowX, rowY, PANEL_WIDTH, ROW_HEIGHT,
                enumSetting.getOptions().length, screenHeight);
        int[] visibleRect = EnumDropdown.computeVisibleRect(bounds, progress);
        EnumDropdown.render(context, this.font, enumSetting, visibleRect, mouseX, mouseY,
                withAlpha(RGB_BODY_BG, 1.0f, fade),
                withAlpha(themeColor(), ALPHA_OUTLINE, fade),
                withAlpha(RGB_HOVER, ALPHA_HOVER, fade),
                withAlpha(RGB_GRAY, 1.0f, fade),
                optionY -> withAlpha(themeColor(optionY), 1.0f, fade));
    }

    /**
     * ドロップダウンが開いている間のクリックを先に処理する。項目を選んだらその値に確定し、
     * 外側をクリックしたら閉じるだけ(裏の行を巻き込んで押さないよう、どちらの場合も消費する)。
     */
    protected boolean handleDropdownClick(boolean rowFound, EnumSetting<?> enumSetting,
                                          int rowX, int rowY, double mouseX, double mouseY) {
        if (!rowFound) {
            dropdown.close();
            return false;
        }

        int screenHeight = this.minecraft.getWindow().getGuiScaledHeight();
        int[] bounds = EnumDropdown.computeBounds(rowX, rowY, PANEL_WIDTH, ROW_HEIGHT,
                enumSetting.getOptions().length, screenHeight);
        int[] visibleRect = EnumDropdown.computeVisibleRect(bounds, dropdown.progress());
        Integer slot = EnumDropdown.slotAt(visibleRect, mouseX, mouseY);
        if (slot != null) {
            int[] order = enumSetting.displayOrder();
            if (slot >= 0 && slot < order.length) {
                int option = order[slot];
                beginModeSlide("CHOICE:" + System.identityHashCode(enumSetting), enumSetting.getValue().toString());
                RowSupport.selectOption(enumSetting, option);
                ConfigManager.save();
            }
        }
        dropdown.close();
        return true;
    }

    // ---------------- 共通の行描画 ----------------

    /**
     * モジュール名の行(ONならテーマカラー、OFFならグレー。右端に展開インジケーター)。
     * モジュール名の左余白は5px(両画面で統一)。
     */
    protected void renderModuleRow(GuiGraphicsExtractor context, Module module, int x, int rowY, float fade) {
        int textOffset = 5;
        int textColor = module.isEnabled() ? withAlpha(themeColor(rowY), 1.0f, fade) : withAlpha(RGB_GRAY, 1.0f, fade);
        String expandIndicator = expandedModules.contains(module.getName()) ? "-" : "+";
        int indicatorWidth = Fonts.gui().width(this.font, expandIndicator);
        drawMarqueeText(context, module.getDisplayName(), x + textOffset, rowY + 4, PANEL_WIDTH - textOffset - 8 - indicatorWidth, textColor);
        Fonts.gui().drawText(context, this.font, expandIndicator, x + PANEL_WIDTH - indicatorWidth - 5, rowY + 4, withAlpha(RGB_GRAY, 1.0f, fade));
    }

    /** チェックボックス行(ONならテーマカラー、OFFならグレー)。 */
    protected void renderCheckboxRow(GuiGraphicsExtractor context, BoolSetting boolSetting, String label, int x, int rowY, float coverage, float fade) {
        int textColor = boolSetting.getValue() ? withAlpha(themeColor(rowY), coverage, fade) : withAlpha(RGB_GRAY, coverage, fade);
        drawMarqueeText(context, label, x + 15, rowY + 4, PANEL_WIDTH - 20, textColor);
    }

    /** CHOICE行(プレフィックス固定+値のスライド表示+右端のkebabメニューアイコン)。 */
    protected void renderChoiceRow(GuiGraphicsExtractor context, EnumSetting<?> enumSetting, String label, int x, int rowY, float coverage, float fade) {
        String prefix = label != null ? label : Lang.get("modePrefix");
        drawSlidingText(context, "CHOICE:" + System.identityHashCode(enumSetting), prefix, enumSetting.getValue().toString(), x + 15, rowY + 4, withAlpha(RGB_GRAY, coverage, fade));
        // 右クリックで選択肢一覧を開けることを示す縦3点のkebabメニューアイコン。
        // 行の高さではなく、隣に並ぶ文字の実際の高さ(Fonts.height)に対して中央揃えする。
        int dotsColor = dropdown.isOpenFor(enumSetting) ? themeColor(rowY) : RGB_GRAY;
        int dotsX = x + PANEL_WIDTH - EnumDropdown.INDICATOR_WIDTH - 6;
        int dotsY = rowY + 4 + (Fonts.gui().height(this.font) - EnumDropdown.INDICATOR_HEIGHT) / 2;
        EnumDropdown.renderIndicator(context, dotsX, dotsY, withAlpha(dotsColor, coverage, fade));
    }

    /**
     * TEXT_INPUT行。ラベルと入力欄が横並びだと文字が被るため、上段にラベル・下段に入力ボックスを
     * 縦に並べる(この行はheightScale=2で呼ばれる前提、1行ぶん(ROW_HEIGHT)を
     * ラベル用、残りを入力ボックス用に使う)。
     */
    protected void renderTextInputRow(GuiGraphicsExtractor context, StringSetting stringSetting, String label, int x, int rowY, float coverage, float fade) {
        boolean editingThis = stringSetting == editingTextSetting;
        String displayValue = editingThis ? editBuffer.toString() : stringSetting.getValue();

        drawMarqueeText(context, label, x + 15, rowY + 4, PANEL_WIDTH - 20, withAlpha(RGB_GRAY, coverage, fade));

        int boxWidth = PANEL_WIDTH - 22;
        int boxHeight = 12;
        int boxX = x + 15;
        int boxY = rowY + ROW_HEIGHT + 2;
        context.fill(boxX, boxY, boxX + boxWidth, boxY + boxHeight, withAlpha(RGB_BODY_BG, ALPHA_BODY_BG, fade));
        if (editingThis) {
            context.fill(boxX, boxY, boxX + boxWidth, boxY + 1, withAlpha(themeColor(rowY), 1f, fade));
        }

        String shown = displayValue;
        int maxTextWidth = boxWidth - 8;
        while (!shown.isEmpty() && Fonts.gui().width(this.font, shown) > maxTextWidth) {
            shown = shown.substring(1); // 長すぎる時は先頭を削り、直近の入力(末尾側)が見えるようにする
        }

        boolean showSelection = editingThis && editTextAllSelected && !shown.isEmpty();
        if (showSelection) {
            int selWidth = Fonts.gui().width(this.font, shown);
            context.fill(boxX + 3, boxY + 1, boxX + 4 + selWidth, boxY + boxHeight - 1, withAlpha(themeColor(rowY), 0.6f, fade));
        }
        if (editingThis && !editTextAllSelected && (System.currentTimeMillis() / 500) % 2 == 0) {
            shown = shown + "_";
        }
        Fonts.gui().drawText(context, this.font, shown, boxX + 4, boxY + 2, withAlpha(RGB_HOVER, coverage, fade));
    }

    /** 設定リセット行。 */
    protected void renderResetSettingsRow(GuiGraphicsExtractor context, int x, int rowY, float coverage, float fade) {
        Fonts.gui().drawText(context, this.font, Lang.get("settingsReset"), x + 15, rowY + 4, withAlpha(RGB_RED, coverage, fade));
    }

    /** モジュールの設定をデフォルトに戻す。 */
    protected void resetModuleSettings(Module m) {
        RowSupport.resetModuleSettings(m);
    }

    // ---------------- 画面左下固定のリセットボタン ----------------
    // ラベルと押した時の動作は画面ごとに違う(ClickGUIは列位置、HudEditorはHUD配置のリセット)。

    protected int resetButtonX() { return 5; }
    protected int resetButtonY() { return this.minecraft.getWindow().getGuiScaledHeight() - RESET_BTN_HEIGHT - 5; }

    protected int resetButtonWidth(String label) {
        return Fonts.gui().width(this.font, label) + 8;
    }

    protected boolean isResetButtonHovered(double mouseX, double mouseY, String label) {
        int bx = resetButtonX();
        int by = resetButtonY();
        int bw = resetButtonWidth(label);
        return mouseX >= bx && mouseX <= bx + bw && mouseY >= by && mouseY <= by + RESET_BTN_HEIGHT;
    }

    protected void renderResetButton(GuiGraphicsExtractor context, String label, int mouseX, int mouseY, float fade) {
        int bx = resetButtonX();
        int by = resetButtonY();
        int bw = resetButtonWidth(label);
        boolean hover = mouseX >= bx && mouseX <= bx + bw && mouseY >= by && mouseY <= by + RESET_BTN_HEIGHT;
        RowSupport.renderButton(context, this.font, bx, by, bw, RESET_BTN_HEIGHT, label, hover,
                withAlpha(RGB_TITLE_BG, ALPHA_TITLE_BG, fade),
                withAlpha(RGB_HOVER, ALPHA_HOVER, fade),
                withAlpha(themeColor(), ALPHA_OUTLINE, fade),
                withAlpha(themeColor(), 1.0f, fade));
    }

    // ---------------- テキスト編集 ----------------

    /**
     * テキスト編集中のキー入力を処理する。編集中でなければ何もせずfalseを返す
     * (呼び出し側は通常のキー処理へ進む)。編集中は常にtrue(キーを消費する)。
     * 呼び出す位置(キーバインド待ちやESC処理との前後関係)は画面ごとに違うため、
     * 各サブクラスのkeyPressed()から適切な位置で呼ぶ。
     */
    protected boolean handleTextEditKey(KeyEvent input) {
        if (editingTextSetting == null) return false;
        int keyCode = input.key();
        boolean ctrl = (input.modifiers() & InputConstants.MOD_CONTROL) != 0;
        if (keyCode == InputConstants.KEY_RETURN || keyCode == InputConstants.KEY_NUMPADENTER) {
            commitTextEdit();
        } else if (keyCode == InputConstants.KEY_ESCAPE) {
            endTextEdit();
        } else if (ctrl && keyCode == InputConstants.KEY_A) {
            editTextAllSelected = true;
        } else if (ctrl && keyCode == InputConstants.KEY_V) {
            String clipboard = this.minecraft.keyboardHandler.getClipboard();
            if (editTextAllSelected) {
                editBuffer.setLength(0);
                editTextAllSelected = false;
            }
            if (clipboard != null) editBuffer.append(clipboard.replace("\n", "").replace("\r", ""));
        } else if (keyCode == InputConstants.KEY_BACKSPACE) {
            if (editTextAllSelected) {
                editBuffer.setLength(0);
                editTextAllSelected = false;
            } else if (editBuffer.length() > 0) {
                editBuffer.deleteCharAt(editBuffer.length() - 1);
            }
        }
        return true;
    }

    @Override
    public boolean charTyped(CharacterEvent input) {
        if (editingTextSetting != null) {
            if (input.isAllowedChatCharacter()) {
                if (editTextAllSelected) {
                    editBuffer.setLength(0);
                    editTextAllSelected = false;
                }
                editBuffer.appendCodePoint(input.codepoint());
            }
            return true;
        }
        return super.charTyped(input);
    }

    protected void commitTextEdit() {
        if (editingTextSetting == null) return;
        editTextAllSelected = false;
        editingTextSetting.setValue(editBuffer.toString());
        ConfigManager.save();
        endTextEdit();
    }

    // 26.3ではGui#setScreenが画面切替のたびにSDLのテキスト入力を止めるため、自前のテキスト欄も
    // 編集開始時にstartTextInput、終了時にstopTextInputで対にしないとcharTypedが一切届かない
    // (Ctrl+Vはkey経由なので貼り付けだけ動く)。
    protected void beginTextEdit(StringSetting setting) {
        editingTextSetting = setting;
        editBuffer = new StringBuilder(setting.getValue());
        editTextAllSelected = false;
        this.minecraft.textInputManager().startTextInput(this);
    }

    protected void endTextEdit() {
        editingTextSetting = null;
        editTextAllSelected = false;
        this.minecraft.textInputManager().stopTextInput(this);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
