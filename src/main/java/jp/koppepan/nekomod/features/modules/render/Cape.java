package jp.koppepan.nekomod.features.modules.render;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.ModuleCategory;
import jp.koppepan.nekomod.features.setting.Setting;
import jp.koppepan.nekomod.features.setting.StringSetting;
import jp.koppepan.nekomod.manager.NotificationManager;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerSkin;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * 自分のマントだけを差し替える(自分の画面だけ、他の人には見えない)。
 * File PathにローカルのPNG(64x32のマント形式)を指定して使う。
 * デフォルトマントはデザインが決まったら追加する。
 * 差し替えはAbstractClientPlayerMixinからapplyTo()を通して行う。
 */
public class Cape extends Module {

    public final StringSetting filePath = new StringSetting("filePath", "");

    private static final Identifier CAPE_ID = Identifier.fromNamespaceAndPath("nekomod", "dynamic/cape");
    private static final long LOAD_DELAY_MS = 800;

    private volatile ClientAsset.Texture capeTexture;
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
        return List.of(filePath);
    }

    private String currentKey() {
        return "file:" + filePath.getValue().trim();
    }

    @Override
    public void onTick() {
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

    /** 読み込み済みマントを元のスキンへ重ねて返す。未読み込みなら元のまま。 */
    public PlayerSkin applyTo(PlayerSkin original) {
        ClientAsset.Texture cape = capeTexture;
        if (!isEnabled() || cape == null || original == null) return original;
        return new PlayerSkin(original.body(), cape, cape, original.model(), original.secure());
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
                register(image);
                capeTexture = new ClientAsset.ResourceTexture(CAPE_ID, CAPE_ID);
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

    private static void register(BufferedImage image) {
        NativeImage nativeImage = new NativeImage(image.getWidth(), image.getHeight(), false);
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                nativeImage.setPixel(x, y, image.getRGB(x, y));
            }
        }
        TextureResources resources = TextureResources.from2dImage(
                () -> "nekomod_cape", nativeImage,
                RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
        mc.getTextureManager().registerProvider(CAPE_ID, new ExternalTextureProvider(resources));
        nativeImage.close();
    }
}
