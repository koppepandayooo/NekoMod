package jp.koppepan.nekomod.util;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.OptionalDouble;

/**
 * バニラの RenderLayer.getLines() は太さを画面解像度から動的計算する仕様
 * (max(2.5, フレームバッファ幅 / 1920 * 2.5)px)になっており、常に太い線になってしまう。
 * ここでは太さを指定できる専用LINES RenderLayerを組み立てて、太さごとに使い回す。
 *
 * RenderLayer.of(...) はパッケージプライベート、RenderLayer.MultiPhaseParameters や
 * RenderPhase.LineWidth 等はprotectedで、通常のJavaコードからは触れない。
 * 同じパッケージにMixinを置く手も試したが、Mixinがそのパッケージ全体を「自分専用」とみなして
 * 無関係なvanillaクラスの読み込みまでブロックしてクラッシュしたため、ここではリフレクションで
 * 組み立てている(Minecraftはモジュールパスではなくクラスパス実行なのでsetAccessibleが通る)。
 *
 * クラス名/フィールド名/メソッド名は開発環境(Yarn = "named"名前空間、実際にそのクラス名で
 * ロードされる)と配布環境(intermediary、Yarn名は存在しない)で異なる文字列になる。
 * 以前はここをYarn名の文字列決め打ちにしていたため、gradle runClient(開発環境)では動くのに
 * 実際に配布したjarをMinecraft本体で動かすとClassNotFoundExceptionで落ちていた(実機で確認済み)
 * ― remapJarはバイトコード上の通常の参照(型・フィールド・メソッド参照)はリマップするが、
 * Class.forName等に渡す文字列リテラルまではリマップしないため。
 * FabricLoaderのMappingResolverで実行時に変換する案も試したが、配布環境ではYarn("named")の
 * 対応データ自体がロードされておらず変換が効かなかった(Yarnマッピングはビルド時にLoomが使う
 * だけのデータで、配布先には同梱されないため)。そのため、Yarn名/intermediary名の両方を
 * ソースにそのまま持たせておき、FabricLoader#isDevelopmentEnvironment()で環境を判定して
 * その場で出し分ける方式にしている(intermediary名はYarn 1.18.2+build.4のマッピングファイルを
 * 直接確認して調べたもの)。
 *
 * BlockHighlightの塗りつぶし・壁越し表示用に、壁越しの線(getEspLayer)・塗りつぶし(getFillLayer)・
 * 壁越しの塗りつぶし(getFillEspLayer)も同じ方法で組み立てる(
 * 追加分のintermediary名もYarn 1.18.2+build.4のmappings.tinyで確認済み)。壁越しはデプステストを常に通す
 * (ALWAYS_DEPTH_TEST)。塗りつぶしは半透明の四角形で、奥のものが隠れないよう深度は書かない(COLOR_MASK)。
 */
public final class ThinLineRenderer {
    private static final Map<Float, RenderLayer> CACHE = new HashMap<>();
    private static final Map<Float, RenderLayer> ESP_CACHE = new HashMap<>();
    private static RenderLayer fillLayer, fillEspLayer;
    private static final boolean DEV = FabricLoader.getInstance().isDevelopmentEnvironment();

    private ThinLineRenderer() {}

    public static RenderLayer getLayer() {
        return getLayer(1.0f);
    }

    public static RenderLayer getLayer(float width) {
        RenderLayer cached = CACHE.get(width);
        if (cached != null) return cached;

        try {
            RenderLayer built = build(width, false);
            CACHE.put(width, built);
            return built;
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Failed to build thin-line RenderLayer", e);
        }
    }

    /** getLayer(width)の壁越し版(ブロックに隠れる部分も見える)。 */
    public static RenderLayer getEspLayer(float width) {
        RenderLayer cached = ESP_CACHE.get(width);
        if (cached != null) return cached;

        try {
            RenderLayer built = build(width, true);
            ESP_CACHE.put(width, built);
            return built;
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Failed to build through-walls line RenderLayer", e);
        }
    }

