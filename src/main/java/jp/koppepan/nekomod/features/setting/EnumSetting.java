package jp.koppepan.nekomod.features.setting;

import com.google.gson.JsonObject;

/**
 * 固定の選択肢を左右クリックで順に切り替える設定(旧ChoiceSettingを置き換え)。
 * モジュール側はStringの定数配列ではなく本物のJava enumを持ち、その値をそのまま扱える。
 *
 * 表示名/保存名にはenum定数のname()ではなくId.saveId()を使う。理由: "1.7"のようにJavaの
 * 識別子にできない表示文字列を設定ファイルに保存したいケースがあるため、
 * 定数名(識別子)と保存/表示文字列を分離できるようにしてある。
 */
public class EnumSetting<E extends Enum<E> & EnumSetting.Id> extends Setting<E> {
    public interface Id {
        String saveId();
    }

    private final E[] options;

    public EnumSetting(String name, E defaultValue) {
        super(name, defaultValue);
        this.options = defaultValue.getDeclaringClass().getEnumConstants();
    }

    /** 列挙型の一部だけを選択肢にしたい場合(例: ColorSettingのGlobalを除いたStatic/Gradientのみ)。 */
    @SafeVarargs
    public EnumSetting(String name, E defaultValue, E... options) {
        super(name, defaultValue);
        this.options = options;
    }

    public E[] getOptions() {
        return options;
    }

    public E next() {
        return shift(1);
    }

    public E previous() {
        return shift(-1);
    }

    /**
     * 選択肢をA-Z(大文字小文字無視)で並べた時の、その位置に来る本来のインデックス。
     * ClickGUIのドロップダウンの表示順であり、左右クリックで巡回する順でもある
     * (一覧の並びとクリックで進む順が食い違わないよう、UI側は必ずこちらを使う)。
     * enum本来の宣言順(=next()/previous()や保存形式)は変えない。
     */
    public int[] displayOrder() {
        Integer[] boxed = new Integer[options.length];
        for (int i = 0; i < options.length; i++) boxed[i] = i;
        java.util.Arrays.sort(boxed, (a, b) -> options[a].toString().compareToIgnoreCase(options[b].toString()));
        int[] order = new int[options.length];
        for (int i = 0; i < options.length; i++) order[i] = boxed[i];
        return order;
    }

    /** displayOrder()の並びで1つ次(delta=1)/前(delta=-1)の値。 */
    public E shiftInDisplayOrder(int delta) {
        int[] order = displayOrder();
        E current = getValue();
        int slot = 0;
        for (int i = 0; i < order.length; i++) {
            if (options[order[i]] == current) { slot = i; break; }
        }
        int next = Math.floorMod(slot + delta, order.length);
        return options[order[next]];
    }

    private E shift(int delta) {
        E current = getValue();
        int i = 0;
        for (int idx = 0; idx < options.length; idx++) {
            if (options[idx] == current) { i = idx; break; }
        }
        return options[(i + delta + options.length) % options.length];
    }

    @Override
    public void save(JsonObject json) {
        json.addProperty(getName(), getValue().saveId());
    }

    @Override
    public void load(JsonObject json) {
        if (!json.has(getName())) return;
        String id = json.get(getName()).getAsString();
        for (E e : options) {
            if (e.saveId().equals(id)) {
                setValue(e);
                return;
            }
        }
    }
}
