package jp.koppepan.nekomod.features.gui;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.ModuleCategory;
import jp.koppepan.nekomod.features.modules.client.ClickGUI;
import jp.koppepan.nekomod.features.setting.BoolSetting;
import jp.koppepan.nekomod.features.setting.ButtonSetting;
import jp.koppepan.nekomod.features.setting.EnumSetting;
import jp.koppepan.nekomod.features.setting.IntSetting;
import jp.koppepan.nekomod.features.setting.Setting;
import jp.koppepan.nekomod.features.setting.StringSetting;
import jp.koppepan.nekomod.manager.ConfigManager;
import jp.koppepan.nekomod.manager.HudDragManager;
import jp.koppepan.nekomod.manager.ModuleManager;
import jp.koppepan.nekomod.util.Fonts;
import jp.koppepan.nekomod.util.Lang;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import com.mojang.blaze3d.platform.InputConstants;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/**
 * HUD要素の配置・設定編集画面。従来の「HUD」パネル(HUDカテゴリの全モジュール)に加え、
 * 他カテゴリでもHudEditor対象(isHudEditorModule())のモジュール(整地のInfo/BreakTimerや
 * アドオンのHUD要素)はそのカテゴリ名のパネルにまとめて出す(isHidden()の間はパネル自体が出ない)。
 * NotificationのようにDraggableHudでも対象外の物はClickGUI側に残る。
 * ClickGUI側からはHUDカテゴリとHudEditor対象モジュールを除外しており、それらのON/OFF・
 * 詳細設定はすべてこの画面でのみ行う(キーバインド/Drawnはこの画面の対象モジュールには不要なので無い)。
 * ClickGUIと同じく右クリックでモジュール名を展開/折りたたみできる(常時全展開だとかなり縦長に
 * なってしまうため)。展開/収納時のスライド(revealHeight)+フェードアニメーションもClickGUIの
 * buildLayout()と同じアルゴリズムを踏襲している。
 * ワールド/HUDの見た目自体はそのまま(renderBackground()を空実装で上書きしているため暗転しない)
 * 描画され続けるので、実際のHUD要素を直接クリック&ドラッグして動かせる。
 * 各パネル自体もClickGUIのカテゴリー列と同じ要領でタイトルバーをドラッグして移動できる
 * (位置はHudEditorScreen自体がModuleを持たないためClickGUIモジュールに間借りして保存する)。
 */
public class HudEditorScreen extends ModuleSettingsScreen {

    public HudEditorScreen() {
        super(Component.literal("NekoMod HUD Editor"));
    }

    private enum RowType { MODULE, CHECKBOX, SLIDER, CHOICE, TEXT_INPUT, RESET_SETTINGS }

    /**
     * 展開する設定行1つぶんの定義(どのSettingを、何という名前で表示するか)。
     * heightScaleは行そのものの入れ子アニメーション用(ClickGUIScreenと同じ、例えば従属設定の行が
     * 親設定の値に応じて滑らかにドロップダウンして現れる)。通常は1.0。
     */
    private static final class SubRowSpec {
        final RowType type;
        final BoolSetting boolSetting;
        final IntSetting intSetting;
        final EnumSetting<?> enumSetting;
        final StringSetting stringSetting;
        final String label;
        final float heightScale;

        private SubRowSpec(RowType type, BoolSetting boolSetting, IntSetting intSetting, EnumSetting<?> enumSetting,
                            StringSetting stringSetting, String label, float heightScale) {
            this.type = type;
            this.boolSetting = boolSetting;
            this.intSetting = intSetting;
            this.enumSetting = enumSetting;
            this.stringSetting = stringSetting;
            this.label = label;
            this.heightScale = heightScale;
        }