    /** 半透明の塗りつぶし(POSITION_COLORの四角形)。 */
    public static RenderLayer getFillLayer() {
        if (fillLayer != null) return fillLayer;
        try {
            fillLayer = buildFill(false);
            return fillLayer;
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Failed to build fill RenderLayer", e);
        }
    }

    /** getFillLayer()の壁越し版。 */
    public static RenderLayer getFillEspLayer() {
        if (fillEspLayer != null) return fillEspLayer;
        try {
            fillEspLayer = buildFill(true);
            return fillEspLayer;
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Failed to build through-walls fill RenderLayer", e);
        }
    }

    private static String name(String named, String intermediary) {
        return DEV ? named : intermediary;
    }

    private static RenderLayer build(float width, boolean throughWalls) throws ReflectiveOperationException {
        Class<?> renderPhaseClass = Class.forName(
                name("net.minecraft.client.render.RenderPhase", "net.minecraft.class_4668"));
        Class<?> lineWidthClass = Class.forName(
                name("net.minecraft.client.render.RenderPhase$LineWidth", "net.minecraft.class_4668$class_4677"));
        Class<?> multiPhaseParamsClass = Class.forName(
                name("net.minecraft.client.render.RenderLayer$MultiPhaseParameters", "net.minecraft.class_1921$class_4688"));
        Class<?> builderClass = Class.forName(
                name("net.minecraft.client.render.RenderLayer$MultiPhaseParameters$Builder", "net.minecraft.class_1921$class_4688$class_4689"));

        Object shader = getStatic(renderPhaseClass, name("LINES_SHADER", "field_29433"));
        Object transparency = getStatic(renderPhaseClass, name("TRANSLUCENT_TRANSPARENCY", "field_21370"));
        Object cull = getStatic(renderPhaseClass, name("DISABLE_CULLING", "field_21345"));
        Object writeMask = getStatic(renderPhaseClass, name("ALL_MASK", "field_21349"));
        Object layering = getStatic(renderPhaseClass, name("VIEW_OFFSET_Z_LAYERING", "field_22241"));
        Object target = getStatic(renderPhaseClass, name("ITEM_TARGET", "field_25643"));

        Constructor<?> lineWidthCtor = lineWidthClass.getDeclaredConstructor(OptionalDouble.class);
        lineWidthCtor.setAccessible(true);
        Object lineWidth = lineWidthCtor.newInstance(OptionalDouble.of((double) width));

        Method builderMethod = multiPhaseParamsClass.getDeclaredMethod(name("builder", "method_23598"));
        builderMethod.setAccessible(true);
        Object builder = builderMethod.invoke(null);

        builder = invokeNamed(builderClass, builder, name("shader", "method_34578"), shader);
        builder = invokeNamed(builderClass, builder, name("lineWidth", "method_23609"), lineWidth);
        builder = invokeNamed(builderClass, builder, name("layering", "method_23607"), layering);
        builder = invokeNamed(builderClass, builder, name("transparency", "method_23615"), transparency);
        builder = invokeNamed(builderClass, builder, name("target", "method_23610"), target);
        builder = invokeNamed(builderClass, builder, name("writeMaskState", "method_23616"), writeMask);
        builder = invokeNamed(builderClass, builder, name("cull", "method_23603"), cull);
        if (throughWalls) {
            Object always = getStatic(renderPhaseClass, name("ALWAYS_DEPTH_TEST", "field_21346"));
            builder = invokeNamed(builderClass, builder, name("depthTest", "method_23604"), always);
        }

        Method buildMethod = builderClass.getDeclaredMethod(name("build", "method_23617"), boolean.class);
        buildMethod.setAccessible(true);
        Object phases = buildMethod.invoke(builder, false);

        String layerName = (throughWalls ? "nekomod_thin_lines_esp_" : "nekomod_thin_lines_") + Math.round(width * 10);
        return of(layerName, VertexFormats.LINES, VertexFormat.DrawMode.LINES, phases, multiPhaseParamsClass);
    }

