package io.github.lhj080902.cafeteria.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.lhj080902.cafeteria.KeyState;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.options.controls.KeyBindsList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 바닐라 조작 설정의 키 줄: 일부러 같은 키를 쓰는 프리룩·핫바 빠른 변경은 두 모듈이 모두 켜져 있을 때만 겹침으로 본다 (KeyState#overlapAllowed).
 * 겹침이 아니면 노란 막대·노란 [ ] 도, 툴팁에 상대 키 설정 이름도 없다. 다른 겹침은 바닐라 그대로다
 * (26.3 의 바닐라는 1.21.4 의 빨강 대신 노랑으로 칠하고, 두 키가 다 기본값이면 겹침으로 보지 않는다).
 */
@Mixin(KeyBindsList.KeyEntry.class)
public abstract class KeyBindsListKeyEntryMixin {
	@WrapOperation(
		method = "refreshEntry",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/KeyMapping;same(Lnet/minecraft/client/KeyMapping;)Z"),
		require = 0)
	private boolean cafeteria$allowSharedKey(KeyMapping key, KeyMapping other, Operation<Boolean> original) {
		return original.call(key, other) && !KeyState.overlapAllowed(key, other);
	}
}
