package jp.koppepan.nekomod.mixin;

import jp.koppepan.nekomod.util.ScalableModelPart;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * PlayerModelの頭スケール用。1.18.2のModelPartにはスケール用フィールドが無いため、
 * render()の前後でピボット中心にMatrixStackを拡大縮小して代用する(子パーツにも効く)。
 * スケールは共有モデルに残るため、BipedEntityModelMixinが対象外でも毎フレーム1.0を書き戻す。
 */
@Mixin(ModelPart.class)
public class ModelPartMixin implements ScalableModelPart {

    @Shadow public float pivotX;
    @Shadow public float pivotY;
    @Shadow public float pivotZ;

    @Unique private float nekomod$scale = 1.0f;
    @Unique private boolean nekomod$pushed = false;

    @Override
    public void nekomod$setScale(float scale) {
        this.nekomod$scale = scale;
    }

    @Inject(method = "render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumer;IIFFFF)V",
            at = @At("HEAD"))
    private void nekomod$scaleBegin(MatrixStack matrices, VertexConsumer vertices, int light, int overlay,
                                    float red, float green, float blue, float alpha, CallbackInfo ci) {
        nekomod$pushed = nekomod$scale != 1.0f;
        if (!nekomod$pushed) return;
        matrices.push();
        matrices.translate(pivotX / 16.0f, pivotY / 16.0f, pivotZ / 16.0f);
        matrices.scale(nekomod$scale, nekomod$scale, nekomod$scale);
        matrices.translate(-pivotX / 16.0f, -pivotY / 16.0f, -pivotZ / 16.0f);
    }

    @Inject(method = "render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumer;IIFFFF)V",
            at = @At("RETURN"))
    private void nekomod$scaleEnd(MatrixStack matrices, VertexConsumer vertices, int light, int overlay,
                                  float red, float green, float blue, float alpha, CallbackInfo ci) {
        if (nekomod$pushed) {
            matrices.pop();
            nekomod$pushed = false;
        }
    }
}
