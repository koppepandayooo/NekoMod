/*
 * This file is part of NekoMod.
 * Copyright (C) 2026 koppepandayo
 *
 * NekoMod is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * NekoMod is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with NekoMod.  If not, see <https://www.gnu.org/licenses/>.
 */
package jp.koppepan.nekomod.features.setting;

import com.google.gson.JsonObject;

import java.util.function.BooleanSupplier;

/**
 * モジュールが持つ「設定項目ひとつ分」を表す基底クラス。
 * 型ごとの具象クラス(BoolSetting/IntSetting/StringSetting/EnumSetting)を使う。
 *
 * 行の表示条件: 設定項目ごとに「いつGUIに表示するか」を条件式として持たせる。
 * 条件が未設定なら常時表示。条件が設定されていれば、GUIが描画のたびに
 * isVisible()で判定し、falseの行は描画もクリック判定も行わない。
 * これにより、例えば「モードがFILEのときだけファイルパス欄を出す」といった
 * 出し分けを、GUI側にモジュール固有の分岐を書かずに設定の宣言だけで表現できる。
 * 例: public StringSetting filePath = new StringSetting("filePath", "")
 *         .visible(() -> mode.getValue() == Mode.FILE);
 *
 * save/load: ConfigManagerは型ごとのinstanceof分岐を持たず、Settingごとに自分の
 * JSON表現を知っているこのメソッドを呼ぶだけにする。
 */
public abstract class Setting<T> {
    /** 表示条件が未設定のときに使う、常時表示を表す条件。 */
    private static final BooleanSupplier ALWAYS_SHOWN = () -> true;

    private final String name;
    private T value;
    private final T defaultValue;
    private BooleanSupplier showWhen = ALWAYS_SHOWN;
    private FeatureSetting parentFeature;

    protected Setting(String name, T defaultValue) {
        this.name = name;
        this.value = defaultValue;
        this.defaultValue = defaultValue;
    }

    public String getName() {
        return name;
    }

    public T getValue() {
        return value;
    }

    public void setValue(T value) {
        this.value = value;
    }

    public void resetToDefault() {
        this.value = defaultValue;
    }

    /**
     * この設定行を表示する条件を設定する。nullを渡すと常時表示に戻る。
     * 宣言側でチェーンできるよう、自分自身を返す。
     */
    @SuppressWarnings("unchecked")
    public <S extends Setting<T>> S visible(BooleanSupplier condition) {
        this.showWhen = condition != null ? condition : ALWAYS_SHOWN;
        return (S) this;
    }

    /** 現在の状態でこの設定行を表示すべきかどうか。 */
    public boolean isVisible() {
        return showWhen.getAsBoolean();
    }

    @SuppressWarnings("unchecked")
    public <S extends Setting<T>> S childOf(FeatureSetting parentFeature) {
        this.parentFeature = parentFeature;
        return (S) this;
    }

    public FeatureSetting getParentFeature() {
        return parentFeature;
    }

    /** trueなら他のSettingに従属して現れ消えする行(GUI側で、直前の行との仕切り線を省く判断に使う)。 */
    public boolean hasVisibilityDependency() {
        return showWhen != ALWAYS_SHOWN || parentFeature != null;
    }

    public abstract void save(JsonObject json);

    public abstract void load(JsonObject json);
}
