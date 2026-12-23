package jp.koppepan.nekomod.features.modules.client;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.ModuleCategory;
import jp.koppepan.nekomod.features.setting.BoolSetting;
import jp.koppepan.nekomod.features.setting.IntSetting;
import jp.koppepan.nekomod.features.setting.Setting;
import jp.koppepan.nekomod.features.setting.StringSetting;
import jp.koppepan.nekomod.util.FontScope;
import jp.koppepan.nekomod.util.FontSpec;

import java.util.Arrays;
import java.util.List;

/**
 * OSにインストール済みのTTFフォントでテキストを描画する設定(CustomFontRenderer参照、旧Interfaceモジュールの
 * font設定を移設)。モジュールのON/OFFがそのままカスタムフォントの有効/無効になる。
 * クラス名がFontModuleなのは、バニラのnet.minecraft.client.gui.Fontと紛らわしいため(モジュール名は"Font")。
 * 適用範囲(バニラのUI/ClickGUI/HUD)はチェックボックスで個別に切り替えられる(FontScope参照)。
 */
public class FontModule extends Module {

    // 初期値のメイリオはMicrosoftがVerdanaと組み合わせて使う前提で作った書体で、日本語もラテン文字も
    // 綺麗に出るためデフォルトにしている(Windows標準搭載)。
    private static final String DEFAULT_FONT = "メイリオ";

    public final StringSetting fontName = new StringSetting("fontName", DEFAULT_FONT);
    // レイアウト(行の高さ等)はバニラ基準の9pxで組まれているので、極端に大きくすると行からはみ出す。
    public final IntSetting fontSize = new IntSetting("fontSize", 9, 6, 14);
    public final BoolSetting fontBold = new BoolSetting("fontBold", false);
    public final BoolSetting fontItalic = new BoolSetting("fontItalic", false);
    // 文字ごとの送り幅への加算(論理ピクセル)。負で詰め、正で広げる。
    public final IntSetting fontSpacing = new IntSetting("fontSpacing", 0, -2, 4);
    public final BoolSetting fontAntialias = new BoolSetting("fontAntialias", true);
    public final BoolSetting fontShadow = new BoolSetting("fontShadow", true);
    // AWTのFontMetrics#getAscent()とMinecraft側フォントの基準がズレていて、そのままだと文字が
    // 少し下にずれて見えるため、見た目で微調整できるようスライダーにしてある(実機で追い込む前提)。
    public final IntSetting fontYOffset = new IntSetting("fontYOffset", -3, -10, 10);

    public final BoolSetting fontMinecraftUi = new BoolSetting("fontMinecraftUi", true);
    public final BoolSetting fontClickGui = new BoolSetting("fontClickGui", true);
    public final BoolSetting fontHud = new BoolSetting("fontHud", true);

    public FontModule() {
        super("Font", "Renders text with an installed system font, with per-area control.", ModuleCategory.CLIENT);
        setBindable(false); // Clientカテゴリでキー割り当てが要るのはClickGUIだけ
        this.setEnabled(true);
    }

    /** このスコープの文字にカスタムフォントを使うか(モジュールがOFFなら常にfalse)。 */
    public boolean appliesTo(FontScope scope) {
        if (!isEnabled()) return false;
        return switch (scope) {
            case MINECRAFT -> fontMinecraftUi.getValue();
            case CLICKGUI -> fontClickGui.getValue();
            case HUD -> fontHud.getValue();
        };
    }

    private FontSpec specCache;

    /** 現在の設定のスナップショット。空欄のフォント名は既定のメイリオに戻す。
     *  描画のたびに呼ばれるため、設定が変わっていない間は同じインスタンスを使い回す。 */
    public FontSpec spec() {
        String name = fontName.getValue();
        String effectiveName = (name == null || name.isBlank()) ? DEFAULT_FONT : name;
        FontSpec cached = specCache;
        if (cached != null
                && cached.name().equals(effectiveName)
                && cached.size() == fontSize.getValue()
                && cached.bold() == fontBold.getValue()
                && cached.italic() == fontItalic.getValue()
                && cached.antialias() == fontAntialias.getValue()
                && cached.spacing() == fontSpacing.getValue()
                && cached.shadow() == fontShadow.getValue()
                && cached.yOffset() == fontYOffset.getValue()) {
            return cached;
        }
        specCache = new FontSpec(effectiveName, fontSize.getValue(), fontBold.getValue(),
                fontItalic.getValue(), fontAntialias.getValue(), fontSpacing.getValue(),
                fontShadow.getValue(), fontYOffset.getValue());
        return specCache;
    }

    @Override
    protected List<Setting<?>> createSettings() {
        return Arrays.asList(fontName, fontSize, fontBold, fontItalic, fontSpacing, fontAntialias,
                fontShadow, fontYOffset, fontMinecraftUi, fontClickGui, fontHud);
    }
}
