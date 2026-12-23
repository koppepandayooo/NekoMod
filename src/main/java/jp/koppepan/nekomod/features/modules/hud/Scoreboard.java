package jp.koppepan.nekomod.features.modules.hud;

import jp.koppepan.nekomod.features.gui.HudEditorScreen;
import jp.koppepan.nekomod.features.modules.DraggableHud;
import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.ModuleCategory;
import jp.koppepan.nekomod.features.setting.BoolSetting;
import jp.koppepan.nekomod.features.setting.IntSetting;
import jp.koppepan.nekomod.features.setting.Setting;
import jp.koppepan.nekomod.manager.ModuleManager;
import jp.koppepan.nekomod.util.DrawContext;
import jp.koppepan.nekomod.util.Fonts;
import jp.koppepan.nekomod.util.Theme;
import net.minecraft.scoreboard.ScoreboardObjective;
import net.minecraft.scoreboard.ScoreboardPlayerScore;
import net.minecraft.scoreboard.Team;
import net.minecraft.text.LiteralText;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 自前のサイドバースコアボード表示(KoppeMod版を移植)。バニラ側の描画は
 * ScoreboardHudMixinがこのモジュール有効時に止め、こちらが直接読んで描く。
 * 名前はTextのまま描く(チームprefix/suffixや色コードを正しく出すため)。
 */
public class Scoreboard extends Module implements DraggableHud {

    private static final int MAX_ROWS = 15;
    private static final int LINE_HEIGHT = 10;
    private static final int PADDING = 3;
    private static final int TEXT_Y_NUDGE = 1;
    private static final int BG_COLOR = 0xCC222222;
    private static final int TITLE_BG_COLOR = 0xCC000000;
    private static final int AUTO = Integer.MIN_VALUE;
    private static final int GAP = 2;

    private record PreviewRow(Text name, Text score) {}

    private static final Text PREVIEW_TITLE = new LiteralText("NekoMod")
            .formatted(Formatting.AQUA, Formatting.BOLD);
    private static final List<PreviewRow> PREVIEW_ROWS = List.of(
            new PreviewRow(new LiteralText("Player: ").append(
                    new LiteralText("Koppepan").formatted(Formatting.AQUA)),
                    new LiteralText("15").formatted(Formatting.YELLOW)),
            new PreviewRow(new LiteralText("Online").formatted(Formatting.GREEN),
                    new LiteralText("24").formatted(Formatting.WHITE)),
            new PreviewRow(new LiteralText("Kills").formatted(Formatting.RED),
                    new LiteralText("7").formatted(Formatting.WHITE))
    );

    public final BoolSetting arrayListFollow = new BoolSetting("arrayListFollow", true);
    public final BoolSetting outline = new BoolSetting("outline", false);
    public final IntSetting hudX = new IntSetting("hudX", AUTO);
    public final IntSetting hudY = new IntSetting("hudY", AUTO);

    public Scoreboard() {
        super("Scoreboard", "Custom sidebar scoreboard with movable placement.", ModuleCategory.HUD);
    }

    private ScoreboardObjective displayObjective() {
        if (mc.world == null || mc.player == null) return null;
        net.minecraft.scoreboard.Scoreboard scoreboard = mc.world.getScoreboard();
        ScoreboardObjective teamObjective = null;
        Team team = scoreboard.getPlayerTeam(mc.player.getGameProfile().getName());
        if (team != null) {
            // チーム色ごとのサイドバースロットは 3 + 色インデックス(バニラInGameHudと同じ)。
            int colorIndex = team.getColor().getColorIndex();
            if (colorIndex >= 0) teamObjective = scoreboard.getObjectiveForSlot(3 + colorIndex);
        }
        // スロット1が通常のサイドバー。
        return teamObjective != null ? teamObjective : scoreboard.getObjectiveForSlot(1);
    }

    private boolean isHudEditorPreview() {
        return mc.currentScreen instanceof HudEditorScreen && displayObjective() == null;
    }

