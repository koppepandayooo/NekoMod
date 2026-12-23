package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.api.NekoAddon;
import jp.koppepan.nekomod.util.Fonts;
import jp.koppepan.nekomod.util.Theme;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * タイトル画面左下、バニラのバージョン表記(Minecraft 26.4 等、x=2/y=height-10)の
 * すぐ上の行にクレジットを描く。アドオンが入っていれば、そのクレジットも本体の上に積む。バニラのタイトル要素(ロゴ・ボタン等)のフェードインより
 * 先に出てしまわないよう、初回表示時は約1秒待ってから1秒かけてフェードインする
 * (バニラの背景フェード2秒の後半で要素が出るタイミングに合わせたもの)。
 * 2回目以降のタイトル表示(ワールドから戻る等、バニラもフェードしない)では即表示する。
 */
@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin extends Screen {

    protected TitleScreenMixin(Component title) {
        super(title);
    }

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

    /** 初回タイトル表示の開始時刻。-1 = まだ描いていない。 */
    @Unique
    private static long nekomod$firstRenderMs = -1L;

    @Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V", at = @At("RETURN"))
    private void nekomod$drawCredit(GuiGraphicsExtractor context, CallbackInfo ci) {
        long now = System.currentTimeMillis();
        if (nekomod$firstRenderMs < 0L) nekomod$firstRenderMs = now;
        long elapsed = now - nekomod$firstRenderMs;
        float alpha = Math.max(0.0f, Math.min(1.0f, (elapsed - 1000L) / 1000.0f));
        // アルファがほぼ0の間は描かない(極小アルファを不透明扱いする tweakTransparency 対策)。
        if (alpha <= 0.02f) return;
        int color = ((int) (alpha * 255.0f) << 24) | (Theme.rgbOpaque() & 0x00FFFFFF);
        Minecraft mc = Minecraft.getInstance();
        int height = mc.getWindow().getGuiScaledHeight();
        java.util.List<String> addonCredits = nekomod$addonCredits();
        for (int i = 0; i < addonCredits.size(); i++) {
            Fonts.hud().drawText(context, mc.font, addonCredits.get(i),
                    2, height - 20 - (addonCredits.size() - i) * 10, color);
        }
        Fonts.hud().drawText(context, mc.font, CREDIT, 2, height - 20, color);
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
