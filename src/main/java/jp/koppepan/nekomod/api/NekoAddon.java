package jp.koppepan.nekomod.api;

/**
 * NekoModアドオンの入口。
 *
 * アドオン側のfabric.mod.jsonで、エントリポイント"nekomod"にこのインターフェースの
 * 実装クラスを指定する:
 * <pre>{@code
 * "entrypoints": {
 *   "nekomod": ["com.example.MyAddon"]
 * }
 * }</pre>
 *
 * onInitialize()は本体モジュールの登録後、設定ファイルの読み込み前に呼ばれる。
 * ここでModuleManager.INSTANCE.addModule(...)してモジュールを登録すること。
 * カテゴリを増やしたい場合はModuleCategory.register("combat", "Combat")のように登録する。
 *
 * 本体はチート系モジュールを含まない方針で、そういう機能はアドオン側に分離する。
 */
public interface NekoAddon {

    void onInitialize();

    /**
     * タイトル画面左下に出るクレジット行の上書き。null(デフォルト)の場合は
     * fabric.mod.jsonの名前・バージョン・作者から
     * 「<名前> <バージョン> by <作者>」を自動生成する。
     * 文字列を返すとその行がそのまま表示される。
     */
    default String getCredit() {
        return null;
    }
}
