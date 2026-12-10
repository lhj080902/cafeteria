package io.github.lhj080902.cafeteria.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.lhj080902.cafeteria.fastpack.FastPack;
import io.github.lhj080902.cafeteria.fastpack.ServerPackOrder;
import net.minecraft.server.packs.repository.Pack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Pack.class)
public abstract class PackMixin {
	/**
	 * FastPack 의 "서버 팩 순서 변경 허용": 켜져 있으면 서버 리소스팩을 자리가 고정된 팩으로 보지 않는다.
	 * 리소스팩 화면이 이 값으로 항목을 옮길 수 있는지를 정한다 (고정된 항목은 마우스로 옮길 수 없고, 고정된 항목의 이웃은 그 너머로 옮길 수 없다).
	 * 고정되지 않은 팩과 서버 팩이 아닌 팩은 설정을 보지도 않고 원래 값을 그대로 돌려준다 (데이터팩도 이 메서드를 거친다).
	 */
	@ModifyReturnValue(method = "isFixedPosition", at = @At("RETURN"), require = 0)
	private boolean cafeteria$movableServerPack(boolean fixed) {
		return fixed && !(ServerPackOrder.isServerPack((Pack) (Object) this) && FastPack.serverOrder());
	}
}
