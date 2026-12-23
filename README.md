# NekoMod

Minecraft (Fabric) 向けのクライアントModです。
ClickGUIとHUDエディタを備えた、軽量なユーティリティModを目指しています。
チート系の機能は入っていません。

## 対応バージョン

各ブランチが対応バージョンです（例: `26.4`、`1.18.2`）。
新しいバージョンへの対応はブランチを追加していく形にしています。

## 機能

- ClickGUI / HUDエディタ（ドラッグで配置変更）
- HUD: Watermark、ArrayList、Keystrokes、ArmorHud、Information、Scoreboard、PlayerViewer
- Render: Fullbright、Zoom、BlockHighlight、Ambience、NoRender、BreadCrumbs、PlayerModel、SkinChanger、Cape（自分の画面だけマント変更）
- Client: Interface、Chat、Notification、Font、DiscordRPC
- 整地サーバー向けモジュール（`1.18.2` ブランチのみ）

## ダウンロード

[Releases](https://github.com/koppepandayooo/NekoMod/releases) から、使いたいMinecraftバージョン用のjarをダウンロードしてください。
ウェブサイト: https://koppepandayooo.github.io/koppepandayo/nekomod/

## 使い方

1. Fabric LoaderとFabric APIを入れる
2. ダウンロードしたjarを `mods` フォルダに入れる
3. ゲーム内で `K` キーを押すとClickGUIが開く
4. モジュールを左クリックでON/OFF、右クリックで設定を開く
5. HUDの配置はHUDエディタでドラッグして変更できる

## アドオン

NekoMod本体にチート系モジュールはありません。機能は別Modのアドオンとして追加できます。
`jp.koppepan.nekomod.api.NekoAddon` を実装し、`fabric.mod.json` の `nekomod` エントリポイントに登録してください。

## ビルド

```
./gradlew build
```

開発時はIDEから `runClient` で起動できます。

## 取得元・参考元

- ウィンドウアイコンの差し替え方式（`util/WindowIcon.java`）: Autism-Client の `AutismWindowBranding` を参考にした。

## ライセンス

GPL-3.0。[LICENSE](LICENSE) を見てください。
