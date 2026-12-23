package jp.koppepan.nekomod.features.modules.hud;

import jp.koppepan.nekomod.features.gui.HudEditorScreen;
import jp.koppepan.nekomod.features.modules.DraggableHud;
import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.ModuleCategory;
import jp.koppepan.nekomod.features.setting.BoolSetting;
import jp.koppepan.nekomod.features.setting.IntSetting;
import jp.koppepan.nekomod.features.setting.Setting;
import jp.koppepan.nekomod.manager.ModuleManager;
import jp.koppepan.nekomod.util.Fonts;
import jp.koppepan.nekomod.util.Theme;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.numbers.NumberFormat;
import net.minecraft.network.chat.numbers.StyledFormat;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.TeamColor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * 自前のサイドバースコアボード表示(KoppeMod版を移植)。バニラ側の描画は
 * ScoreboardHudMixinがこのモジュール有効時に止め、こちらが直接読んで描く。
 * 名前はComponentのまま描く(チームprefix/suffixや色コードを正しく出すため)。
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

    private record PreviewRow(Component name, Component score) {}

    private static final Component PREVIEW_TITLE = Component.literal("NekoMod")
            .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD);
    private static final List<PreviewRow> PREVIEW_ROWS = List.of(
            new PreviewRow(Component.literal("Player: ").append(
                    Component.literal("Koppepan").withStyle(ChatFormatting.AQUA)),
                    Component.literal("15").withStyle(ChatFormatting.YELLOW)),
            new PreviewRow(Component.literal("Online").withStyle(ChatFormatting.GREEN),
                    Component.literal("24").withStyle(ChatFormatting.WHITE)),
            new PreviewRow(Component.literal("Kills").withStyle(ChatFormatting.RED),
                    Component.literal("7").withStyle(ChatFormatting.WHITE))
    );

    public final BoolSetting arrayListFollow = new BoolSetting("arrayListFollow", true);
    public final BoolSetting outline = new BoolSetting("outline", false);
    public final IntSetting hudX = new IntSetting("hudX", AUTO);
    public final IntSetting hudY = new IntSetting("hudY", AUTO);

    public Scoreboard() {
        super("Scoreboard", "Custom sidebar scoreboard with movable placement.", ModuleCategory.HUD);
    }

    private Objective displayObjective() {
        if (mc.level == null || mc.player == null) return null;
        net.minecraft.world.scores.Scoreboard scoreboard = mc.level.getScoreboard();
        Objective teamObjective = null;
        PlayerTeam team = scoreboard.getPlayersTeam(mc.player.getScoreboardName());
        if (team != null) {
            Optional<TeamColor> color = team.getColor();
            if (color.isPresent()) teamObjective = scoreboard.getDisplayObjective(color.get().displaySlot());
        }
        return teamObjective != null ? teamObjective : scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
    }

    private boolean isHudEditorPreview() {
        return mc.gui.screen() instanceof HudEditorScreen && displayObjective() == null;
    }

    private List<PlayerScoreEntry> entries(Objective objective) {
        List<PlayerScoreEntry> list = new ArrayList<>();
        for (PlayerScoreEntry entry : objective.getScoreboard().listPlayerScores(objective)) {
            if (!entry.isHidden()) list.add(entry);
        }
        list.sort(Comparator.comparingInt(PlayerScoreEntry::value).reversed()
                .thenComparing(PlayerScoreEntry::owner, String.CASE_INSENSITIVE_ORDER));
        if (list.size() > MAX_ROWS) list = list.subList(0, MAX_ROWS);
        return list;
    }

    private Component displayName(Objective objective, PlayerScoreEntry entry) {
        PlayerTeam team = objective.getScoreboard().getPlayersTeam(entry.owner());
        Component name = entry.ownerName();
        return team != null ? PlayerTeam.formatNameForTeam(team, name) : name;
    }

    private Component scoreText(Objective objective, PlayerScoreEntry entry) {
        NumberFormat format = objective.numberFormatOrDefault(StyledFormat.SIDEBAR_DEFAULT);
        return entry.formatValue(format);
    }

    private int textWidth(Component component) {
        return Fonts.hud().width(mc.font, component);
    }

    private void drawText(GuiGraphicsExtractor context, Component component, int x, int y, int color) {
        Fonts.hud().drawText(context, mc.font, component, x, y, color);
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
        Objective objective = displayObjective();
        int rows = objective == null ? (isHudEditorPreview() ? PREVIEW_ROWS.size() : 0)
                : entries(objective).size();
        int bodyHeight = rows * LINE_HEIGHT;
        int bottom = screenHeight / 2 + bodyHeight / 3;
        return bottom - bodyHeight - LINE_HEIGHT;
    }

    @Override
    public int getHudLayer() { return -1; }

    @Override
    public void onRenderHUD(GuiGraphicsExtractor context, int screenWidth, int screenHeight) {
        Objective objective = displayObjective();
        if (objective == null) {
            if (isHudEditorPreview()) renderPreview(context, screenWidth, screenHeight);
            return;
        }
        List<PlayerScoreEntry> entries = entries(objective);
        Component title = objective.getDisplayName();
        int width = boxWidth(objective, title, entries);
        int height = LINE_HEIGHT * (1 + entries.size());
        int x = resolveX(screenWidth, screenHeight);
        int y = resolveY(screenWidth, screenHeight);

        context.fill(x, y, x + width, y + LINE_HEIGHT, TITLE_BG_COLOR);
        context.fill(x, y + LINE_HEIGHT, x + width, y + height, BG_COLOR);
        if (outline.getValue()) renderOutline(context, x, y, width, height);
        drawText(context, title, x + (width - textWidth(title)) / 2, y + TEXT_Y_NUDGE, Theme.rgbOpaque());

        int rowY = y + LINE_HEIGHT;
        for (PlayerScoreEntry entry : entries) {
            Component name = displayName(objective, entry);
            Component score = scoreText(objective, entry);
            drawText(context, name, x + PADDING, rowY + TEXT_Y_NUDGE, 0xFFFFFFFF);
            drawText(context, score, x + width - PADDING - textWidth(score), rowY + TEXT_Y_NUDGE, 0xFFFFFFFF);
            rowY += LINE_HEIGHT;
        }
    }

    private void renderPreview(GuiGraphicsExtractor context, int screenWidth, int screenHeight) {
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
        int spacerWidth = textWidth(Component.literal(": "));
        for (PreviewRow row : PREVIEW_ROWS) {
            int scoreWidth = textWidth(row.score());
            int rowWidth = textWidth(row.name()) + (scoreWidth > 0 ? spacerWidth + scoreWidth : 0);
            width = Math.max(width, rowWidth + PADDING * 2);
        }
        return width;
    }

    private int boxWidth(Objective objective, Component title, List<PlayerScoreEntry> entries) {
        int width = textWidth(title) + PADDING * 2;
        int spacerWidth = textWidth(Component.literal(": "));
        for (PlayerScoreEntry entry : entries) {
            int scoreWidth = textWidth(scoreText(objective, entry));
            int rowWidth = textWidth(displayName(objective, entry))
                    + (scoreWidth > 0 ? spacerWidth + scoreWidth : 0);
            width = Math.max(width, rowWidth + PADDING * 2);
        }
        return width;
    }

    private void renderOutline(GuiGraphicsExtractor context, int px, int py, int pw, int ph) {
        int color = (0x99 << 24) | (Theme.rgb() & 0xFFFFFF);
        context.fill(px - 1, py - 1, px + pw + 1, py, color);
        context.fill(px - 1, py + ph, px + pw + 1, py + ph + 1, color);
        context.fill(px - 1, py, px, py + ph, color);
        context.fill(px + pw, py, px + pw + 1, py + ph, color);
    }

    @Override
    public int getHudWidth() {
        Objective objective = displayObjective();
        if (objective == null) return isHudEditorPreview()
                ? previewBoxWidth() : Fonts.hud().width(mc.font, "Scoreboard") + PADDING * 2;
        return boxWidth(objective, objective.getDisplayName(), entries(objective));
    }

    @Override
    public int getHudHeight() {
        Objective objective = displayObjective();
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
