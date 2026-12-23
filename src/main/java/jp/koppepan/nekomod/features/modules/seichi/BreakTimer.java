package jp.koppepan.nekomod.features.modules.seichi;


import jp.koppepan.nekomod.features.gui.HudEditorScreen;
import jp.koppepan.nekomod.features.modules.DraggableHud;
import jp.koppepan.nekomod.features.setting.Setting;
import jp.koppepan.nekomod.features.setting.BoolSetting;
import jp.koppepan.nekomod.features.setting.IntSetting;
import jp.koppepan.nekomod.util.Fonts;
import jp.koppepan.nekomod.util.Theme;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * ブロックを連続で壊した間隔(秒数)を計測する。整地スキルのクールダウン計測用。
 * ブロック破壊は`ClientPlayerInteractionManagerMixin`、スキルクールダウン完了音は`SoundManagerMixin`から通知される。
 *
 * 26.3-fabricで入った改良(複数タイマー・ラグ対策・予測表示・空気になったブロックの検出)をこちらへ移したもの。
 *
 * AutoSwitchが1tick未満で持ち物を切り替え続けると、サーバー側の即壊し判定(ServerPlayerGameMode#
 * handleBlockBreakAction、START_DESTROY_BLOCK受信時に「今の持ち物なら1発で壊せるか」を自前で
 * 判定して即座に破壊・整地スキルを発動する)と、クライアント側の採掘予測(ClientPlayerInteractionManager)が
 * 一瞬ズレて、サーバーは壊してスキルも発動してるのにクライアント自身は一度も「掘り終わった」と
 * 認識しない(breakBlock()が一度も完了しない)ケースが実機で確認された(26.3-fabricで発見)。
 * このケースを拾うため、ClientWorldMixinから「今採掘対象にしていた座標が固体→空気に変わった」
 * ことも別途通知される(onBlockTurnedToAir)。既存のbreakBlock()フックと合わせて、
 * どちらか早く来た方でonBlockBroken()が呼ばれる形になる。
 *
 * 複数タイマー: AutoSwitch等で連続採掘していると、前のブロックのスキルクールダウン完了音
 * (onArrowHitPlayer)がまだ鳴っていないうちに次のブロックを壊すことがある。この場合、古い方の
 * タイマーを上書きせず、新しいタイマーを下に積み増していく(maxTimers件まで、超過分は一番古い
 * ものから間引く)。完了音は複数同時に鳴っても区別が付かないため、常に「一番古い、まだ完了音を
 * 受け取っていないタイマー」から順に(FIFO)確定させる。画面上で完全にフェードし終えたタイマーは
 * 毎フレーム間引かれるので、普段のテンポで掘っている分には結局1本しか残らず見た目は今までと同じ。
 *
 * ラグ対策(stackCooldownSeconds): サーバーとの通信が詰まると、複数ブロック分の破壊確定が
 * 一瞬(数十〜数百ms)でまとめて届き、見た目上「一発掘った」だけなのにタイマーが2〜3本一気に
 * 積まれてしまう実機事例があった。直前のタイマーからこの秒数以内の新規破壊は「同じ一発の
 * ラグによる遅延通知」とみなし、新しいタイマーを積まずに無視する。座標ベースの重複判定は
 * 「掘り損なって同じ座標をもう一度掘る」正当なケースまで潰してしまうため採用しない。
 */
public class BreakTimer extends SeichiModule implements DraggableHud {

    private static int colorJade() { return Theme.rgbOpaque(); }
    // 設定時間(freezeSeconds)が経過して間に合わなかった時の色(濃い赤)
    private static final int COLOR_TIMEOUT_RED = 0xFFFF0000;
    // スキルクールダウン完了音(hit arrow)が鳴った時の色(薄い赤、タイムアウトと区別する)
    private static final int COLOR_SKILL_LIGHT_RED = 0xFFFF6666;
    private static final long FADE_DURATION = 1000;
    private static final int LINE_GAP = 2;
    // predictCountdownの予測表示(通常表示の右に添える分)の色と間隔
    private static final int COLOR_PREDICT = 0xFFAAAAAA;
    private static final int PREDICT_GAP = 4;

