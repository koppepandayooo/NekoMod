package jp.koppepan.nekomod.features.modules.render;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.ModuleCategory;
import jp.koppepan.nekomod.features.setting.BoolSetting;
import jp.koppepan.nekomod.features.setting.EnumSetting;
import jp.koppepan.nekomod.features.setting.Setting;
import jp.koppepan.nekomod.features.setting.StringSetting;
import jp.koppepan.nekomod.manager.NotificationManager;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * 自分のスキンの見た目だけを差し替える(自分の画面だけ、他の人には本当のスキンが見える)。
 * Online: ユーザー名からMojangの公開APIでスキンを取得する。File: ローカルのPNGを読み込む。
 * 差し替えはAbstractClientPlayerMixin(体)とPlayerInfoMixin(Tab一覧の顔)から
 * applyTo()を通して行う。KeepCapeがONなら元のマントを維持し、OFFなら取得した
 * スキンのマント(無ければマント無し)になる。
 */
public class SkinChanger extends Module {

    public enum Mode implements EnumSetting.Id {
        ONLINE("Online"), FILE("File");

        private final String id;
        Mode(String id) { this.id = id; }
        @Override public String saveId() { return id; }
        @Override public String toString() { return id; }
    }

    /** Fileモード時の腕の太さ。Onlineでは取得したスキンの情報から自動で決まる。 */
    public enum Model implements EnumSetting.Id {
        CLASSIC("Classic"), SLIM("Slim");

        private final String id;
        Model(String id) { this.id = id; }
        @Override public String saveId() { return id; }
        @Override public String toString() { return id; }
    }

    public final EnumSetting<Mode> mode = new EnumSetting<>("mode", Mode.ONLINE);
    public final StringSetting username = new StringSetting("username", "")
            .visible(() -> mode.getValue() == Mode.ONLINE);
    public final StringSetting filePath = new StringSetting("filePath", "")
            .visible(() -> mode.getValue() == Mode.FILE);
    public final EnumSetting<Model> model = new EnumSetting<>("model", Model.CLASSIC)
            .visible(() -> mode.getValue() == Mode.FILE);
    public final BoolSetting keepCape = new BoolSetting("keepCape", true);

    private static final Identifier BODY_ID = Identifier.fromNamespaceAndPath("nekomod", "dynamic/skin_changer_body");
    private static final Identifier CAPE_ID = Identifier.fromNamespaceAndPath("nekomod", "dynamic/skin_changer_cape");
    // 設定を打ち替えている途中で何度も取得しないよう、入力が落ち着いてから読み込む。
    private static final long LOAD_DELAY_MS = 800;

    private volatile ClientAsset.Texture bodyTexture;
    private volatile ClientAsset.Texture capeTexture;
    private volatile PlayerModelType modelType = PlayerModelType.WIDE;

    private String pendingKey;
    private long pendingSince;
    private String loadedKey;
    private String failedKey;
    private boolean loading;

    public SkinChanger() {
        super("SkinChanger", "Changes your skin on your screen only.", ModuleCategory.RENDER);
    }

    @Override
    protected List<Setting<?>> createSettings() {
        return List.of(mode, username, filePath, model, keepCape);
    }

