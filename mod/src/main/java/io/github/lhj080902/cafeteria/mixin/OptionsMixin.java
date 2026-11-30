package io.github.lhj080902.cafeteria.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.fastpack.FastPack;
import io.github.lhj080902.cafeteria.fastpack.ServerPackOrder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

@Mixin(Options.class)
public abstract class OptionsMixin {
	/**
	 * FastPack 의 "서버 팩 순서 변경 허용": 서버 리소스팩의 id 를 설정에 저장하는 팩 목록에 넣지 않는다.
	 * 바닐라는 자리가 고정된 팩을 빼고 저장한다. 스위치를 켜면 서버 팩이 고정된 팩으로 보이지 않게 되므로 (PackMixin) 여기서 따로 뺀다.
	 * 서버 팩은 바닐라에서도 늘 빠지는 팩이라서, 스위치가 꺼져 있을 때는 원래 값과 같은 답이 나온다.
	 */
	@WrapOperation(method = "updateResourcePacks", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/packs/repository/Pack;isFixedPosition()Z"), require = 0)
	private boolean cafeteria$skipServerPack(Pack pack, Operation<Boolean> original) {
		return original.call(pack) || ServerPackOrder.isServerPack(pack);
	}

	/**
	 * FastPack: 리소스팩 화면에서 아무것도 바꾸지 않고 완료를 눌렀을 때 리소스를 다시 읽지 않게 한다.
	 * 바닐라는 설정에 저장해 둔 팩 목록과 지금 선택된 팩 목록을 비교한다. 저장해 둔 목록에는 자동으로 켜지는 팩(모드가 넣는 숨은 팩 등)이 빠져 있을 수 있어서,
	 * 바꾼 것이 없어도 다르다고 보고 다시 읽는다. 그럴 때 실제로 읽혀 있는 팩과 선택된 팩이 순서까지 같으면 "같다"고 알려 준다.
	 * "변경 없이 완료 시 재적용"을 켜 두면 반대로 언제나 다시 읽게 한다.
	 *
	 * <p>"서버 팩 순서 변경 허용"으로 서버 팩의 자리만 바꾼 경우에는 바닐라가 비교하는 두 목록이 같다 (서버 팩은 저장하는 목록에 없다).
	 * 그때는 ServerPackOrder 가 기억이 바뀌었다고 알려 주므로, 같은 방법으로 읽혀 있는 팩과 선택된 팩을 비교해서 순서가 달라졌으면 다시 읽게 한다.
	 *
	 * <p>한계: 리소스를 다시 읽을 때마다 팩을 끼워 넣는 모드가 있으면 "읽혀 있는 팩"과 "선택된 팩"이 늘 달라서 이 고침이 듣지 않고 바닐라처럼 다시 읽는다 (안전한 쪽으로 틀린다).
	 */
	@ModifyExpressionValue(method = "updateResourcePacks", at = @At(value = "INVOKE", target = "Ljava/util/List;equals(Ljava/lang/Object;)Z"), require = 0)
	private boolean cafeteria$fastpackDone(boolean equal, PackRepository repository) {
		// 언제나 맨 먼저 읽고 지운다. 이번 완료에서 쓰이지 않은 "바뀜" 표시가 다음 완료까지 남으면 안 된다.
		boolean orderChanged = ServerPackOrder.consumeChanged();

		if (!FastPack.active()) {
			return equal;
		}

		if (Modules.FASTPACK.reapplyOnDone.get()) {
			return false;
		}

		if (equal && !orderChanged) {
			return true;
		}

		List<String> loaded = Minecraft.getInstance().getResourceManager().listPacks().map(PackResources::packId).toList();
		List<String> selected = repository.getSelectedPacks().stream().map(Pack::getId).toList();
		return FastPack.samePacks(loaded, selected);
	}
}
