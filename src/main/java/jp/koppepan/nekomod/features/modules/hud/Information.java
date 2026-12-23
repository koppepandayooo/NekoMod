package jp.koppepan.nekomod.features.modules.hud;

import com.mojang.blaze3d.systems.RenderSystem;

import jp.koppepan.nekomod.features.gui.HudEditorScreen;
import jp.koppepan.nekomod.features.modules.DraggableHud;
import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.ModuleCategory;
import jp.koppepan.nekomod.features.setting.BoolSetting;
import jp.koppepan.nekomod.features.setting.IntSetting;
import jp.koppepan.nekomod.features.setting.Setting;
import jp.koppepan.nekomod.util.DrawContext;
import jp.koppepan.nekomod.util.Fonts;
import jp.koppepan.nekomod.util.Theme;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.texture.Sprite;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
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
    private record Line(List<Segment> segments, StatusEffect effect) {
        Line(List<Segment> segments) { this(segments, null); }
    }
    private static final int ICON_SIZE = 9;
    private static final int ICON_GAP = 2;

    // 1.18.2のMinecraftClientにはFPSの公開getterが無い(currentFpsはprivate)ため、
    // 直近0.25秒の描画呼び出し回数から自前で算出する(KoppeMod版Informationと同じ方式)。
    private static final long FPS_WINDOW_NANOS = 250_000_000L;
    private final Deque<Long> frameTimestamps = new ArrayDeque<>();

    private int currentFps() {
        if (frameTimestamps.size() < 2) return 0;
        long span = frameTimestamps.peekLast() - frameTimestamps.peekFirst();
        if (span <= 0) return 0;
        return (int) Math.round((frameTimestamps.size() - 1) * 1_000_000_000.0 / span);
    }

    private List<Line> lines() {
        List<Line> lines = new ArrayList<>();
        int label = Theme.rgbOpaque();
        if (fps.getValue()) {
            lines.add(new Line(List.of(new Segment("FPS ", label), new Segment(String.valueOf(currentFps()), COLOR_WHITE))));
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
            for (StatusEffectInstance effect : mc.player.getStatusEffects()) {
                lines.add(new Line(effectSegments(effect), effect.getEffectType()));
            }
            // HudEditorでは効果が無くてもサンプル行を出して、位置が分かるようにする
            if (mc.player.getStatusEffects().isEmpty() && mc.currentScreen instanceof HudEditorScreen) {
                lines.add(new Line(List.of(new Segment("Speed ", 0xFF7CAFC6), new Segment("01:00", COLOR_WHITE)), StatusEffects.SPEED));
            }
        }
        return lines;
    }

    private List<Segment> effectSegments(StatusEffectInstance effect) {
        String name = effect.getEffectType().getName().getString();
        int amplifier = effect.getAmplifier();
        String amplifierText = amplifier > 0 ? " " + (amplifier + 1) : "";
        int ticks = effect.getDuration();
        String duration = (ticks < 0 || ticks > 32000) ? "∞"
                : String.format(Locale.ROOT, "%02d:%02d", ticks / 1200, (ticks / 20) % 60);
        int nameColor = effect.getEffectType().getColor() | 0xFF000000;
        return List.of(new Segment(name + amplifierText + " ", nameColor), new Segment(duration, COLOR_WHITE));
    }

    private int pingMs() {
        if (mc.player == null || mc.getNetworkHandler() == null) return -1;
        PlayerListEntry entry = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
        return entry == null ? -1 : entry.getLatency();
    }

    private String ipText() {
        ServerInfo server = mc.getCurrentServerEntry();
        return (server != null && server.address != null) ? server.address : "SinglePlayer";
    }

    private int lineWidth(Line line) {
        int width = line.effect() != null ? ICON_SIZE + ICON_GAP : 0;
        for (Segment s : line.segments()) width += Fonts.hud().width(mc.textRenderer, s.text());
        return width;
    }

    private int contentWidth(List<Line> lines) {
        int width = 0;
        for (Line line : lines) width = Math.max(width, lineWidth(line));
        return width;
    }

    @Override
    public void onRenderHUD(DrawContext context, int screenWidth, int screenHeight) {
        long now = System.nanoTime();
        frameTimestamps.addLast(now);
        while (!frameTimestamps.isEmpty() && now - frameTimestamps.peekFirst() > FPS_WINDOW_NANOS) {
            frameTimestamps.pollFirst();
        }
        List<Line> lines = lines();
        int width = contentWidth(lines);
        int x = hudX.getValue() == AUTO ? screenWidth - width - MARGIN : hudX.getValue();
        int y = hudY.getValue() == AUTO ? screenHeight - lines.size() * LINE_HEIGHT - MARGIN : hudY.getValue();
        for (Line line : lines) {
            int cx = x + (width - lineWidth(line));
            if (line.effect() != null) {
                Sprite sprite = mc.getStatusEffectSpriteManager().getSprite(line.effect());
                RenderSystem.setShaderTexture(0, sprite.getAtlas().getId());
                RenderSystem.enableBlend();
                RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
                DrawableHelper.drawSprite(context.matrices(), cx, y, 0, ICON_SIZE, ICON_SIZE, sprite);
                RenderSystem.disableBlend();
                cx += ICON_SIZE + ICON_GAP;
            }
            for (Segment s : line.segments()) {
                Fonts.hud().drawText(context, mc.textRenderer, s.text(), cx, y, s.color());
                cx += Fonts.hud().width(mc.textRenderer, s.text());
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