    private List<ScoreboardPlayerScore> entries(ScoreboardObjective objective) {
        List<ScoreboardPlayerScore> list = new ArrayList<>();
        for (ScoreboardPlayerScore entry : objective.getScoreboard().getAllPlayerScores(objective)) {
            // 1.18.2では非表示エントリは名前が"#"で始まる慣習(バニラもこれで除外する)。
            String name = entry.getPlayerName();
            if (name != null && !name.startsWith("#")) list.add(entry);
        }
        list.sort(Comparator.comparingInt(ScoreboardPlayerScore::getScore).reversed()
                .thenComparing(ScoreboardPlayerScore::getPlayerName, String.CASE_INSENSITIVE_ORDER));
        if (list.size() > MAX_ROWS) list = list.subList(0, MAX_ROWS);
        return list;
    }

    private Text displayName(ScoreboardObjective objective, ScoreboardPlayerScore entry) {
        Team team = objective.getScoreboard().getPlayerTeam(entry.getPlayerName());
        MutableText name = new LiteralText(entry.getPlayerName());
        return team != null ? Team.decorateName(team, name) : name;
    }

    private Text scoreText(ScoreboardObjective objective, ScoreboardPlayerScore entry) {
        // 1.18.2に数値フォーマットは無く、バニラのサイドバーは赤字固定。
        return new LiteralText(String.valueOf(entry.getScore())).formatted(Formatting.RED);
    }

    private int textWidth(Text text) {
        return Fonts.hud().width(mc.textRenderer, text);
    }

    private void drawText(DrawContext context, Text text, int x, int y, int color) {
        Fonts.hud().drawText(context, mc.textRenderer, text, x, y, color);
    }

    private ArrayListHud arrayList() {
        Module m = ModuleManager.INSTANCE.getModuleByName("ArrayList");
        return m instanceof ArrayListHud hud && m.isEnabled() ? hud : null;
    }

    private int resolveX(int screenWidth, int screenHeight) {
        if (arrayListFollow.getValue()) {
            ArrayListHud hud = arrayList();
            if (hud != null) return hud.getHudX(screenWidth, screenHeight) + hud.getHudWidth() - getHudWidth();
            return screenWidth - getHudWidth() - 2;
        }
        return hudX.getValue() != AUTO ? hudX.getValue() : screenWidth - getHudWidth() - 1;
    }

    private int resolveY(int screenWidth, int screenHeight) {
        if (arrayListFollow.getValue()) {
            ArrayListHud hud = arrayList();
            if (hud != null) return hud.getHudY(screenWidth, screenHeight) + hud.getHudHeight() + GAP;
            return 2;
        }
        if (hudY.getValue() != AUTO) return hudY.getValue();
        ScoreboardObjective objective = displayObjective();
        int rows = objective == null ? (isHudEditorPreview() ? PREVIEW_ROWS.size() : 0)
                : entries(objective).size();
        int bodyHeight = rows * LINE_HEIGHT;
        int bottom = screenHeight / 2 + bodyHeight / 3;
        return bottom - bodyHeight - LINE_HEIGHT;
    }

    @Override
    public int getHudLayer() { return -1; }

    @Override
    public void onRenderHUD(DrawContext context, int screenWidth, int screenHeight) {
        ScoreboardObjective objective = displayObjective();
        if (objective == null) {
            if (isHudEditorPreview()) renderPreview(context, screenWidth, screenHeight);
            return;
        }
        List<ScoreboardPlayerScore> entries = entries(objective);
        Text title = objective.getDisplayName();
        int width = boxWidth(objective, title, entries);
        int height = LINE_HEIGHT * (1 + entries.size());
        int x = resolveX(screenWidth, screenHeight);
        int y = resolveY(screenWidth, screenHeight);

        context.fill(x, y, x + width, y + LINE_HEIGHT, TITLE_BG_COLOR);
        context.fill(x, y + LINE_HEIGHT, x + width, y + height, BG_COLOR);
        if (outline.getValue()) renderOutline(context, x, y, width, height);
        drawText(context, title, x + (width - textWidth(title)) / 2, y + TEXT_Y_NUDGE, Theme.rgbOpaque());

        int rowY = y + LINE_HEIGHT;
        for (ScoreboardPlayerScore entry : entries) {
            Text name = displayName(objective, entry);
            Text score = scoreText(objective, entry);
            drawText(context, name, x + PADDING, rowY + TEXT_Y_NUDGE, 0xFFFFFFFF);
            drawText(context, score, x + width - PADDING - textWidth(score), rowY + TEXT_Y_NUDGE, 0xFFFFFFFF);
            rowY += LINE_HEIGHT;
        }
    }

