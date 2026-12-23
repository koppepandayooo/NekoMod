package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.api.NekoAddon;
import jp.koppepan.nekomod.util.DrawContext;
import jp.koppepan.nekomod.util.Fonts;
import jp.koppepan.nekomod.util.Theme;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.text.Text;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * タイトル画面左下、バニラのバージョン表記(Minecraft 1.18.2 等、x=2/y=height-10)の
 * すぐ上の行にクレジットを描く。アドオンが入っていれば、そのクレジットも本体の上に積む。バニラのタイトル要素(ロゴ・ボタン・バージョン表記)と
 * 同じフェードインに合わせるため、背景フェードの状態をそのまま読んでアルファを揃える。
 */
@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin extends Screen {

    protected TitleScreenMixin(Text title) {
        super(title);
    }

    @Shadow
    private boolean doBackgroundFade;

    @Shadow
    private long backgroundFadeStart;

    /** クレジット用にバージョンを短くする(0.1.0-fabric-26.4 -> 0.1.0)。 */
    @Unique
    private static String nekomod$shortVersion(String version) {
        int cut = version.length();
        int dash = version.indexOf('-');
        if (dash >= 0) cut = Math.min(cut, dash);
        int plus = version.indexOf('+');
        if (plus >= 0) cut = Math.min(cut, plus);
        return version.substring(0, cut);
    }

    private static final String CREDIT = "NekoMod " + FabricLoader.getInstance()
            .getModContainer("nekomod")
            .map(container -> nekomod$shortVersion(container.getMetadata().getVersion().getFriendlyString()))
            .orElse("0.1.0")
            + " by koppepandayo";

    @Inject(method = "render", at = @At("RETURN"))
    private void nekomod$drawCredit(MatrixStack matrices, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        // バニラ TitleScreen.render と同じ計算: 背景は2秒かけてフェードし、
        // ロゴ・ボタン等の要素はその後半(開始から約1秒後〜2秒)でフェードインする。
        float f = doBackgroundFade
                ? (Util.getMeasuringTimeMs() - backgroundFadeStart) / 2000.0f
                : 1.0f;
        float alpha = Math.max(0.0f, Math.min(1.0f, (f - 0.5f) * 2.0f));
        // アルファがほぼ0の間は描かない(バニラ/CustomFontRendererの tweakTransparency が
        // 極小アルファを不透明扱いしてしまうため、ここで止めるのが確実)。
        if (alpha <= 0.02f) return;
        int color = ((int) (alpha * 255.0f) << 24) | (Theme.rgbOpaque() & 0x00FFFFFF);
        MinecraftClient mc = MinecraftClient.getInstance();
        int height = mc.getWindow().getScaledHeight();
        DrawContext context = DrawContext.wrap(matrices, mouseX, mouseY, delta);
        java.util.List<String> addonCredits = nekomod$addonCredits();
        for (int i = 0; i < addonCredits.size(); i++) {
            Fonts.hud().drawText(context, mc.textRenderer, addonCredits.get(i),
                    2, height - 20 - (addonCredits.size() - i) * 10, color);
        }
        Fonts.hud().drawText(context, mc.textRenderer, CREDIT, 2, height - 20, color);
    }

    /** アドオンのクレジット行(名前順)。初回描画時に1回だけ組み立てる。 */
    @Unique
    private static java.util.List<String> nekomod$addonCredits;

    @Unique
    private static java.util.List<String> nekomod$addonCredits() {
        if (nekomod$addonCredits != null) return nekomod$addonCredits;
        java.util.List<String[]> lines = new java.util.ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        try {
            for (net.fabricmc.loader.api.entrypoint.EntrypointContainer<NekoAddon> container
                    : FabricLoader.getInstance().getEntrypointContainers("nekomod", NekoAddon.class)) {
                net.fabricmc.loader.api.metadata.ModMetadata meta = container.getProvider().getMetadata();
                if ("nekomod".equals(meta.getId()) || !seen.add(meta.getId())) continue;
                String custom = null;
                try {
                    custom = container.getEntrypoint().getCredit();
                } catch (Throwable ignored) {
                    // クレジット取得で落ちても自動生成にフォールバックする。
                }
                String line;
                if (custom != null && !custom.isBlank()) {
                    line = custom.trim();
                } else {
                    java.util.List<String> authors = new java.util.ArrayList<>();
                    for (net.fabricmc.loader.api.metadata.Person author : meta.getAuthors()) {
                        if (author.getName() != null && !author.getName().isBlank()) {
                            authors.add(author.getName().trim());
                        }
                    }
                    line = meta.getName() + " " + nekomod$shortVersion(meta.getVersion().getFriendlyString())
                            + (authors.isEmpty() ? "" : " by " + String.join(", ", authors));
                }
                lines.add(new String[]{meta.getName(), line});
            }
        } catch (Throwable ignored) {
            // アドオン列挙に失敗してもタイトル画面は止めない。
        }
        lines.sort(java.util.Comparator.comparing(a -> a[0], String.CASE_INSENSITIVE_ORDER));
        java.util.List<String> result = new java.util.ArrayList<>();
        for (String[] entry : lines) result.add(entry[1]);
        nekomod$addonCredits = result;
        return result;
    }
}