        static SubRowSpec checkbox(BoolSetting s, String label, float heightScale) { return new SubRowSpec(RowType.CHECKBOX, s, null, null, null, label, heightScale); }
        static SubRowSpec slider(IntSetting s, String label, float heightScale) { return new SubRowSpec(RowType.SLIDER, null, s, null, null, label, heightScale); }
        static SubRowSpec choice(EnumSetting<?> s, String label, float heightScale) { return new SubRowSpec(RowType.CHOICE, null, null, s, null, label, heightScale); }
        static SubRowSpec textInput(StringSetting s, String label, float heightScale) { return new SubRowSpec(RowType.TEXT_INPUT, null, null, null, s, label, 2f * heightScale); }
        static SubRowSpec reset() { return new SubRowSpec(RowType.RESET_SETTINGS, null, null, null, null, null, 1f); }
    }

    /** レイアウト計算済みの1行。yはパネル本体(TITLE_HEIGHT抜き)上端からの相対座標。 */
    private static final class Row {
        final RowType type;
        final Module module;
        final BoolSetting boolSetting;
        final IntSetting intSetting;
        final EnumSetting<?> enumSetting;
        final StringSetting stringSetting;
        final String label;
        final int y;
        final int height;
        final float coverage; // 1.0=完全表示。展開/収納アニメーション中の設定行は0.0〜1.0(TEXT_INPUTは最大2.0)

        Row(RowType type, Module module, BoolSetting boolSetting, IntSetting intSetting, EnumSetting<?> enumSetting,
            StringSetting stringSetting, String label, int y, int height, float coverage) {
            this.type = type;
            this.module = module;
            this.boolSetting = boolSetting;
            this.intSetting = intSetting;
            this.enumSetting = enumSetting;
            this.stringSetting = stringSetting;
            this.label = label;
            this.y = y;
            this.height = height;
            this.coverage = coverage;
        }

        boolean isInteractive() { return coverage >= 0.999f; }
    }

    /** HudEditorに出すパネル1つぶん(カテゴリ・位置・行一覧)。 */
    private static final class Panel {
        final ModuleCategory category;
        final int x;
        final int y;
        final List<Row> rows;

        Panel(ModuleCategory category, int x, int y, List<Row> rows) {
            this.category = category;
            this.x = x;
            this.y = y;
            this.rows = rows;
        }
    }

    // タイトルバードラッグ中のパネルのカテゴリ(panelDragとセットで使う)。
    private ModuleCategory draggingPanelCategory = null;

    /**
     * 表示するパネル一覧。先頭は常に従来の「HUD」パネル(HUDカテゴリの全モジュール)。
     * それ以外は、表示中(!isHidden())のHudEditor対象モジュールを持つカテゴリごとに
     * そのカテゴリ名のパネルを1つ出す(整地のInfo/BreakTimer、アドオンのHUD要素など。
     * 追加登録は不要で、isHidden()のモジュールしか無いカテゴリはパネル自体が出ない)。
     */
    private List<Panel> panels() {
        List<Panel> panels = new ArrayList<>();
        List<Module> hud = ModuleManager.INSTANCE.getModules().stream()
                .filter(m -> m.getCategory() == ModuleCategory.HUD && !m.isHidden())
                .sorted(Comparator.comparing(Module::getName, String.CASE_INSENSITIVE_ORDER))
                .collect(Collectors.toList());
        panels.add(new Panel(ModuleCategory.HUD, resolvePanelX(ModuleCategory.HUD, 0),
                resolvePanelY(ModuleCategory.HUD), buildRows(hud)));

        for (ModuleCategory cat : ModuleCategory.values()) {
            if (cat == ModuleCategory.HUD) continue;
            List<Module> mods = ModuleManager.INSTANCE.getModules().stream()
                    .filter(m -> m.getCategory() == cat && m.isHudEditorModule() && !m.isHidden())
                    .sorted(Comparator.comparing(Module::getName, String.CASE_INSENSITIVE_ORDER))
                    .collect(Collectors.toList());
            if (mods.isEmpty()) continue;
            int index = panels.size();
            panels.add(new Panel(cat, resolvePanelX(cat, index), resolvePanelY(cat), buildRows(mods)));
        }
        return panels;
    }

