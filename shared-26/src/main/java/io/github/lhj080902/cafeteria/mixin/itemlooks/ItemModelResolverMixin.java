package io.github.lhj080902.cafeteria.mixin.itemlooks;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.lhj080902.cafeteria.itemlooks.ItemLooks;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 아이템 모습 바꾸기 (ItemLooks): 게임이 아이템의 모습을 고르는 동안을 알려 주고, 어느 아이템 파일을 쓸지 바꾼다. 번호는 이 폴더의 나머지 믹스인이 바꾼다. */
@Mixin(ItemModelResolver.class)
public abstract class ItemModelResolverMixin {
	@WrapMethod(method = "appendItemLayers", require = 0)
	private void cafeteria$changeLook(ItemStackRenderState output, ItemStack item, ItemDisplayContext display, Level level, ItemOwner owner, int seed, Operation<Void> original) {
		Object outer = ItemLooks.begin(item, display, owner);

		try {
			original.call(output, item, display, level, owner, seed);
		} finally {
			ItemLooks.end(outer);
		}
	}

	@ModifyExpressionValue(method = "appendItemLayers", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;get(Lnet/minecraft/core/component/DataComponentType;)Ljava/lang/Object;"), require = 0)
	private Object cafeteria$lookModel(Object model) {
		return ItemLooks.model(model);
	}
}
