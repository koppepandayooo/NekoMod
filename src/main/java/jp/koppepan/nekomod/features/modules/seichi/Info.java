package jp.koppepan.nekomod.features.modules.seichi;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import jp.koppepan.nekomod.features.modules.DraggableHud;
import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.client.Interface;
import jp.koppepan.nekomod.features.setting.Setting;
import jp.koppepan.nekomod.features.setting.BoolSetting;
import jp.koppepan.nekomod.features.setting.IntSetting;
import jp.koppepan.nekomod.manager.ModuleManager;
import jp.koppepan.nekomod.mixin.BossBarHudAccessor;
import jp.koppepan.nekomod.util.Fonts;
import jp.koppepan.nekomod.util.Lang;
import jp.koppepan.nekomod.util.Theme;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.hud.ClientBossBar;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.item.TooltipContext;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.Slot;
import net.minecraft.text.Text;

import java.io.FileReader;
import java.io.FileWriter;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 整地サーバーのBossbar(「Lv 146（総整地量: 38,103,189 | 次のレベルまで: 381,811）」のような
 * テキスト)を読み取り、レベル・次のレベルまでの残り量を表示する。あわせて、Bossbarの残り量が
 * 実際に減った量(=1回分の採掘量)を直近sampleSize回ぶん記録し、その平均値を使って
 * 「あと何回繰り返せばレベルが上がるか」を概算表示する。1回ごとの採掘量はブロックの種類や
 * 掘る範囲でバラつくため、直近1回だけでなく複数回の平均を取ることでブレを抑えている。
 *
 * Bossbarの実体はBossBarHud#bossBars(非公開)にUUIDごとのClientBossBarとして保持されている。
 * サーバー・時期によってUUIDは変わりうるので、名前のテキストを整地量のキーワードで判定して
 * 拾う(BossBarHudAccessor参照)。
 *
 * digSamplesはゲーム終了で消えないよう、ログイン中のアカウント(Session#getUuid())ごとに
 * 別ファイル(NekoMod/1.18.2/data/seichi_info_&lt;uuid&gt;.json)へ保存する。
 * ConfigManagerが扱う通常のモジュール設定(全アカウント共通)とは別枠にしているのは、
 * MOD等でアカウントを切り替えて整地する場合にアカウントごとの採掘ペースを混ぜたくないため。
 */
public class Info extends SeichiModule implements DraggableHud {

    // 全角/半角の記号(：｜（）等)が来てもいいよう、区切り文字は「.*?」の非貪欲マッチに任せる。
    // 「整地量」というキーワードで対象のBossbarかどうかを先に絞ってから使う。
    // Lv200到達後は数字のすぐ後ろに★/☆(称号ランク)が付き、レベル自体が頭打ちになるからか
    // 「次のレベルまで」の区間ごと表示されなくなる(Infoが丸ごと止まっていた原因)。
    // どちらもグループを丸ごとオプショナルにして、無くてもマッチが成立するようにしてある。
    private static final Pattern PATTERN = Pattern.compile(
            "Lv\\s*(\\d+)(?:\\s*[★☆]\\s*(\\d+))?.*?(?:総)?整地量[:：]\\s*([\\d,]+)" +
                    "(?:.*?次のレベルまで[:：]\\s*([\\d,]+))?");

    private static int colorJade() { return Theme.rgbOpaque(); }
    private static final int COLOR_GRAY = 0xFFAAAAAA;
    // Spotifyの背景(0xCC222222、アルファ約80%)より薄くして、一目で見分けられるようにする。
    private static final int BG_COLOR = 0x55222222;
    private static final int PADDING = 2;
    private static final int BAR_HEIGHT = 3;
    private static final int BAR_TRACK_COLOR = 0xFF333333;
    private static int outlineColor() { return (0x99 << 24) | (Theme.rgb() & 0xFFFFFF); }

    // hudXがAUTOのままなら、バニラのBossbar(screenWidth/2-91)と横方向は同じ中央揃えで自動配置する。
    public static final int AUTO = Integer.MIN_VALUE;
    // バニラのBossbar1本分の縦幅(名前テキスト9px + バー5px + 次のバーとの間隔5px = 19px、
    // BossBarHud#renderのjが1本ごとに+19されるのと同じ)。hudYがAUTOの間、本物のBossbarの
    // 表示中は「その下」に、非表示中(NoRenderでOFF等)は元のBossbarの位置に自動配置する
    // (InfoはBossbarを非表示にしなくなったので、隠す代わりに位置をずらして共存させる)。
    private static final int VANILLA_BAR_START_Y = 12;
    private static final int VANILLA_BAR_HEIGHT = 19;
    private static final int GAP_BELOW_BOSSBAR = 4;
    public IntSetting hudX = new IntSetting("hudX", AUTO);
    public IntSetting hudY = new IntSetting("hudY", AUTO);
    public BoolSetting progressBar = new BoolSetting("progressBar", true);
    // 平均を取るサンプル数。多いほど安定するが、直近のペース変化への追従は遅くなる。
    // 100個程度のlongキューが重くなることは無いため、右いっぱい(100)でUnlimited(上限なし)にする。
    public IntSetting sampleSize = new IntSetting("sampleSize", 50, 2, 100)
            .format(v -> v >= 100 ? "Unlimited" : String.valueOf(v));
    // 誤クリックで1ブロックだけ掘ってしまった時のような極端に小さいサンプルを平均から除外する。
    // 現在の平均に対してこの割合(%)未満のサンプルは「ミス」とみなして加算しない。0で無効化。
    public IntSetting outlierThreshold = new IntSetting("outlierThreshold", 50, 0, 100);

    // 「スターレベル情報」ツールチップのアイテム名(木の棒メニューを開いた時だけ拾える)。
    private static final Pattern STAR_TOOLTIP_LEVEL_PATTERN = Pattern.compile("現在のスターレベル[:：]\\s*[★☆]\\s*(\\d+)");
    private static final Pattern STAR_TOOLTIP_REMAINING_PATTERN = Pattern.compile("次の[★☆]まで[:：]\\s*あと\\s*([\\d,]+)");

    private int level = -1;
    // Lv200以降に付く称号ランク(★/☆の後ろの数字)。0は「まだ付いていない」。
    private int star = 0;
    private long total = -1;
    // Lv200以降は「次のレベルまで」自体が表示されなくなるため、その間は-1(不明)のままにする。
    private long remaining = -1;
    // 木の棒メニューの「スターレベル情報」アイテムのツールチップから読み取った、次の☆までの
    // 残り量。Bossbarには出てこない情報なので、メニューを開いた瞬間だけ拾ってここに保持し、
    // 閉じた後もそのまま表示し続ける(次にメニューを開いた時に上書きされ、再同期される)。
    private long nextStarRemaining = -1;
    // 本物のBossbarが持っているgetPercent()の値をそのまま拝借する(次のレベルまでの進捗率、
    // 0.0〜1.0)。バニラ側が既にサーバーから受け取って計算済みの値なので、自分で
    // remaining/何か で割り直す必要が無い。
    private float percent = -1f;
    // アニメーション用に毎フレームpercentへ追従させる値(Interface.uiAnimation)。
    private float animatedPercent = -1f;
    // マナBossbar(「マナ（95,376.0/95,376.0）」のような表示)。整地量ほど複雑な計算をしないので、
    // 名前のテキストをそのまま表示に使う(current/maxを自前でパースし直さない)。
    private String manaText = null;
    private float manaPercent = -1f;
    private float animatedManaPercent = -1f;
    private long lastFrameTime = System.currentTimeMillis();
    // 現在表示されている本物のBossbarの本数(resolveHudYがAUTOの時、この下に自分を配置するため)。
    private int vanillaBarCount = 0;
    // remainingが実際に減った量(=1回分の採掘量)の直近サンプル。先頭が最古、末尾が最新。
    private final Deque<Long> digSamples = new ArrayDeque<>();
    // 現在digSamplesを読み書きしているアカウント。nullは「まだロードしていない」。
    private String loadedAccountUuid = null;

    public Info() {
        super("Info", "Shows your level and remaining amount from the seichi boss bar.");
    }

    /**
     * 木の棒メニュー(整地サーバーの/stickmenu)が開いている間、毎tick呼ばれる。「スターレベル情報」
     * のアイテムのツールチップ(現在のスターレベル/次の☆までの残り量)を読み取ってキャッシュする。
     * Bossbarには出てこない情報なので、これが唯一の取得手段。
     *
     * 画面が開いた瞬間の一発読み(旧実装)だと、その時点ではまだサーバーから
     * スロットの中身(アイテム本体)が届いておらず全スロット空、というタイミング問題で何も
     * 取得できなかった。毎tick読みに変えることで、中身が届き次第(数tick後)自然に拾える。
     * 開いていない間は前回開いた時の値をそのまま表示し続け、次に開いた時に上書き(再同期)される。
     */
    private void scanStickMenu() {
        if (mc.player == null) return;
        if (!(mc.currentScreen instanceof HandledScreen<?> handledScreen)) return;
        if (!handledScreen.getTitle().getString().contains("木の棒メニュー")) return;

        for (Slot slot : handledScreen.getScreenHandler().slots) {
            ItemStack stack = slot.getStack();
            if (stack.isEmpty()) continue;

            StringBuilder tooltip = new StringBuilder();
            for (Text line : stack.getTooltip(mc.player, TooltipContext.Default.NORMAL)) {
                tooltip.append(line.getString()).append('\n');
            }
            String text = tooltip.toString();
            if (!text.contains("スターレベル情報")) continue;

            Matcher levelMatcher = STAR_TOOLTIP_LEVEL_PATTERN.matcher(text);
            if (levelMatcher.find()) star = Integer.parseInt(levelMatcher.group(1));

            Matcher remainingMatcher = STAR_TOOLTIP_REMAINING_PATTERN.matcher(text);
            if (remainingMatcher.find()) nextStarRemaining = parseAmount(remainingMatcher.group(1));

            break;
        }
    }

    @Override
    public void onTick() {
        if (!isActive() || mc.player == null || mc.inGameHud == null) return;

        scanStickMenu();

        String uuid = mc.getSession() != null ? mc.getSession().getUuid() : null;
        if (uuid != null && !uuid.equals(loadedAccountUuid)) {
            loadForAccount(uuid);
        }

        boolean foundMana = false;
        Map<UUID, ClientBossBar> bossBars = ((BossBarHudAccessor) mc.inGameHud.getBossBarHud()).nekomod$getBossBars();
        vanillaBarCount = bossBars.size();
        for (ClientBossBar bar : bossBars.values()) {
            String text = bar.getName().getString();

            if (text.contains("マナ")) {
                manaText = text;
                manaPercent = bar.getPercent();
                foundMana = true;
                continue;
            }

            if (!text.contains("整地量")) continue;
            Matcher m = PATTERN.matcher(text);
            if (!m.find()) continue;

            percent = bar.getPercent();
            int newStar = m.group(2) != null ? Integer.parseInt(m.group(2)) : 0;
            long newRemaining = m.group(4) != null ? parseAmount(m.group(4)) : -1;
            apply(Integer.parseInt(m.group(1)), newStar, parseAmount(m.group(3)), newRemaining);
        }
        if (!foundMana) {
            manaText = null;
            manaPercent = -1f;
        }
    }

    private void apply(int newLevel, int newStar, long newTotal, long newRemaining) {
        // newRemaining<0は「次のレベルまで」自体が表示されていない(Lv200以降の称号ランク中)状態。
        // 何回分掘ったかを逆算できないので、平均採掘量の更新はスキップする(貯めたサンプルは
        // そのまま保持し、また「次のレベルまで」が復活した時のために残しておく)。
        if (level == newLevel && remaining >= 0 && newRemaining >= 0 && newRemaining < remaining) {
            long delta = remaining - newRemaining;
            if (delta > 0 && !isOutlier(delta)) {
                digSamples.addLast(delta);
                int limit = sampleSize.getValue();
                if (limit < 100) { // 100=Unlimited、トリムしない
                    while (digSamples.size() > limit) digSamples.removeFirst();
                }
                saveForAccount();
            }
        }
        // レベルが変わった直後(または残り量が増えた場合)は、基準が変わっているのでdelta計算を
        // スキップするだけで、既に貯めたサンプル(平均採掘量)はレベルをまたいでも維持する
        // (掘る速度自体はレベルが変わっても大きくは変わらないため)。
        level = newLevel;
        // Bossbarに★/☆が出ていない場合はnewStar==0で来るが、それで上書きすると木の棒メニュー
        // (scanStickMenu)で拾ったstarが消えてしまう。Bossbar側で実際に検出できた時だけ更新する。
        if (newStar > 0) star = newStar;
        total = newTotal;
        remaining = newRemaining;
    }

    /** HudEditorの「平均をリセット」ボタンから呼ばれる。 */
    public void resetAverage() {
        digSamples.clear();
        saveForAccount();
    }

    private static Path storageFile(String uuid) {
        return FabricLoader.getInstance().getGameDir()
                .resolve("NekoMod").resolve("1.18.2").resolve("data")
                .resolve("seichi_info_" + uuid + ".json");
    }

    /** loadedAccountUuidを切り替え、そのアカウント向けに保存済みのdigSamplesを読み込む(無ければ空)。 */
    private void loadForAccount(String uuid) {
        loadedAccountUuid = uuid;
        digSamples.clear();
        // star/nextStarRemainingは木の棒メニューを開いた時にしか更新されないため、ここで
        // クリアしておかないと切り替え前のアカウントの☆表示が新しいアカウントに残ってしまう
        // (次に棒メニューを開いた時に再同期されるまでの間は「☆表示なし」の方が正しい)。
        star = 0;
        nextStarRemaining = -1;
        try {
            Path path = storageFile(uuid);
            if (!path.toFile().exists()) return;
            try (FileReader reader = new FileReader(path.toFile())) {
                JsonObject json = new Gson().fromJson(reader, JsonObject.class);
                if (json == null || !json.has("digSamples")) return;
                JsonArray arr = json.getAsJsonArray("digSamples");
                for (JsonElement e : arr) digSamples.addLast(e.getAsLong());
            }
        } catch (Exception e) {
            // 壊れたファイル等はそのまま無視して空の状態から再開する。
        }
    }

    /** 現在のdigSamplesをloadedAccountUuid向けのファイルへ書き出す。 */
    private void saveForAccount() {
        if (loadedAccountUuid == null) return;
        try {
            JsonArray arr = new JsonArray();
            for (long sample : digSamples) arr.add(sample);
            JsonObject json = new JsonObject();
            json.add("digSamples", arr);

            Path path = storageFile(loadedAccountUuid);
            path.getParent().toFile().mkdirs();
            Gson gson = new GsonBuilder().setPrettyPrinting().create();
            try (FileWriter writer = new FileWriter(path.toFile())) {
                gson.toJson(json, writer);
            }
        } catch (Exception e) {
            // 保存失敗は握りつぶす(次回起動時にまた0から貯め直すだけなので致命的ではない)。
        }
    }

    /**
     * サンプルが既にあり、かつ現在の平均に対してoutlierThreshold%未満の小さすぎる値なら
     * 「誤クリックで1ブロックだけ掘った」等のミスとみなして除外する。最初のサンプルは
     * 比較対象の平均が無いので必ず採用する(そこでミスっていても以降で埋もれていく)。
     */
    private boolean isOutlier(long delta) {
        int thresholdPercent = outlierThreshold.getValue();
        if (thresholdPercent <= 0 || digSamples.isEmpty()) return false;
        long avg = averageDigAmount();
        return delta < avg * thresholdPercent / 100;
    }

    /** digSamplesの平均(端数切り捨て)。サンプルが無ければ0。 */
    private long averageDigAmount() {
        if (digSamples.isEmpty()) return 0;
        long sum = 0;
        for (long sample : digSamples) sum += sample;
        return sum / digSamples.size();
    }

    private static long parseAmount(String withCommas) {
        return Long.parseLong(withCommas.replace(",", ""));
    }

    /** 1行ぶんの表示行(テキスト行、または進捗バー行)。バーはtext==nullでpercentを使う。 */
    private static final class Row {
        final String text;
        final int color;
        final float percent;
        Row(String text, int color) { this.text = text; this.color = color; this.percent = -1f; }
        Row(float percent) { this.text = null; this.color = 0; this.percent = percent; }
        boolean isBar() { return text == null; }
    }

    private Row bar(float p) { return new Row(p); }

    /**
     * 表示する行の並び(テキスト/バーが交互に来る)。整地量Bossbarの直下にその進捗バー、
     * マナBossbarがあれば同じ形でその下に続ける(バニラのBossbarが縦に並んでいたのと同じ見た目)。
     */
    private List<Row> buildRows() {
        List<Row> rows = new ArrayList<>();
        if (level < 0) return rows;

        boolean ja = Lang.isJapanese();
        String levelText = star > 0 ? String.format("Lv %d☆%d", level, star) : String.format("Lv %d", level);
        // Lv200以降の称号ランク中はBossbarに「次のレベルまで」が出ないので、代わりに
        // 木の棒メニューから拾った「次の☆まで」(nextStarRemaining)を使う。
        long displayRemaining = remaining >= 0 ? remaining : nextStarRemaining;
        if (displayRemaining >= 0) {
            String label = star > 0 ? (ja ? "次の☆まで" : "Next ☆") : (ja ? "次まで" : "Next");
            rows.add(new Row(String.format("%s - %s: %,d", levelText, label, displayRemaining), colorJade()));
        } else {
            rows.add(new Row(levelText, colorJade()));
        }
        if (progressBar.getValue() && percent >= 0f) rows.add(bar(animatedPercent));

        long avg = averageDigAmount();
        if (avg > 0 && displayRemaining >= 0) {
            long estimate = (displayRemaining + avg - 1) / avg; // 切り上げ
            rows.add(new Row(String.format(
                    ja ? "平均採掘量(%2$d回分): %1$,d - あと約%3$d回" : "Avg dig (%2$d samples): %1$,d - ~%3$d left",
                    avg, digSamples.size(), estimate), COLOR_GRAY));
        }

        if (manaText != null) {
            rows.add(new Row(manaText, colorJade()));
            if (progressBar.getValue() && manaPercent >= 0f) rows.add(bar(animatedManaPercent));
        }
        return rows;
    }

    /** アニメーション有効時は、percent/manaPercentへ毎フレームなめらかに追従させる(Interface.uiAnimation)。 */
    private void tickAnimation() {
        long now = System.currentTimeMillis();
        float delta = Math.min(0.1f, (now - lastFrameTime) / 1000f);
        lastFrameTime = now;

        Module m = ModuleManager.INSTANCE.getModuleByName("Interface");
        boolean animate = m instanceof Interface iface && iface.uiAnimation.getValue();

        if (percent < 0f) {
            animatedPercent = -1f;
        } else if (!animate || animatedPercent < 0f) {
            animatedPercent = percent;
        } else {
            animatedPercent += (percent - animatedPercent) * Math.min(1f, 10f * delta);
            if (Math.abs(animatedPercent - percent) < 0.001f) animatedPercent = percent;
        }

        if (manaPercent < 0f) {
            animatedManaPercent = -1f;
        } else if (!animate || animatedManaPercent < 0f) {
            animatedManaPercent = manaPercent;
        } else {
            animatedManaPercent += (manaPercent - animatedManaPercent) * Math.min(1f, 10f * delta);
            if (Math.abs(animatedManaPercent - manaPercent) < 0.001f) animatedManaPercent = manaPercent;
        }
    }

    @Override
    public void onRenderHUD(jp.koppepan.nekomod.util.DrawContext context, int screenWidth, int screenHeight) {
        if (!isActive()) return;
        tickAnimation();
        List<Row> rows = buildRows();
        if (rows.isEmpty()) return;

        int boxX = resolveHudX(screenWidth, rows);
        int boxY = resolveHudY();
        int boxW = blockWidth(rows);
        int boxH = blockHeight(rows);

        context.fill( boxX, boxY, boxX + boxW, boxY + boxH, BG_COLOR);
        renderOutline(context, boxX, boxY, boxW, boxH);

        int x = boxX + PADDING;
        int y = boxY + PADDING;
        int barW = boxW - PADDING * 2;

        for (Row row : rows) {
            if (row.isBar()) {
                int filled = Math.round(barW * Math.min(1f, Math.max(0f, row.percent)));
                context.fill( x, y, x + barW, y + BAR_HEIGHT, BAR_TRACK_COLOR);
                if (filled > 0) {
                    context.fill( x, y, x + filled, y + BAR_HEIGHT, colorJade());
                }
                y += BAR_HEIGHT + PADDING;
            } else {
                Fonts.drawText(context, mc.textRenderer, row.text, x, y, row.color);
                y += Fonts.height(mc.textRenderer) + 2;
            }
        }
    }

    /** hudXがAUTOなら、ボックス自身の幅で画面上端中央に揃える(バニラのBossbarと同じ見た目の位置)。 */
    private int resolveHudX(int screenWidth, List<Row> rows) {
        int saved = hudX.getValue();
        return saved == AUTO ? screenWidth / 2 - blockWidth(rows) / 2 : saved;
    }

    /** hudYがAUTOなら、本物のBossbarが今何本表示されているかに応じて、その少し下へ自動配置する。 */
    private int resolveHudY() {
        int saved = hudY.getValue();
        if (saved != AUTO) return saved;
        return VANILLA_BAR_START_Y + vanillaBarCount * VANILLA_BAR_HEIGHT + GAP_BELOW_BOSSBAR;
    }

    private int blockWidth(List<Row> rows) {
        int width = 0;
        for (Row row : rows) {
            if (!row.isBar()) width = Math.max(width, Fonts.width(mc.textRenderer, row.text));
        }
        return width + PADDING * 2;
    }

    private int blockHeight(List<Row> rows) {
        if (rows.isEmpty()) return 0;
        int height = 0;
        for (Row row : rows) {
            height += row.isBar() ? BAR_HEIGHT + PADDING : Fonts.height(mc.textRenderer) + 2;
        }
        return height - 2 + PADDING * 2;
    }

    /** 背景ボックスの外周に細い(1px)アウトラインを敷く(Spotifyと同じ見た目)。 */
    private void renderOutline(jp.koppepan.nekomod.util.DrawContext context, int px, int py, int pw, int ph) {
        int color = outlineColor();
        context.fill( px - 1, py - 1, px + pw + 1, py, color);
        context.fill( px - 1, py + ph, px + pw + 1, py + ph + 1, color);
        context.fill( px - 1, py, px, py + ph, color);
        context.fill( px + pw, py, px + pw + 1, py + ph, color);
    }

    @Override
    public int getHudX(int screenWidth, int screenHeight) { return resolveHudX(screenWidth, buildRows()); }

    @Override
    public int getHudY(int screenWidth, int screenHeight) { return resolveHudY(); }

    @Override
    public int getHudWidth() { return blockWidth(buildRows()); }

    @Override
    public int getHudHeight() { return blockHeight(buildRows()); }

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
        return Arrays.asList(hudX, hudY, progressBar, sampleSize, outlierThreshold);
    }
}