    /**
     * モジュールが展開された時に出す設定行の並び。ClickGUIScreenと同じく、getSettings()を
     * 型ごとに機械的に振り分けるだけで組み立てる(BoolSetting→チェックボックス、
     * 範囲付きIntSetting→スライダー、EnumSetting→CHOICE)。COLOR_HEADER等はHUDカテゴリの
     * モジュールが今のところ使わないためここには無い(必要になったらClickGUIScreenの
     * rowFor()と同じ要領で足す)。
     */
    private List<SubRowSpec> subRowSpecsFor(Module m) {
        List<SubRowSpec> specs = new ArrayList<>();
        for (Setting<?> s : m.getSettings()) {
            // .visible(...)で従属指定された設定は、条件を満たす/満たさなくなった瞬間に
            // 自分自身も滑らかにドロップダウン/収納する(ClickGUIScreenと同じnestedProgress方式)。
            float progress = nestedProgress(s, s.isVisible());
            if (progress <= 0.001f) continue; // 完全に隠れて静止している行はそもそも作らない
            String label = Lang.get("setting." + s.getName(), s.getName());
            if (s instanceof ButtonSetting) continue; // BoolSettingのサブクラス。この画面にはボタン行が無いので、チェックボックス扱いにせず読み飛ばす
            if (s instanceof BoolSetting bs) {
                specs.add(SubRowSpec.checkbox(bs, label, progress));
            } else if (s instanceof IntSetting is && is.hasRange()) {
                specs.add(SubRowSpec.slider(is, label, progress));
            } else if (s instanceof EnumSetting<?> es) {
                String prefix = Lang.get("setting." + s.getName() + "Prefix", Lang.get("modePrefix"));
                specs.add(SubRowSpec.choice(es, prefix, progress));
            } else if (s instanceof StringSetting ss) {
                specs.add(SubRowSpec.textInput(ss, label, progress));
            }
        }
        if (!m.getSettings().isEmpty()) specs.add(SubRowSpec.reset());
        return specs;
    }

    /**
     * HUDカテゴリの各モジュール名の下に、そのモジュール固有の設定行を並べる。
     * ClickGUIScreen#buildLayout()と同じ要領で、展開中のモジュールは設定行をrevealHeightぶんだけ
     * 上から順にスライド+フェードインさせながら挿入する。
     */
    private List<Row> buildRows(List<Module> modules) {
        List<Row> rows = new ArrayList<>();
        int curY = 0;
        for (Module m : modules) {
            rows.add(new Row(RowType.MODULE, m, null, null, null, null, null, curY, ROW_HEIGHT, 1f));
            curY += ROW_HEIGHT;

            float progress = getExpandProgress(m.getName());
            if (progress > 0.001f) {
                // heightScale<1のspec(=.visible()従属の設定が閉じかけ)は、それ自体が折りたたみ
                // アニメーション中なのでスロットの高さも縮む(ClickGUIScreenのbuildLayout()と同じ)。
                List<SubRowSpec> subSpecs = subRowSpecsFor(m);
                int fullHeight = 0;
                for (SubRowSpec spec : subSpecs) fullHeight += Math.round(ROW_HEIGHT * spec.heightScale);
                int revealHeight = Math.round(fullHeight * progress);

                int blockTop = curY;
                int subY = curY;
                for (SubRowSpec spec : subSpecs) {
                    int specHeight = Math.round(ROW_HEIGHT * spec.heightScale);
                    float coverage;
                    if (specHeight <= 0) {
                        coverage = 0f;
                    } else {
                        float raw = (revealHeight - (subY - blockTop)) / (float) specHeight;
                        coverage = Math.max(0f, Math.min(1f, raw)) * spec.heightScale;
                    }
                    rows.add(new Row(spec.type, m, spec.boolSetting, spec.intSetting, spec.enumSetting, spec.stringSetting,
                            spec.label, subY, specHeight, coverage));
                    subY += specHeight;
                }
                curY += revealHeight;
            }
        }
        return rows;
    }

