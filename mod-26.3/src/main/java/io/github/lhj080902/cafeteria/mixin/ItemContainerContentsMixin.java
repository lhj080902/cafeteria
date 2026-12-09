package io.github.lhj080902.cafeteria.mixin;

import io.github.lhj080902.cafeteria.Modules;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemContainerContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Consumer;

@Mixin(ItemContainerContents.class)
public abstract class ItemContainerContentsMixin {
	/** 컨테이너 미리보기: 격자가 내용물을 보여 주는 동안에는 같은 내용을 적은 글자 줄("다이아몬드 x3" 등)을 넣지 않는다. */
	@Inject(method = "addToTooltip", at = @At("HEAD"), cancellable = true, require = 0)
	private void cafeteria$hideContentLines(Item.TooltipContext context, Consumer<Component> consumer, TooltipFlag flag, DataComponentGetter components, CallbackInfo ci) {
		if (components instanceof ItemStack stack && Modules.CONTAINER_PREVIEW.replacesText(stack)) {
			ci.cancel();
		}
	}
}