    /** 現在の設定を表すキー。変わったら再読み込みが必要。 */
    private String currentKey() {
        return mode.getValue() == Mode.ONLINE
                ? "online:" + username.getValue().trim().toLowerCase()
                : "file:" + filePath.getValue().trim() + ":" + model.getValue().saveId();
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

    /** 読み込み済みスキンを元のスキンへ重ねて返す。未読み込みなら元のまま。 */
    public PlayerSkin applyTo(PlayerSkin original) {
        ClientAsset.Texture body = bodyTexture;
        if (!isEnabled() || body == null || original == null) return original;
        ClientAsset.Texture cape = keepCape.getValue() ? original.cape() : capeTexture;
        ClientAsset.Texture elytra = keepCape.getValue() ? original.elytra() : capeTexture;
        return new PlayerSkin(body, cape, elytra, modelType, original.secure());
    }

    private record LoadedSkin(BufferedImage body, BufferedImage cape, PlayerModelType model) {}

    private void load(String key) {
        // 空欄のままでは何もしない(失敗扱いにして、入力が変わるまで再試行しない)。
        boolean empty = mode.getValue() == Mode.ONLINE
                ? username.getValue().isBlank()
                : filePath.getValue().isBlank();
        if (empty) {
            failedKey = key;
            return;
        }
        loading = true;
        CompletableFuture.supplyAsync(() -> {
            try {
                return mode.getValue() == Mode.ONLINE
                        ? fetchOnline(username.getValue().trim())
                        : fetchFile(filePath.getValue().trim());
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }).whenComplete((loaded, error) -> mc.execute(() -> {
            loading = false;
            if (error != null || loaded == null) {
                failedKey = key;
                NotificationManager.sendChatNotification("Failed to load skin: " + describe(key));
                return;
            }
            try {
                register(BODY_ID, "nekomod_skin_changer_body", loaded.body());
                bodyTexture = new ClientAsset.ResourceTexture(BODY_ID, BODY_ID);
                if (loaded.cape() != null) {
                    register(CAPE_ID, "nekomod_skin_changer_cape", loaded.cape());
                    capeTexture = new ClientAsset.ResourceTexture(CAPE_ID, CAPE_ID);
                } else {
                    capeTexture = null;
                }
                modelType = loaded.model();
                loadedKey = key;
                failedKey = null;
                NotificationManager.sendChatNotification("Skin loaded: " + describe(key));
            } catch (Exception e) {
                failedKey = key;
                NotificationManager.sendChatNotification("Failed to load skin: " + describe(key));
            }
        }));
    }

    private String describe(String key) {
        return mode.getValue() == Mode.ONLINE ? username.getValue().trim() : new File(stripQuotes(filePath.getValue().trim())).getName();
    }

    private static void register(Identifier id, String debugName, BufferedImage image) {
        NativeImage nativeImage = new NativeImage(image.getWidth(), image.getHeight(), false);
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                nativeImage.setPixel(x, y, image.getRGB(x, y));
            }
        }
        // スキンはドット絵なのでNEARESTでぼかさない。
        TextureResources resources = TextureResources.from2dImage(
                () -> debugName, nativeImage,
                RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
        mc.getTextureManager().registerProvider(id, new ExternalTextureProvider(resources));
        nativeImage.close();
    }

    // ---- Online ----

    private LoadedSkin fetchOnline(String name) throws Exception {
        if (!name.matches("[A-Za-z0-9_]{3,16}")) throw new IOException("Invalid username: " + name);
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

        JsonObject lookup = getJson(http,
                "https://api.minecraftservices.com/minecraft/profile/lookup/name/" + name);
        String uuid = lookup.get("id").getAsString();

        JsonObject profile = getJson(http,
                "https://sessionserver.mojang.com/session/minecraft/profile/" + uuid);
        JsonArray properties = profile.getAsJsonArray("properties");
        String texturesValue = null;
        for (int i = 0; i < properties.size(); i++) {
            JsonObject property = properties.get(i).getAsJsonObject();
            if ("textures".equals(property.get("name").getAsString())) {
                texturesValue = property.get("value").getAsString();
                break;
            }
        }
        if (texturesValue == null) throw new IOException("No textures for: " + name);

        JsonObject textures = JsonParser.parseString(
                new String(Base64.getDecoder().decode(texturesValue), StandardCharsets.UTF_8))
                .getAsJsonObject().getAsJsonObject("textures");
        JsonObject skin = textures.getAsJsonObject("SKIN");
        if (skin == null) throw new IOException("No skin for: " + name);

        BufferedImage body = downloadImage(http, skin.get("url").getAsString());
        PlayerModelType model = PlayerModelType.WIDE;
        if (skin.has("metadata") && "slim".equals(
                skin.getAsJsonObject("metadata").get("model").getAsString())) {
            model = PlayerModelType.SLIM;
        }
        BufferedImage cape = null;
        if (textures.has("CAPE")) {
            cape = downloadImage(http, textures.getAsJsonObject("CAPE").get("url").getAsString());
        }
        return new LoadedSkin(toModernFormat(body), cape, model);
    }

    private static JsonObject getJson(HttpClient http, String url) throws Exception {
        HttpResponse<String> response = http.send(
                HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) throw new IOException("HTTP " + response.statusCode() + ": " + url);
        return JsonParser.parseString(response.body()).getAsJsonObject();
    }

    private static BufferedImage downloadImage(HttpClient http, String url) throws Exception {
        HttpResponse<byte[]> response = http.send(
                HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15)).GET().build(),
                HttpResponse.BodyHandlers.ofByteArray());
        if (response.statusCode() != 200) throw new IOException("HTTP " + response.statusCode() + ": " + url);
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(response.body()));
        if (image == null) throw new IOException("Unsupported image: " + url);
        return image;
    }

    // ---- File ----

    private LoadedSkin fetchFile(String rawPath) throws Exception {
        File file = new File(stripQuotes(rawPath));
        BufferedImage body = ImageIO.read(file);
        if (body == null) throw new IOException("Unsupported image: " + file);
        PlayerModelType modelType = model.getValue() == Model.SLIM
                ? PlayerModelType.SLIM : PlayerModelType.WIDE;
        return new LoadedSkin(toModernFormat(body), null, modelType);
    }

    /** Windowsの「パスのコピー」で付く前後のダブルクォートを剥がす。 */
    private static String stripQuotes(String path) {
        String trimmed = path.trim();
        if (trimmed.length() >= 2 && trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
            trimmed = trimmed.substring(1, trimmed.length() - 1);
        }
        return trimmed;
    }

    /**
     * 旧形式(64x32)のスキンを現行形式(64x64)に変換する。左腕・左脚が無い形式なので、
     * 右腕・右脚を左右反転して複製する。現行形式ならそのまま返す。
     */
    private static BufferedImage toModernFormat(BufferedImage image) {
        if (image.getHeight() * 2 != image.getWidth()) return image;
        int scale = image.getWidth() / 64;
        BufferedImage modern = new BufferedImage(image.getWidth(), image.getWidth(),
                BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = modern.createGraphics();
        g.drawImage(image, 0, 0, null);
        // 右脚(4,16) -> 左脚(20,48)、右腕(40,16) -> 左腕(32,48)
        mirrorLimb(g, image, 4 * scale, 16 * scale, 20 * scale, 48 * scale, scale);
        mirrorLimb(g, image, 40 * scale, 16 * scale, 32 * scale, 48 * scale, scale);
        g.dispose();
        return modern;
    }

    /** 16x16の腕/脚ボックスを左右反転して複製する(面ごとに向きを合わせる)。 */
    private static void mirrorLimb(Graphics2D g, BufferedImage src,
                                   int sx, int sy, int dx, int dy, int scale) {
        int s = scale;
        // 上面・下面はその位置で左右反転、側面は左右の面を入れ替えて反転する。
        flip(g, src, sx + 4 * s, sy, dx + 4 * s, dy, 4 * s, 4 * s);
        flip(g, src, sx + 8 * s, sy, dx + 8 * s, dy, 4 * s, 4 * s);
        flip(g, src, sx, sy + 4 * s, dx + 8 * s, dy + 4 * s, 4 * s, 12 * s);
        flip(g, src, sx + 4 * s, sy + 4 * s, dx + 4 * s, dy + 4 * s, 4 * s, 12 * s);
        flip(g, src, sx + 8 * s, sy + 4 * s, dx, dy + 4 * s, 4 * s, 12 * s);
        flip(g, src, sx + 12 * s, sy + 4 * s, dx + 12 * s, dy + 4 * s, 4 * s, 12 * s);
    }

    private static void flip(Graphics2D g, BufferedImage src,
                             int sx, int sy, int dx, int dy, int w, int h) {
        g.drawImage(src, dx + w, dy, dx, dy + h, sx, sy, sx + w, sy + h, null);
    }
}