    // hudX/hudY が AUTO のままなら、画面中央下に自動配置する(ドラッグすると具体的な座標に切り替わる)
    private static final int AUTO = Integer.MIN_VALUE;
    private static final String WIDTH_SAMPLE_TEXT = "00.00s";

    public IntSetting freezeSeconds = new IntSetting("freezeSeconds", 10, 1, 15);
    public BoolSetting skillCooldown = new BoolSetting("skillCooldown", true);
    // skillCooldownで色が薄赤(=クールダウン完了)に変わった瞬間、そこで数字を止めてすぐフェードアウト
    // させる(freezeSecondsのタイムアウト待ちをせず、クールダウン完了と同時に消える演出になる)。
    public BoolSetting timerStop = new BoolSetting("timerStop", false);
    public IntSetting maxTimers = new IntSetting("maxTimers", 6, 1, 10);
    public IntSetting stackCooldownSeconds = new IntSetting("stackCooldownSeconds", 2, 0, 5);
    // 前回実際に完了音が鳴るまでにかかった時間を基準に、鳴るまでの残り時間を負の数(-2.33s等)で
    // 予測表示する。まだ基準値が無い(セッション中一度も完了音を確認していない)間は無効。
    public BoolSetting predictCountdown = new BoolSetting("predictCountdown", true);
    public IntSetting hudX = new IntSetting("hudX", AUTO);
    public IntSetting hudY = new IntSetting("hudY", AUTO);

    private static class TimerEntry {
        long breakTime;
        boolean arrowHit = false;
        // timerStop用: 止まった瞬間の経過時間(ms)と、止まった時刻。-1は「まだ止まっていない」。
        long stoppedAtElapsed = -1;
        long stopStartTime = 0;
        // 積み位置が変わった時に滑らかにスライドさせるための現在描画Y座標。NaNは「まだ未配置」。
        float animY = Float.NaN;
    }

    // 古い順(index 0が一番上=一番古い)。新しいタイマーは末尾(下)に積む。
    private final List<TimerEntry> timers = new ArrayList<>();
    private static final float ANIM_SPEED = 12.0f;
    private long lastAnimTime = System.currentTimeMillis();

    // 直近でattackBlock/updateBlockBreakingProgressが対象にしていた座標(ClientWorldMixinとの
    // 突き合わせ用)。採掘対象が変わるたびClientPlayerInteractionManagerMixinから更新される。
    private BlockPos activeTargetPos = null;

    // 前回、完了音が鳴るまでに実際にかかった時間(ms)。-1はまだ未計測。predictCountdown用の基準値。
    private long lastConfirmedDurationMs = -1;

    /** Mixinから参照するためのインスタンス(ModuleManager登録時に生成される)。 */
    public static BreakTimer instance;

    public BreakTimer() {
        super("BreakTimer", "Measures the interval between block breaks.");
        instance = this;
    }

    // ClientPlayerInteractionManagerMixin / ClientWorldMixin から呼ばれる
    public void onBlockBroken() {
        if (!isActive()) return;
        long now = System.currentTimeMillis();
        pruneExpired(now);

        if (!timers.isEmpty()) {
            TimerEntry last = timers.get(timers.size() - 1);
            long cooldown = stackCooldownSeconds.getValue() * 1000L;
            if (now - last.breakTime < cooldown) return;
        }

        TimerEntry entry = new TimerEntry();
        entry.breakTime = now;
        timers.add(entry);
        while (timers.size() > maxTimers.getValue()) {
            timers.remove(0);
        }
    }

    // ClientPlayerInteractionManagerMixin から呼ばれる(attackBlock/updateBlockBreakingProgressの度に更新)
    public void onTargetPos(BlockPos pos) {
        if (!isActive()) return;
        this.activeTargetPos = pos;
    }

