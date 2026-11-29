package io.github.lhj080902.cafeteria.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.fastpack.FastPack;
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
	 * FastPack: 리소스팩 화면에서 아무것도 바꾸지 않고 완료를 눌렀을 때 리소스를 다시 읽지 않게 한다.
	 * 바닐라는 설정에 저장해 둔 팩 목록과 지금 선택된 팩 목록을 비교한다. 저장해 둔 목록에는 자동으로 켜지는 팩(모드가 넣는 숨은 팩 등)이 빠져 있을 수 있어서,
	 * 바꾼 것이 없어도 다르다고 보고 다시 읽는다. 그럴 때 실제로 읽혀 있는 팩과 선택된 팩이 순서까지 같으면 "같다"고 알려 준다.
	 * "변경 없이 완료 시 재적용"을 켜 두면 반대로 언제나 다시 읽게 한다.
	 *
	 * <p>한계: 리소스를 다시 읽을 때마다 팩을 끼워 넣는 모드가 있으면 "읽혀 있는 팩"과 "선택된 팩"이 늘 달라서 이 고침이 듣지 않고 바닐라처럼 다시 읽는다 (안전한 쪽으로 틀린다).
	 */
	@ModifyExpressionValue(method = "updateResourcePacks", at = @At(value = "INVOKE", target = "Ljava/util/List;equals(Ljava/lang/Object;)Z"), require = 0)
	private boolean cafeteria$fastpackDone(boolean equal, PackRepository repository) {
		if (!FastPack.active()) {
			return equal;
		}

		if (Modules.FASTPACK.reapplyOnDone.get()) {
			return false;
		}

		if (equal) {
			return true;
		}

		List<String> loaded = Minecraft.getInstance().getResourceManager().listPacks().map(PackResources::packId).toList();
		List<String> selected = repository.getSelectedPacks().stream().map(Pack::getId).toList();
		return FastPack.samePacks(loaded, selected);
	}
}