    /** パネル本体の高さ(TITLE_HEIGHT抜き)。アニメーション中に先出しされた行も含めて安定させる。 */
    private int contentHeight(List<Row> rows) {
        int max = 0;
        for (Row row : rows) max = Math.max(max, row.y + row.height);
        return max;
    }

    /**
     * この行が「他のSettingの値に応じて現れ消えする従属行」かどうか(ClickGUIScreenのisNestedReveal()と
     * 同じ考え方)。従属行は親設定と一体のグループとして見せたいので、直前の行との仕切り線を描かない。
     */
    private boolean isNestedReveal(Row row) {
        return switch (row.type) {
            case CHECKBOX -> hasVisibilityDependency(row.boolSetting);
            case SLIDER -> hasVisibilityDependency(row.intSetting);
            case TEXT_INPUT -> hasVisibilityDependency(row.stringSetting);
            case CHOICE -> hasVisibilityDependency(row.enumSetting);
            default -> false;
        };
    }

    /** ドロップダウンの元になっているCHOICE行(スクロール等で消えていればnull)。 */
    private Row dropdownRow(List<Row> rows) {
        if (dropdown.current() == null) return null;
        for (Row row : rows) {
            if (row.type == RowType.CHOICE && row.enumSetting == dropdown.current() && row.isInteractive()) return row;
        }
        return null;
    }

    /**
     * CHOICE行のドロップダウンを、パネル本体の行ループの外(最前面、ツールチップよりは下)で描く。
     */
    private void renderDropdown(GuiGraphicsExtractor context, int mouseX, int mouseY,
                                 int panelX, int panelY, List<Row> rows) {
        if (dropdown.current() == null) return;
        Row row = dropdownRow(rows);
        int rowY = row != null ? panelY + TITLE_HEIGHT + row.y : 0;
        renderDropdown(context, row != null, row != null ? row.enumSetting : null,
                panelX, rowY, mouseX, mouseY, 1.0f);
    }

    /**
     * ドロップダウンが開いている間のクリックを先に処理する。項目を選んだらその値に確定し、
     * 外側をクリックしたら閉じるだけ(いずれの場合もこのクリックは消費する)。
     */
    private boolean handleDropdownClick(int panelX, int panelY, List<Row> rows, double mouseX, double mouseY) {
        Row row = dropdownRow(rows);
        int rowY = row != null ? panelY + TITLE_HEIGHT + row.y : 0;
        return handleDropdownClick(row != null, row != null ? row.enumSetting : null,
                panelX, rowY, mouseX, mouseY);
    }

    // ClickGUIの一番左の列(CLIENTカテゴリ)のデフォルト位置と同じ場所に出す。
    private static final int DEFAULT_PANEL_X = 90;
    private static final int DEFAULT_PANEL_Y = 50;

    /**
     * パネル左上のX座標。AUTOのままなら、HUDパネルはClickGUIの一番左の列と同じ位置、
     * 追加パネルはその右へパネル幅+隙間ずつずらして自動配置する(重ならないように)。
     */
    private int resolvePanelX(ModuleCategory category, int panelIndex) {
        ClickGUI cg = clickGuiModule();
        int saved = cg != null ? cg.getHudPanelX(category).getValue() : ClickGUI.AUTO;
        return saved == ClickGUI.AUTO ? DEFAULT_PANEL_X + panelIndex * (PANEL_WIDTH + 4) : saved;
    }