    private void renderPreview(DrawContext context, int screenWidth, int screenHeight) {
        int width = previewBoxWidth();
        int height = LINE_HEIGHT * (1 + PREVIEW_ROWS.size());
        int x = resolveX(screenWidth, screenHeight);
        int y = resolveY(screenWidth, screenHeight);

        context.fill(x, y, x + width, y + LINE_HEIGHT, TITLE_BG_COLOR);
        context.fill(x, y + LINE_HEIGHT, x + width, y + height, BG_COLOR);
        if (outline.getValue()) renderOutline(context, x, y, width, height);
        drawText(context, PREVIEW_TITLE, x + (width - textWidth(PREVIEW_TITLE)) / 2,
                y + TEXT_Y_NUDGE, Theme.rgbOpaque());

        int rowY = y + LINE_HEIGHT;
        for (PreviewRow row : PREVIEW_ROWS) {
            drawText(context, row.name(), x + PADDING, rowY + TEXT_Y_NUDGE, 0xFFFFFFFF);
            if (textWidth(row.score()) > 0) {
                drawText(context, row.score(), x + width - PADDING - textWidth(row.score()),
                        rowY + TEXT_Y_NUDGE, 0xFFFFFFFF);
            }
            rowY += LINE_HEIGHT;
        }
    }

    private int previewBoxWidth() {
        int width = textWidth(PREVIEW_TITLE) + PADDING * 2;
        int spacerWidth = textWidth(new LiteralText(": "));
        for (PreviewRow row : PREVIEW_ROWS) {
            int scoreWidth = textWidth(row.score());
            int rowWidth = textWidth(row.name()) + (scoreWidth > 0 ? spacerWidth + scoreWidth : 0);
            width = Math.max(width, rowWidth + PADDING * 2);
        }
        return width;
    }

    private int boxWidth(ScoreboardObjective objective, Text title, List<ScoreboardPlayerScore> entries) {
        int width = textWidth(title) + PADDING * 2;
        int spacerWidth = textWidth(new LiteralText(": "));
        for (ScoreboardPlayerScore entry : entries) {
            int scoreWidth = textWidth(scoreText(objective, entry));
            int rowWidth = textWidth(displayName(objective, entry))
                    + (scoreWidth > 0 ? spacerWidth + scoreWidth : 0);
            width = Math.max(width, rowWidth + PADDING * 2);
        }
        return width;
    }

    private void renderOutline(DrawContext context, int px, int py, int pw, int ph) {
        int color = (0x99 << 24) | (Theme.rgb() & 0xFFFFFF);
        context.fill(px - 1, py - 1, px + pw + 1, py, color);
        context.fill(px - 1, py + ph, px + pw + 1, py + ph + 1, color);
        context.fill(px - 1, py, px, py + ph, color);
        context.fill(px + pw, py, px + pw + 1, py + ph, color);
    }

    @Override
    public int getHudWidth() {
        ScoreboardObjective objective = displayObjective();
        if (objective == null) return isHudEditorPreview()
                ? previewBoxWidth() : Fonts.hud().width(mc.textRenderer, "Scoreboard") + PADDING * 2;
        return boxWidth(objective, objective.getDisplayName(), entries(objective));
    }

    @Override
    public int getHudHeight() {
        ScoreboardObjective objective = displayObjective();
        if (objective == null) return isHudEditorPreview()
                ? LINE_HEIGHT * (1 + PREVIEW_ROWS.size()) : LINE_HEIGHT;
        return LINE_HEIGHT * (1 + entries(objective).size());
    }

    @Override
    public boolean isHudDraggable() { return !arrayListFollow.getValue(); }

    @Override
    public int getHudX(int screenWidth, int screenHeight) { return resolveX(screenWidth, screenHeight); }

    @Override
    public int getHudY(int screenWidth, int screenHeight) { return resolveY(screenWidth, screenHeight); }

    @Override
    public void setHudPos(int x, int y) {
        if (arrayListFollow.getValue()) return;
        hudX.setValue(x);
        hudY.setValue(y);
    }

    @Override
    public void resetHudPos() {
        hudX.resetToDefault();
        hudY.resetToDefault();
    }

    @Override
    protected List<Setting<?>> createSettings() {
        return List.of(arrayListFollow, outline, hudX, hudY);
    }
}
