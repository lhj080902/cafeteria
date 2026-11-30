package io.github.lhj080902.cafeteria.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.lhj080902.cafeteria.fastpack.ServerPackOrder;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * FastPack 의 "서버 팩 순서 변경 허용": 고른 팩 목록에서 서버 리소스팩이 놓일 자리 (ServerPackOrder).
 * 이 저장소는 데이터팩에도 쓰인다. 서버 팩이 없는 목록은 ServerPackOrder 가 받은 그대로 돌려주고 아무것도 하지 않는다.
 */
@Mixin(PackRepository.class)
public abstract class PackRepositoryMixin {
	@Shadow
	private Map<String, Pack> available;

	/** 고른 팩을 새로 정해 줄 때 (리소스팩 화면에서 팩을 켜고 끌 때와 완료를 누를 때): 서버 팩보다 위에 놓인 내 팩을 기억한다. */
	@Inject(method = "setSelected", at = @At("HEAD"), require = 0)
	private void cafeteria$rememberServerPackOrder(Collection<String> ids, CallbackInfo ci) {
		ServerPackOrder.onSelect(this.available, ids);
	}

	/** 고른 팩 목록을 새로 만들 때 (저장소를 다시 읽을 때도 거친다): 서버 팩을 기억해 둔 자리로 옮긴다. 바닐라는 새로 들어온 서버 팩을 맨 위에 넣는다. */
	@ModifyReturnValue(method = "rebuildSelected", at = @At("RETURN"), require = 0)
	private List<Pack> cafeteria$arrangeServerPacks(List<Pack> selected) {
		return ServerPackOrder.onRebuild(selected);
	}
}
