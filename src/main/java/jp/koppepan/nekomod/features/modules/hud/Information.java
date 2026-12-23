package jp.koppepan.nekomod.features.modules.hud;

import jp.koppepan.nekomod.features.gui.HudEditorScreen;
import jp.koppepan.nekomod.features.modules.DraggableHud;
import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.ModuleCategory;
import jp.koppepan.nekomod.features.setting.BoolSetting;
import jp.koppepan.nekomod.features.setting.IntSetting;
import jp.koppepan.nekomod.features.setting.Setting;
import jp.koppepan.nekomod.util.Fonts;
import jp.koppepan.nekomod.util.Theme;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.Hud;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.world.effect.MobEffectInstance;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * FPS・Ping・座標・IP・ポーション効果をまとめて表示する(KoppeModのInformationを参考)。
 * デフォルトは画面右下に右揃え。HudEditorでドラッグするとその位置に固定される。
 */
public class Information extends Module implements DraggableHud {

    private static final int AUTO = Integer.MIN_VALUE;
    private static final int LINE_HEIGHT = 11;
    private static final int MARGIN = 0;
    private static final int COLOR_WHITE = 0xFFFFFFFF;

    public final BoolSetting fps = new BoolSetting("fps", true);
    public final BoolSetting ping = new BoolSetting("ping", true);
    public final BoolSetting coordinates = new BoolSetting("coordinates", true);
    public final BoolSetting ip = new BoolSetting("ip", false);
    public final BoolSetting potionEffects = new BoolSetting("potionEffects", true);
    public final IntSetting hudX = new IntSetting("hudX", AUTO);
    public final IntSetting hudY = new IntSetting("hudY", AUTO);

    public Information() {
        super("Information", "Shows FPS, ping, coordinates and potion effects.", ModuleCategory.HUD);
    }

    private record Segment(String text, int color) {}
    private record Line(List<Segment> segments, Holder<MobEffect> effect) {
        Line(List<Segment> segments) { this(segments, null); }
    }
    private static final int ICON_SIZE = 9;
    private static final int ICON_GAP = 2;

    private List<Line> lines() {
        List<Line> lines = new ArrayList<>();
        int label = Theme.rgbOpaque();
        if (fps.getValue()) {
            lines.add(new Line(List.of(new Segment("FPS ", label), new Segment(String.valueOf(mc.getFps()), COLOR_WHITE))));
        }
        if (ping.getValue()) {
            int p = pingMs();
            lines.add(new Line(List.of(new Segment("Ping ", label),
                    new Segment((p >= 0 ? p : "?") + "ms", COLOR_WHITE))));
        }
        if (coordinates.getValue() && mc.player != null) {
            lines.add(new Line(List.of(new Segment("XYZ ", label),
                    new Segment(String.format(Locale.ROOT, "%.1f / %.1f / %.1f",
                            mc.player.getX(), mc.player.getY(), mc.player.getZ()), COLOR_WHITE))));
        }
        if (ip.getValue()) {
            lines.add(new Line(List.of(new Segment("IP ", label), new Segment(ipText(), COLOR_WHITE))));
        }
        if (potionEffects.getValue() && mc.player != null) {
            for (MobEffectInstance effect : mc.player.getActiveEffects()) {
                lines.add(new Line(effectSegments(effect), effect.getEffect()));
            }
            // HudEditorでは効果が無くてもサンプル行を出して、位置が分かるようにする
            if (mc.player.getActiveEffects().isEmpty() && mc.gui.screen() instanceof HudEditorScreen) {
                lines.add(new Line(List.of(new Segment("Speed ", 0xFF7CAFC6), new Segment("01:00", COLOR_WHITE)), MobEffects.SPEED));
            }
        }
        return lines;
    }

    private List<Segment> effectSegments(MobEffectInstance effect) {
        String name = effect.getEffect().value().getDisplayName().getString();
        int amplifier = effect.getAmplifier();
        String amplifierText = amplifier > 0 ? " " + (amplifier + 1) : "";
        int ticks = effect.getDuration();
        String duration = (ticks < 0 || ticks > 32000) ? "∞"
                : String.format(Locale.ROOT, "%02d:%02d", ticks / 1200, (ticks / 20) % 60);
        int nameColor = effect.getEffect().value().getColor() | 0xFF000000;
        return List.of(new Segment(name + amplifierText + " ", nameColor), new Segment(duration, COLOR_WHITE));
    }

    private int pingMs() {
        if (mc.player == null || mc.getConnection() == null) return -1;
        PlayerInfo info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
        return info == null ? -1 : info.getLatency();
    }

    private String ipText() {
        ServerData server = mc.getCurrentServer();
        return (server != null && server.ip != null) ? server.ip : "SinglePlayer";
    }

    private int lineWidth(Line line) {
        int width = line.effect() != null ? ICON_SIZE + ICON_GAP : 0;
        for (Segment s : line.segments()) width += Fonts.hud().width(mc.font, s.text());
        return width;
    }

    private int contentWidth(List<Line> lines) {
        int width = 0;
        for (Line line : lines) width = Math.max(width, lineWidth(line));
        return width;
    }

    @Override
    public void onRenderHUD(GuiGraphicsExtractor context, int screenWidth, int screenHeight) {
        List<Line> lines = lines();
        int width = contentWidth(lines);
        int x = hudX.getValue() == AUTO ? screenWidth - width - MARGIN : hudX.getValue();
        int y = hudY.getValue() == AUTO ? screenHeight - lines.size() * LINE_HEIGHT - MARGIN : hudY.getValue();
        for (Line line : lines) {
            int cx = x + (width - lineWidth(line));
            if (line.effect() != null) {
                Identifier icon = Hud.getMobEffectSprite(line.effect());
                context.blitSprite(GuiPipeline.TEXTURED, icon, cx, y, ICON_SIZE, ICON_SIZE);
                cx += ICON_SIZE + ICON_GAP;
            }
            for (Segment s : line.segments()) {
                Fonts.hud().drawText(context, mc.font, s.text(), cx, y, s.color());
                cx += Fonts.hud().width(mc.font, s.text());
            }
            y += LINE_HEIGHT;
        }
    }

    @Override
    public int getHudX(int screenWidth, int screenHeight) {
        return hudX.getValue() == AUTO ? screenWidth - getHudWidth() - MARGIN : hudX.getValue();
    }

    @Override
    public int getHudY(int screenWidth, int screenHeight) {
        return hudY.getValue() == AUTO ? screenHeight - getHudHeight() - MARGIN : hudY.getValue();
    }

    @Override
    public int getHudWidth() { return Math.max(contentWidth(lines()), 10); }

    @Override
    public int getHudHeight() { return Math.max(lines().size(), 1) * LINE_HEIGHT; }

    @Override
    public void setHudPos(int x, int y) {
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
        return List.of(fps, ping, coordinates, ip, potionEffects, hudX, hudY);
    }
}
