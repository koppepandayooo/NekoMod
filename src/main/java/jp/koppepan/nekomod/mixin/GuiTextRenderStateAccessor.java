package jp.koppepan.nekomod.mixin;

import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.state.gui.GuiTextRenderState;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GuiTextRenderState.class)
public interface GuiTextRenderStateAccessor {
    @Accessor("font")
    Font nekomod$getFont();

    @Accessor("text")
    FormattedCharSequence nekomod$getText();

    @Accessor("x")
    int nekomod$getX();

    @Accessor("y")
    int nekomod$getY();

    @Accessor("color")
    int nekomod$getColor();

    @Accessor("dropShadow")
    boolean nekomod$getDropShadow();
}