    // ClientWorldMixin から呼ばれる: posの状態が固体→空気に変わった
    public void onBlockTurnedToAir(BlockPos pos) {
        if (!isActive()) return;
        if (activeTargetPos != null && activeTargetPos.equals(pos)) {
            onBlockBroken();
        }
    }

    // SoundManagerMixin から呼ばれる(entity.arrow.hit_player 再生時)。
    // どのタイマーに対応する完了音かは区別できないため、一番古い未確定タイマーを確定させる。
    public void onArrowHitPlayer() {
        if (!isActive()) return;
        long now = System.currentTimeMillis();
        for (TimerEntry e : timers) {
            if (!e.arrowHit) {
                lastConfirmedDurationMs = now - e.breakTime;
                if (timerStop.getValue()) {
                    e.stoppedAtElapsed = now - e.breakTime;
                    e.stopStartTime = now;
                }
                e.arrowHit = true;
                break;
            }
        }
    }

    private boolean isExpired(TimerEntry e, long now) {
        boolean stopped = timerStop.getValue() && e.stoppedAtElapsed >= 0;
        long overtime;
        if (stopped) {
            overtime = now - e.stopStartTime;
        } else {
            long freezeAt = freezeSeconds.getValue() * 1000L;
            long elapsed = now - e.breakTime;
            overtime = elapsed - freezeAt;
        }
        return overtime > FADE_DURATION;
    }

    private void pruneExpired(long now) {
        timers.removeIf(e -> isExpired(e, now));
    }

    private int resolveX(int screenWidth, int textWidth) {
        return hudX.getValue() == AUTO ? (screenWidth / 2) - (textWidth / 2) : hudX.getValue();
    }

    private int resolveY(int screenHeight) {
        // バニラのTitle/Subtitle(InGameHud)は画面中央からtitle=-40px〜-4px、subtitle=+10px〜+28pxの
        // 範囲に描かれる(4倍/2倍スケール込みで実ソースから逆算)。+15だとsubtitleの帯と被るため、
        // その下に十分クリアランスを取った位置にする。
        return hudY.getValue() == AUTO ? (screenHeight / 2) + 35 : hudY.getValue();
    }

    @Override
    public void onRenderHUD(jp.koppepan.nekomod.util.DrawContext context, int screenWidth, int screenHeight) {
        if (!isActive()) return;
        long now = System.currentTimeMillis();
        pruneExpired(now);

        if (timers.isEmpty()) {
            // タイマー非表示中でもHudEditorを開いていればドラッグで位置決めできるよう、薄く仮表示する
            if (mc.currentScreen instanceof HudEditorScreen) {
                int textWidth = Fonts.width(mc.textRenderer, WIDTH_SAMPLE_TEXT);
                Fonts.drawText(context, mc.textRenderer, WIDTH_SAMPLE_TEXT,
                        resolveX(screenWidth, textWidth), resolveY(screenHeight), withAlpha(colorJade(), 0.35f));
            }
            return;
        }

        int lineHeight = Fonts.height(mc.textRenderer) + LINE_GAP;
        int baseY = resolveY(screenHeight);

        float delta = Math.min((now - lastAnimTime) / 1000f, 0.1f);
        lastAnimTime = now;

        for (int i = 0; i < timers.size(); i++) {
            TimerEntry e = timers.get(i);
            float target = baseY + i * lineHeight;
            if (Float.isNaN(e.animY)) {
                e.animY = target;
            } else {
                e.animY += (target - e.animY) * ANIM_SPEED * delta;
            }
            renderEntry(context, e, now, screenWidth, Math.round(e.animY));
        }
    }

