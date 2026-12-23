package jp.koppepan.nekomod.features.modules.render;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.ModuleCategory;
import jp.koppepan.nekomod.features.setting.BoolSetting;
import jp.koppepan.nekomod.features.setting.EnumSetting;
import jp.koppepan.nekomod.features.setting.Setting;
import jp.koppepan.nekomod.features.setting.StringSetting;
import jp.koppepan.nekomod.manager.NotificationManager;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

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
 * 差し替えはAbstractClientPlayerEntityMixin(体)とPlayerListEntryMixin(Tab一覧の顔)から
 * applySkin()/applyCape()/applyModel()を通して行う。KeepCapeがONなら元のマントを維持し、
 * OFFなら取得したスキンのマント(無ければマント無し)になる。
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

    // 設定を打ち替えている途中で何度も取得しないよう、入力が落ち着いてから読み込む。
    private static final long LOAD_DELAY_MS = 800;

    private volatile Identifier bodyTexture;
    private volatile Identifier capeTexture;
    private volatile boolean slim;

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

    /** 差し替えが有効か(有効化済みでスキン読み込み済み)。無効化してもキャッシュは保持する。 */
    public boolean isOverriding() {
        return isEnabled() && bodyTexture != null;
    }

    /** 読み込み済みスキンを返す。未読み込み・無効なら元のまま。 */
    public Identifier applySkin(Identifier original) {
        return isOverriding() ? bodyTexture : original;
    }

    /** KeepCapeがONなら元のマント、OFFなら取得したマント(無ければnull)。 */
    public Identifier applyCape(Identifier original) {
        if (!isOverriding()) return original;
        return keepCape.getValue() ? original : capeTexture;
    }

    /** 腕の太さ("default"/"slim")。未読み込み・無効なら元のまま。 */
    public String applyModel(String original) {
        return isOverriding() ? (slim ? "slim" : "default") : original;
    }

    /**
     * KeepCapeがOFFの時、マント/エリトラを描画してよいか。
     * 元のスキンにマントが無くても、取得したマントがあれば描画させるために使う。
     * KeepCapeがON・未読み込み・無効ならnull(バニラ判定のまま)。
     */
    public Boolean capeRenderOverride() {
        if (!isOverriding() || keepCape.getValue()) return null;
        return capeTexture != null;
    }

    private record LoadedSkin(BufferedImage body, BufferedImage cape, boolean slim) {}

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
                NotificationManager.sendChatNotification("Failed to load skin: " + describe());
                return;
            }
            try {
                bodyTexture = register("nekomod_skin_changer_body", bodyTexture, loaded.body());
                capeTexture = loaded.cape() != null
                        ? register("nekomod_skin_changer_cape", capeTexture, loaded.cape())
                        : destroy(capeTexture);
                slim = loaded.slim();
                loadedKey = key;
                failedKey = null;
                NotificationManager.sendChatNotification("Skin loaded: " + describe());
            } catch (Exception e) {
                failedKey = key;
                NotificationManager.sendChatNotification("Failed to load skin: " + describe());
            }
        }));
    }

    private String describe() {
        return mode.getValue() == Mode.ONLINE
                ? username.getValue().trim()
                : new File(stripQuotes(filePath.getValue().trim())).getName();
    }

    /** BufferedImageを動的テクスチャとして登録し、旧テクスチャは閉じる。 */
    private static Identifier register(String name, Identifier old, BufferedImage image) {
        destroy(old);
        NativeImage nativeImage = new NativeImage(image.getWidth(), image.getHeight(), false);
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                nativeImage.setColor(x, y, toNativeColor(image.getRGB(x, y)));
            }
        }
        // NativeImageの所有権はテクスチャ側へ移るので、登録後にこちらで閉じてはいけない。
        // スキンはドット絵なので補間は既定(最近傍)のままにする。
        return mc.getTextureManager().registerDynamicTexture(name, new NativeImageBackedTexture(nativeImage));
    }

    private static Identifier destroy(Identifier old) {
        if (old != null) mc.getTextureManager().destroyTexture(old);
        return null;
    }

    /** BufferedImage#getRGB()の0xAARRGGBBを、NativeImage#setColorが期待する0xAABBGGRR(R下位)へ変換する。 */
    private static int toNativeColor(int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        return r | (g << 8) | (b << 16) | (a << 24);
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
        boolean slimModel = skin.has("metadata") && "slim".equals(
                skin.getAsJsonObject("metadata").get("model").getAsString());
        BufferedImage cape = null;
        if (textures.has("CAPE")) {
            cape = downloadImage(http, textures.getAsJsonObject("CAPE").get("url").getAsString());
        }
        return new LoadedSkin(toModernFormat(body), cape, slimModel);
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
        return new LoadedSkin(toModernFormat(body), null, model.getValue() == Model.SLIM);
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