    /** パネル左上のY座標。AUTOのままならClickGUIの一番左の列と同じ位置に自動配置する。 */
    private int resolvePanelY(ModuleCategory category) {
        ClickGUI cg = clickGuiModule();
        int saved = cg != null ? cg.getHudPanelY(category).getValue() : ClickGUI.AUTO;
        return saved == ClickGUI.AUTO ? DEFAULT_PANEL_Y : saved;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context) {
        // 26.4からはマウス位置はcontext側から取る
        int mouseX = context.mouseX();
        int mouseY = context.mouseY();
        if (panelDrag.isDragging() && draggingPanelCategory != null) {
            ClickGUI cg = clickGuiModule();
            if (cg != null) {
                cg.getHudPanelX(draggingPanelCategory).setValue(panelDrag.x(mouseX));
                cg.getHudPanelY(draggingPanelCategory).setValue(panelDrag.y(mouseY));
            }
        }

        List<Panel> panels = panels();
        Module hoveredModuleForTooltip = null;
        for (Panel panel : panels) {
            Module hovered = renderPanel(context, mouseX, mouseY, panel.category.getName(), panel.x, panel.y, panel.rows);
            if (hovered != null) hoveredModuleForTooltip = hovered;
        }

        // CHOICE行のドロップダウンは、パネル本体のループの外(=最前面)で描く。ツールチップよりは下。
        for (Panel panel : panels) {
            if (dropdownRow(panel.rows) != null) {
                renderDropdown(context, mouseX, mouseY, panel.x, panel.y, panel.rows);
                break;
            }
        }

        renderEscHint(context);
        renderResetButton(context, hudResetLabel(), mouseX, mouseY, 1.0f);

        updateAndRenderModuleTooltip(context, hoveredModuleForTooltip, mouseX, mouseY, 1.0f);

        super.extractRenderState(context);
    }

    /** パネル本体+タイトルバー+行一覧を描画する。ホバー中のモジュール(ツールチップ用、無ければnull)を返す。 */
    private Module renderPanel(GuiGraphicsExtractor context, int mouseX, int mouseY, String title, int panelX, int panelY, List<Row> rows) {
        int panelHeight = TITLE_HEIGHT + contentHeight(rows);

        context.fill(panelX, panelY + TITLE_HEIGHT, panelX + PANEL_WIDTH, panelY + panelHeight,
                withAlpha(RGB_BODY_BG, ALPHA_BODY_BG));

        boolean titleHover = mouseX >= panelX && mouseX <= panelX + PANEL_WIDTH && mouseY >= panelY && mouseY < panelY + TITLE_HEIGHT;
        context.fill(panelX, panelY, panelX + PANEL_WIDTH, panelY + TITLE_HEIGHT,
                withAlpha(RGB_TITLE_BG, ALPHA_TITLE_BG));
        context.fill(panelX, panelY, panelX + PANEL_WIDTH, panelY + TITLE_HEIGHT, withAlpha(themeColor(), ALPHA_TITLE_TINT));
        if (titleHover) {
            context.fill(panelX, panelY, panelX + PANEL_WIDTH, panelY + TITLE_HEIGHT, withAlpha(RGB_HOVER, ALPHA_HOVER));
        }
        renderPanelOutline(context, panelX, panelY, PANEL_WIDTH, panelHeight, 1.0f);

        int titleX = panelX + (PANEL_WIDTH - Fonts.gui().width(this.font, title)) / 2;
        Fonts.gui().drawText(context, this.font, title, titleX, panelY + 4, withAlpha(themeColor(), 1.0f));

        Module hoveredModuleForTooltip = null;
        ClickGUI cgForTooltip = clickGuiModule();

        for (Row row : rows) {
            int rowY = panelY + TITLE_HEIGHT + row.y;

            if (!isNestedReveal(row)) {
                renderSeparator(context, panelX, rowY, PANEL_WIDTH, 1.0f);
            }

            if (row.type == RowType.MODULE && row.module.isEnabled()) {
                context.fill(panelX, rowY, panelX + PANEL_WIDTH, rowY + row.height, withAlpha(themeColor(), ALPHA_MODULE_ENABLED_TINT));
            }

            boolean hover = row.isInteractive()
                    && mouseX >= panelX && mouseX <= panelX + PANEL_WIDTH && mouseY >= rowY && mouseY < rowY + row.height;
            if (hover) {
                context.fill(panelX, rowY, panelX + PANEL_WIDTH, rowY + row.height, withAlpha(RGB_HOVER, ALPHA_HOVER * row.coverage));
            }
            if (hover && row.type == RowType.MODULE && cgForTooltip != null && cgForTooltip.description.getValue()) {
                hoveredModuleForTooltip = row.module;
            }

            switch (row.type) {
                case MODULE: {
                    renderModuleRow(context, row.module, panelX, rowY, 1.0f);
                    break;
                }
                case CHECKBOX: {
                    renderCheckboxRow(context, row.boolSetting, row.label, panelX, rowY, row.coverage, 1.0f);
                    break;
                }
                case SLIDER: {
                    renderSlider(context, panelX, rowY, row.intSetting, row.label, null, 1.0f, row.coverage);
                    break;
                }
                case CHOICE: {
                    renderChoiceRow(context, row.enumSetting, row.label, panelX, rowY, row.coverage, 1.0f);
                    break;
                }
                case TEXT_INPUT: {
                    renderTextInputRow(context, row.stringSetting, row.label, panelX, rowY, row.coverage, 1.0f);
                    break;
                }
                case RESET_SETTINGS: {
                    renderResetSettingsRow(context, panelX, rowY, row.coverage, 1.0f);
                    break;
                }
            }
        }
        return hoveredModuleForTooltip;
    }

