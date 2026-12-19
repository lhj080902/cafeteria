package io.github.lhj080902.cafeteria.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.lhj080902.cafeteria.gui.Palette;
import io.github.lhj080902.cafeteria.gui.PanelStyled;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;


/** Cafeteria 화면(PanelStyled)의 버튼은 바닐라의 돌 무늬 대신 카드와 같은 평평한 바탕으로 그린다. 글자와 동작은 바닐라 그대로다. */
@Mixin(AbstractButton.class)
public abstract class PanelWidgetMixin {
	@WrapOperation(method = "renderWidget", require = 0, at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/GuiGraphics;blitNineSliced(Lnet/minecraft/resources/ResourceLocation;IIIIIIIIII)V"))
	private void cafeteria$flatBackground(GuiGraphics graphics, ResourceLocation texture, int x, int y, int width, int height, int sliceWidth, int sliceHeight, int sourceWidth, int sourceHeight, int sourceX, int sourceY, Operation<Void> original) {
		if (Minecraft.getInstance().screen instanceof PanelStyled) {
			AbstractButton button = (AbstractButton) (Object) this;
			graphics.fill(x, y, x + width, y + height, !button.active ? 0xFF1C1C1C : button.isHoveredOrFocused() ? Palette.CARD_HOVER : Palette.CARD);
			return;
		}

		original.call(graphics, texture, x, y, width, height, sliceWidth, sliceHeight, sourceWidth, sourceHeight, sourceX, sourceY);
	}
}