    private static RenderLayer buildFill(boolean throughWalls) throws ReflectiveOperationException {
        Class<?> renderPhaseClass = Class.forName(
                name("net.minecraft.client.render.RenderPhase", "net.minecraft.class_4668"));
        Class<?> multiPhaseParamsClass = Class.forName(
                name("net.minecraft.client.render.RenderLayer$MultiPhaseParameters", "net.minecraft.class_1921$class_4688"));
        Class<?> builderClass = Class.forName(
                name("net.minecraft.client.render.RenderLayer$MultiPhaseParameters$Builder", "net.minecraft.class_1921$class_4688$class_4689"));

        Object shader = getStatic(renderPhaseClass, name("COLOR_SHADER", "field_29442"));
        Object transparency = getStatic(renderPhaseClass, name("TRANSLUCENT_TRANSPARENCY", "field_21370"));
        Object cull = getStatic(renderPhaseClass, name("DISABLE_CULLING", "field_21345"));
        Object writeMask = getStatic(renderPhaseClass, name("COLOR_MASK", "field_21350"));
        Object layering = getStatic(renderPhaseClass, name("VIEW_OFFSET_Z_LAYERING", "field_22241"));
        Object target = getStatic(renderPhaseClass, name("ITEM_TARGET", "field_25643"));

        Method builderMethod = multiPhaseParamsClass.getDeclaredMethod(name("builder", "method_23598"));
        builderMethod.setAccessible(true);
        Object builder = builderMethod.invoke(null);

        builder = invokeNamed(builderClass, builder, name("shader", "method_34578"), shader);
        builder = invokeNamed(builderClass, builder, name("layering", "method_23607"), layering);
        builder = invokeNamed(builderClass, builder, name("transparency", "method_23615"), transparency);
        builder = invokeNamed(builderClass, builder, name("target", "method_23610"), target);
        builder = invokeNamed(builderClass, builder, name("writeMaskState", "method_23616"), writeMask);
        builder = invokeNamed(builderClass, builder, name("cull", "method_23603"), cull);
        if (throughWalls) {
            Object always = getStatic(renderPhaseClass, name("ALWAYS_DEPTH_TEST", "field_21346"));
            builder = invokeNamed(builderClass, builder, name("depthTest", "method_23604"), always);
        }

        Method buildMethod = builderClass.getDeclaredMethod(name("build", "method_23617"), boolean.class);
        buildMethod.setAccessible(true);
        Object phases = buildMethod.invoke(builder, false);

        String layerName = throughWalls ? "nekomod_fill_quads_esp" : "nekomod_fill_quads";
        return of(layerName, VertexFormats.POSITION_COLOR, VertexFormat.DrawMode.QUADS, phases, multiPhaseParamsClass);
    }

    private static RenderLayer of(String layerName, VertexFormat format, VertexFormat.DrawMode mode, Object phases,
                                  Class<?> multiPhaseParamsClass) throws ReflectiveOperationException {
        Method ofMethod = RenderLayer.class.getDeclaredMethod(name("of", "method_24048"),
                String.class, VertexFormat.class, VertexFormat.DrawMode.class, int.class, multiPhaseParamsClass);
        ofMethod.setAccessible(true);
        return (RenderLayer) ofMethod.invoke(null, layerName, format, mode, 256, phases);
    }

    private static Object getStatic(Class<?> clazz, String fieldName) throws ReflectiveOperationException {
        Field field = clazz.getDeclaredField(fieldName);
        field.setAccessible(true);
        return field.get(null);
    }

    /** 引数1つのメソッドを名前だけで探して呼び出す(protected型のパラメータを型名で書けないため)。 */
    private static Object invokeNamed(Class<?> clazz, Object instance, String methodName, Object arg) throws ReflectiveOperationException {
        for (Method m : clazz.getDeclaredMethods()) {
            if (m.getName().equals(methodName) && m.getParameterCount() == 1) {
                m.setAccessible(true);
                return m.invoke(instance, arg);
            }
        }
        throw new NoSuchMethodException(methodName);
    }
}
