package jp.koppepan.nekomod.features.gui.rows;

import java.util.HashMap;
import java.util.Map;

/**
 * あるSetting(または展開状態管理用のキー)の入れ子行の折りたたみ度(0.0=収納済み〜1.0=完全展開)を
 * 計算する。getExpandProgress()と同じ考え方だが、対象がSetからではなく単一の値そのものなので、
 * 呼び出しのたびに前回値と比較して変化を検知し、変化した瞬間だけアニメーション開始時刻を記録する。
 * keyはSettingインスタンス自身、またはColorSettingインスタンス(サブパネル展開状態用)など、
 * 呼び出し側が一意に区別できるものであれば何でもよい。
 * ClickGUIScreen/HudEditorScreenの両方で同じロジックだったため、画面1つにつき1インスタンス
 * 持たせる共有クラスとして切り出した。
 */
public final class RevealAnimator {
    private final long durationMs;
    private final Map<Object, Boolean> lastValue = new HashMap<>();
    private final Map<Object, Long> animStart = new HashMap<>();

    public RevealAnimator(long durationMs) {
        this.durationMs = durationMs;
    }

    public float progress(Object key, boolean target) {
        Boolean last = lastValue.get(key);
        if (last == null) {
            // 初回表示時はアニメーションなしで即座に現在の状態を反映する
            lastValue.put(key, target);
        } else if (last != target) {
            lastValue.put(key, target);
            animStart.put(key, System.currentTimeMillis());
        }
        Long start = animStart.get(key);
        if (start == null) return target ? 1f : 0f;
        long elapsed = System.currentTimeMillis() - start;
        float t = Math.min(1f, elapsed / (float) durationMs);
        return target ? t : 1f - t;
    }
}