    private void renderEntry(jp.koppepan.nekomod.util.DrawContext context, TimerEntry e, long now, int screenWidth, int y) {
        boolean stopped = timerStop.getValue() && e.stoppedAtElapsed >= 0;
        long displayElapsed;
        long overtime;
        if (stopped) {
            // 止まった瞬間の数字で固定し、その瞬間からすぐフェードアウトを始める
            // (freezeSecondsのタイムアウト待ちはしない)。
            displayElapsed = e.stoppedAtElapsed;
            overtime = now - e.stopStartTime;
        } else {
            long freezeAt = freezeSeconds.getValue() * 1000L;
            long elapsed = now - e.breakTime;
            overtime = elapsed - freezeAt;
            // 設定秒数経過後は表示をそこで止め、そこからフェードアウトさせる
            displayElapsed = Math.min(elapsed, freezeAt);
        }

        float alpha = overtime > 0 ? 1.0f - (overtime / (float) FADE_DURATION) : 1.0f;

        int baseColor = colorJade();
        if (skillCooldown.getValue()) {
            if (!stopped && overtime > 0) {
                baseColor = COLOR_TIMEOUT_RED;
            } else if (e.arrowHit) {
                baseColor = COLOR_SKILL_LIGHT_RED;
            }
        }
        int color = withAlpha(baseColor, alpha);

        String timeText = String.format("%.2fs", displayElapsed / 1000.0f);
        int textWidth = Fonts.width(mc.textRenderer, timeText);

        // 前回の実測時間を基準にした、鳴るまでの残り予測(-2.33s等)。通常表示の右に添える。
        // 基準時間を超えたら0を跨いで正の数(遅延)になる。確定後も消さず、通常表示と同じ
        // タイミング(このタイマー自体の消滅時)でまとめて消える。timerStopでstoppedになったら
        // 通常表示と同様にその瞬間のelapsedで止める(stoppedAtElapsedを使う)。
        String predictText = null;
        if (predictCountdown.getValue() && lastConfirmedDurationMs >= 0) {
            long elapsedForPredict = stopped ? e.stoppedAtElapsed : (now - e.breakTime);
            long diff = elapsedForPredict - lastConfirmedDurationMs;
            predictText = String.format("%.2fs", diff / 1000.0f);
        }
        int predictWidth = predictText != null ? Fonts.width(mc.textRenderer, predictText) : 0;
        int totalWidth = predictText != null ? textWidth + PREDICT_GAP + predictWidth : textWidth;

        int x = resolveX(screenWidth, totalWidth);
        Fonts.drawText(context, mc.textRenderer, timeText, x, y, color);
        if (predictText != null) {
            int predictColor = withAlpha(COLOR_PREDICT, alpha);
            Fonts.drawText(context, mc.textRenderer, predictText, x + textWidth + PREDICT_GAP, y, predictColor);
        }
    }

    @Override
    public int getHudX(int screenWidth, int screenHeight) {
        return resolveX(screenWidth, Fonts.width(mc.textRenderer, WIDTH_SAMPLE_TEXT));
    }

    @Override
    public int getHudY(int screenWidth, int screenHeight) {
        return resolveY(screenHeight);
    }

    @Override
    public int getHudWidth() { return Fonts.width(mc.textRenderer, WIDTH_SAMPLE_TEXT); }

    @Override
    public int getHudHeight() {
        int lineHeight = Fonts.height(mc.textRenderer) + LINE_GAP;
        return lineHeight * Math.max(1, timers.size());
    }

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
        return Arrays.asList(freezeSeconds, skillCooldown, timerStop, maxTimers, stackCooldownSeconds,
                predictCountdown, hudX, hudY);
    }

    /**
     * TextRenderer.tweakTransparency() は色のアルファ上位6bitが0(=alpha 0〜3)だと
     * 「無指定」とみなして強制的に不透明にしてしまう(色 & 0xFC000000 == 0 のチェック)。
     * フェードアウトの終盤でこの範囲に入ると一瞬フルカラーでちらつくため、最低でも4は残す。
     */
    private static int withAlpha(int color, float alpha) {
        int a = Math.max(4, Math.min(255, (int) (alpha * 255)));
        return (a << 24) | (color & 0xFFFFFF);
    }
}
