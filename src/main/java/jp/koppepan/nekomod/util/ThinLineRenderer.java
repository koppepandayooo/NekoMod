package jp.koppepan.nekomod.util;

import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;

/** 線・塗りつぶし描画用レイヤー。throughWalls版はデプステスト無効で壁越しに見える。 */
public final class ThinLineRenderer {
    private static final Map<Float, RenderType> ESP_CACHE = new HashMap<>();
    private static RenderType fillLayer;
    private static RenderType fillEspLayer;
    private static volatile Method ofMethod;

    private ThinLineRenderer() {}

    public static RenderType getLayer(float width) {
        return RenderTypes.linesTranslucent();
    }

    public static RenderType getEspLayer(float width) {
        RenderType cached = ESP_CACHE.get(width);
        if (cached != null) return cached;
        try {
            RenderType built = buildEsp(width);
            ESP_CACHE.put(width, built);
            return built;
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("ESP描画レイヤーを作成できませんでした", e);
        }
    }

    private static RenderType buildEsp(float width) throws ReflectiveOperationException {
        String name = "esp_lines_" + Math.round(width * 10);
        RenderSetup setup = RenderSetup.builder(staged(name, true, () -> RenderPipeline.builder(linesSnippet())
                .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false)))).createRenderSetup();
        return (RenderType) resolveOfMethod().invoke(null,
                "nekomod_esp_lines_" + Math.round(width * 10), setup);
    }

    /** ブロック全体を塗りつぶす用、深度テストは通常通り。 */
    public static RenderType getFillLayer() {
        RenderType cached = fillLayer;
        if (cached != null) return cached;
        RenderSetup setup = RenderSetup.builder(staged("fill_quads", false,
                () -> RenderPipeline.builder(debugFilledSnippet()))).createRenderSetup();
        RenderType built = RenderType.create("nekomod_fill_quads", setup);
        fillLayer = built;
        return built;
    }

    /** getFillLayer()のthroughWalls版。 */
    public static RenderType getFillEspLayer() {
        RenderType cached = fillEspLayer;
        if (cached != null) return cached;
        RenderSetup setup = RenderSetup.builder(staged("fill_quads_esp", true,
                () -> RenderPipeline.builder(debugFilledSnippet())
                        .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false)))).createRenderSetup();
        RenderType built = RenderType.create("nekomod_fill_quads_esp", setup);
        fillEspLayer = built;
        return built;
    }

    // 26.4で共有snippetが削除されたため、26.3のLINES_SNIPPET/DEBUG_FILLED_SNIPPETを再構築する
    private static RenderPipeline.Snippet linesSnippet() {
        return RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
                .withVertexShader("core/rendertype_lines")
                .withFragmentShader("core/rendertype_lines")
                .withCull(false)
                .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR_NORMAL_LINE_WIDTH)
                .withPrimitiveTopology(PrimitiveTopology.LINES)
                .withDepthStencilState(DepthStencilState.DEFAULT)
                .buildSnippet();
    }

    private static RenderPipeline.Snippet debugFilledSnippet() {
        return RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
                .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                .withVertexShader("core/position_color")
                .withFragmentShader("core/position_color")
                .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
                .withCull(false)
                .buildSnippet();
    }

    // 26.4では半透明レイヤーにOIT各段階のパイプラインが要る
    private static Function<OitStage, RenderPipeline> staged(String name, boolean seeThrough,
                                                              Supplier<RenderPipeline.Builder> base) {
        Map<OitStage, RenderPipeline> cache = new HashMap<>();
        RenderPipeline nonOit = base.get()
                .withLocation(Identifier.fromNamespaceAndPath("nekomod", name)).build();
        return stage -> {
            if (stage == null) return nonOit;
            return cache.computeIfAbsent(stage, st -> {
                RenderPipeline.Builder builder = base.get();
                builder.withUnusedColorTargetState(0);
                builder.withSnippet(switch (st) {
                    case DEPTH_BOUNDS -> RenderPipelines.OIT_DEPTH_BOUNDS_SNIPPET;
                    case TRANSMITTANCE -> RenderPipelines.OIT_TRANSMITTANCE_SNIPPET;
                    case ACCUMULATE -> RenderPipelines.OIT_ACCUMULATE_SNIPPET;
                });
                if (seeThrough) {
                    builder.withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false));
                }
                return builder.withLocation(Identifier.fromNamespaceAndPath("nekomod",
                        "oit_" + st.name().toLowerCase() + "_" + name)).build();
            });
        };
    }

    private static Method resolveOfMethod() throws ReflectiveOperationException {
        Method cached = ofMethod;
        if (cached != null) return cached;
        for (Method candidate : RenderType.class.getDeclaredMethods()) {
            if (!java.lang.reflect.Modifier.isStatic(candidate.getModifiers())) continue;
            if (candidate.getReturnType() != RenderType.class) continue;
            Class<?>[] params = candidate.getParameterTypes();
            if (params.length == 2 && params[0] == String.class && params[1] == RenderSetup.class) {
                candidate.setAccessible(true);
                ofMethod = candidate;
                return candidate;
            }
        }
        throw new NoSuchMethodException("対応する描画レイヤー作成メソッドが見つかりません");
    }
}
