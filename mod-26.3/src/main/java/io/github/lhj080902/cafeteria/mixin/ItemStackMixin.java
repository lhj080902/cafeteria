package io.github.lhj080902.cafeteria.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.lhj080902.cafeteria.Modules;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.component.TooltipProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Optional;
import java.util.function.Consumer;

@Mixin(ItemStack.class)
public abstract class ItemStackMixin {
	/**
	 * 컨테이너 미리보기: 내용물이 든 컨테이너 아이템의 툴팁에 내용물 격자를 넣는다.
	 * 이미 툴팁 그림이 있는 아이템(꾸러미, 다른 모드가 그림을 준 아이템)은 그대로 둔다.
	 */
	@ModifyReturnValue(method = "getTooltipImage", at = @At("RETURN"), require = 0)
	private Optional<TooltipComponent> cafeteria$previewContainer(Optional<TooltipComponent> original) {
		if (original.isPresent()) {
			return original;
		}

		return Modules.CONTAINER_PREVIEW.preview((ItemStack) (Object) this).map(TooltipComponent.class::cast);
	}

	/**
	 * 컨테이너 미리보기: 컨테이너 컴포넌트가 있는 모든 아이템에서, 격자가 내용물을 보여 주는 동안에는 바닐라의 내용 글자 줄("다이아몬드 x3", "그 외 N개" 등)을 넣지 않는다.
	 * 다른 addToTooltip 들이 모두 이 메서드로 모이므로 여기서 막는다 (1.21.4 에서 셜커 상자의 글자 줄을 숨긴 것과 같은 결과).
	 */
	@Inject(method = "addToTooltip(Lnet/minecraft/core/component/DataComponentType;Lnet/minecraft/world/item/component/TooltipProvider$Getter;Lnet/minecraft/world/item/Item$TooltipContext;Lnet/minecraft/world/item/component/TooltipDisplay;Ljava/util/function/Consumer;Lnet/minecraft/world/item/TooltipFlag;)V", at = @At("HEAD"), cancellable = true, require = 0)
	private <T> void cafeteria$hideContainerLines(DataComponentType<T> type, TooltipProvider.Getter<T> getter, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> consumer, TooltipFlag flag, CallbackInfo ci) {
		if (type == DataComponents.CONTAINER && Modules.CONTAINER_PREVIEW.replacesText((ItemStack) (Object) this)) {
			ci.cancel();
		}
	}
}
