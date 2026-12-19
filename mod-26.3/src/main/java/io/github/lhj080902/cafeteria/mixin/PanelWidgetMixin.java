package io.github.lhj080902.cafeteria.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import io.github.lhj080902.cafeteria.gui.Palette;
import io.github.lhj080902.cafeteria.gui.PanelStyled;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Cafeteria 화면(PanelStyled)의 버튼은 바닐라의 돌 무늬 대신 카드와 같은 평평한 바탕으로 그린다. 글자와 동작은 바닐라 그대로다. */
@Mixin(AbstractButton.class)
public abstract class PanelWidgetMixin {
	@WrapOperation(method = "extractDefaultSprite", require = 0, at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIII)V"))
	private void cafeteria$flatBackground(GuiGraphicsExtractor graphics, RenderPipeline pipeline, Identifier sprite, int x, int y, int width, int height, int color, Operation<Void> original) {
		if (Minecraft.getInstance().gui.screen() instanceof PanelStyled) {
			AbstractButton button = (AbstractButton) (Object) this;
			graphics.fill(x, y, x + width, y + height, !button.active ? 0xFF1C1C1C : button.isHoveredOrFocused() ? Palette.CARD_HOVER : Palette.CARD);
			return;
		}

		original.call(graphics, pipeline, sprite, x, y, width, height, color);
	}
}
