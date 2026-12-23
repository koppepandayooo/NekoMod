package jp.koppepan.nekomod.features.modules.render;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.ModuleCategory;
import jp.koppepan.nekomod.features.setting.EnumSetting;
import jp.koppepan.nekomod.features.setting.Setting;
import jp.koppepan.nekomod.features.setting.StringSetting;
import jp.koppepan.nekomod.manager.NotificationManager;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * 自分のマントだけを差し替える(自分の画面だけ、他の人には見えない)。
 * Default: 同梱のマント(草色グラデに白猫)。
 * File: File PathにローカルのPNG(64x32のマント形式)を指定して使う。
 * 差し替えはAbstractClientPlayerEntityMixinからapplyCape()を通して行う。
 */
public class Cape extends Module {

    public enum Mode implements EnumSetting.Id {
        DEFAULT("Default"), FILE("File");

        private final String id;
        Mode(String id) { this.id = id; }
        @Override public String saveId() { return id; }
        @Override public String toString() { return id; }
    }

    public final EnumSetting<Mode> mode = new EnumSetting<>("mode", Mode.DEFAULT);
    public final StringSetting filePath = new StringSetting("filePath", "")
            .visible(() -> mode.getValue() == Mode.FILE);

    private static final Identifier DEFAULT_TEXTURE = new Identifier("nekomod", "textures/cape.png");

    private static final long LOAD_DELAY_MS = 800;

    private volatile Identifier capeTexture;
    private String pendingKey;
    private long pendingSince;
    private String loadedKey;
    private String failedKey;
    private boolean loading;

    public Cape() {
        super("Cape", "Changes your cape on your screen only.", ModuleCategory.RENDER);
    }

    @Override
    protected List<Setting<?>> createSettings() {
        return List.of(mode, filePath);
    }

    private String currentKey() {
        return mode.getValue() == Mode.DEFAULT ? "default" : "file:" + filePath.getValue().trim();
    }

    @Override
    public void onTick() {
        if (mode.getValue() == Mode.DEFAULT) return;
        String key = currentKey();
        if (key.equals(loadedKey) || key.equals(failedKey) || loading) {
            pendingKey = null;
            return;
        }
        long now = System.currentTimeMillis();
        if (!key.equals(pendingKey)) {
            pendingKey = key;
            pendingSince = now;
            return;
        }
        if (now - pendingSince >= LOAD_DELAY_MS) {
            pendingKey = null;
            load(key);
        }
    }

    public boolean isOverriding() {
        return isEnabled() && (mode.getValue() == Mode.DEFAULT || capeTexture != null);
    }

    /** 読み込み済みマントを返す。未読み込み・無効なら元のまま。 */
    public Identifier applyCape(Identifier original) {
        if (!isOverriding()) return original;
        return mode.getValue() == Mode.DEFAULT ? DEFAULT_TEXTURE : capeTexture;
    }

    /** 元のスキンにマントが無くても、読み込んだマントを描画させる。 */
    public Boolean capeRenderOverride() {
        return isOverriding() ? Boolean.TRUE : null;
    }

    private void load(String key) {
        if (filePath.getValue().isBlank()) {
            failedKey = key;
            return;
        }
        loading = true;
        CompletableFuture.supplyAsync(() -> {
            try {
                return fetchFile(filePath.getValue().trim());
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }).whenComplete((image, error) -> mc.execute(() -> {
            loading = false;
            if (error != null || image == null) {
                failedKey = key;
                NotificationManager.sendChatNotification("Failed to load cape: " + describe());
                return;
            }
            try {
                capeTexture = register(capeTexture, image);
                loadedKey = key;
                failedKey = null;
                NotificationManager.sendChatNotification("Cape loaded: " + describe());
            } catch (Exception e) {
                failedKey = key;
                NotificationManager.sendChatNotification("Failed to load cape: " + describe());
            }
        }));
    }

    private String describe() {
        return new File(stripQuotes(filePath.getValue().trim())).getName();
    }

    private static BufferedImage fetchFile(String rawPath) throws Exception {
        File file = new File(stripQuotes(rawPath));
        BufferedImage image = ImageIO.read(file);
        if (image == null) throw new IOException("Unsupported image: " + file);
        return image;
    }

    private static String stripQuotes(String path) {
        String trimmed = path.trim();
        if (trimmed.length() >= 2 && trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
            trimmed = trimmed.substring(1, trimmed.length() - 1);
        }
        return trimmed;
    }

    private static Identifier register(Identifier old, BufferedImage image) {
        if (old != null) mc.getTextureManager().destroyTexture(old);
        NativeImage nativeImage = new NativeImage(image.getWidth(), image.getHeight(), false);
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                nativeImage.setColor(x, y, toNativeColor(image.getRGB(x, y)));
            }
        }
        return mc.getTextureManager().registerDynamicTexture("nekomod_cape",
                new NativeImageBackedTexture(nativeImage));
    }

    /** BufferedImageの0xAARRGGBBをNativeImageの0xAABBGGRRへ変換する。 */
    private static int toNativeColor(int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        return (a << 24) | (b << 16) | (g << 8) | r;
    }
}
