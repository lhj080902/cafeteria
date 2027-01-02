package io.github.lhj080902.cafeteria.mixin.itemlooks;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.github.lhj080902.cafeteria.itemlooks.ItemLooks;
import net.minecraft.client.renderer.item.properties.select.CustomModelDataProperty;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 아이템 파일이 글(strings)로 모습을 고를 때 바꾼 모습의 것을 읽는다 (ItemLooks). */
@Mixin(CustomModelDataProperty.class)
public abstract class SelectModelDataMixin {
	@ModifyExpressionValue(method = "get(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/client/multiplayer/ClientLevel;Lnet/minecraft/world/entity/LivingEntity;ILnet/minecraft/world/item/ItemDisplayContext;)Ljava/lang/String;", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;get(Lnet/minecraft/core/component/DataComponentType;)Ljava/lang/Object;"), require = 0)
	private Object cafeteria$lookNumbers(Object numbers) {
		return ItemLooks.numbers(numbers);
	}
}