    /** 画面上部固定で「ESCで戻る」ヒントを出す。パネルの位置には依存しない。 */
    private void renderEscHint(GuiGraphicsExtractor context) {
        String hint = Lang.get("hudEditorEscHint");
        int x = (this.width - Fonts.gui().width(this.font,hint)) / 2;
        Fonts.gui().drawText(context, this.font,hint, x, 6, withAlpha(RGB_GRAY, 1.0f));
    }

    private String hudResetLabel() { return Lang.get("hudReset"); }

    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean doubleClick) {
        double mouseX = click.x();
        double mouseY = click.y();
        int button = click.button();
        List<Panel> panels = panels();

        if (editingTextSetting != null) commitTextEdit();

        // ドロップダウンが開いている間は、それが最前面にあるので他の当たり判定より先に処理する
        // (ClickGUIScreenと同じ)。ドロップダウンの元行があるパネルで判定する。
        if (dropdown.isOpen()) {
            for (Panel panel : panels) {
                if (dropdownRow(panel.rows) != null
                        && handleDropdownClick(panel.x, panel.y, panel.rows, mouseX, mouseY)) {
                    return true;
                }
            }
        }

        if (button == InputConstants.MOUSE_BUTTON_LEFT) {
            if (isResetButtonHovered(mouseX, mouseY, hudResetLabel())) {
                HudDragManager.INSTANCE.resetAll();
                return true;
            }

            // 後ろのパネル(手前に描かれる方)から当たり判定する。
            for (int i = panels.size() - 1; i >= 0; i--) {
                Panel panel = panels.get(i);
                if (mouseX >= panel.x && mouseX <= panel.x + PANEL_WIDTH
                        && mouseY >= panel.y && mouseY < panel.y + TITLE_HEIGHT) {
                    draggingPanelCategory = panel.category;
                    panelDrag.start(mouseX, mouseY, panel.x, panel.y);
                    return true;
                }
            }

            for (int i = panels.size() - 1; i >= 0; i--) {
                Panel panel = panels.get(i);
                if (handleRowLeftClick(mouseX, mouseY, panel.x, panel.y, panel.rows)) return true;
            }

            if (HudDragManager.INSTANCE.tryStartDrag(mouseX, mouseY)) {
                return true;
            }
        } else if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
            for (int i = panels.size() - 1; i >= 0; i--) {
                Panel panel = panels.get(i);
                if (handleRowRightClick(mouseX, mouseY, panel.x, panel.y, panel.rows)) return true;
            }
        }

        return super.mouseClicked(click, doubleClick);
    }

    /** 左クリックの行判定+アクション実行。パネル範囲外や行が無ければfalse。 */
    private boolean handleRowLeftClick(double mouseX, double mouseY, int panelX, int panelY, List<Row> rows) {
        if (mouseX < panelX || mouseX > panelX + PANEL_WIDTH) return false;
        for (Row row : rows) {
            int rowY = panelY + TITLE_HEIGHT + row.y;
            if (mouseY >= rowY && mouseY < rowY + row.height) {
                if (row.type != RowType.MODULE && !row.isInteractive()) return true; // アニメーション中はクリック無効
                switch (row.type) {
                    case MODULE: {
                        Module m = row.module;
                        // HUDモジュールはHudEditor画面上で見た目がすぐ変わるので、
                        // ClickGUIの一覧トグルと違ってON/OFF通知は出さない。
                        m.toggle();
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
                        draggingSliderX = panelX;
                        updateSliderValue(draggingSlider, panelX, mouseX);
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
                    case RESET_SETTINGS: {
                        resetModuleSettings(row.module);
                        ConfigManager.save();
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** 右クリック: MODULE行なら展開/折りたたみ、CHOICE行ならドロップダウンを開く。 */
    private boolean handleRowRightClick(double mouseX, double mouseY, int panelX, int panelY, List<Row> rows) {
        if (mouseX < panelX || mouseX > panelX + PANEL_WIDTH) return false;
        for (Row row : rows) {
            int rowY = panelY + TITLE_HEIGHT + row.y;
            if (row.type == RowType.MODULE && mouseY >= rowY && mouseY < rowY + ROW_HEIGHT) {
                toggleModuleExpanded(row.module.getName());
                return true;
            }
            // 右クリックで選択肢一覧のドロップダウンを開く(ClickGUIScreenと同じ、左クリックは引き続き次の値へ進む)。
            if (row.type == RowType.CHOICE && row.isInteractive() && mouseY >= rowY && mouseY < rowY + ROW_HEIGHT) {
                dropdown.toggle(row.enumSetting);
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent click, double deltaX, double deltaY) {
        double mouseX = click.x();
        double mouseY = click.y();
        int button = click.button();
        if (button == InputConstants.MOUSE_BUTTON_LEFT && panelDrag.isDragging()) {
            return true; // 実際の位置更新はrender()側で毎フレーム行う(ClickGUIのカテゴリー列と同じ方式)
        }
        if (button == InputConstants.MOUSE_BUTTON_LEFT && draggingSlider != null) {
            updateSliderValue(draggingSlider, draggingSliderX, mouseX);
            return true;
        }
        if (HudDragManager.INSTANCE.isDragging()) {
            HudDragManager.INSTANCE.updateDrag(mouseX, mouseY);
            return true;
        }
        return super.mouseDragged(click, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent click) {
        int button = click.button();
        if (button == InputConstants.MOUSE_BUTTON_LEFT && panelDrag.isDragging()) {
            ConfigManager.save();
            panelDrag.stop();
            draggingPanelCategory = null;
        }
        if (button == InputConstants.MOUSE_BUTTON_LEFT && draggingSlider != null) {
            ConfigManager.save();
            draggingSlider = null;
        }
        if (HudDragManager.INSTANCE.isDragging()) {
            HudDragManager.INSTANCE.stopDrag();
        }
        return super.mouseReleased(click);
    }

    @Override
    public boolean keyPressed(KeyEvent input) {
        int keyCode = input.key();

        if (handleTextEditKey(input)) return true;

        if (keyCode == InputConstants.KEY_ESCAPE) {
            this.minecraft.gui.setScreen(new ClickGUIScreen());
            return true;
        }
        return super.keyPressed(input);
    }

    // 1.21.11では render() を呼ぶ前に renderWithTooltip() が自動で renderBackground()
    // (ぼかし+暗転)を呼ぶようになった(1.18.2では明示的に呼ばない限り発生しなかった)。
    // HudEditorはゲーム画面に重ねて出す想定なので、この自動背景描画を無効化する。
    @Override
    public void extractBackground(GuiGraphicsExtractor context) {
    }
}
