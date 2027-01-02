package io.github.lhj080902.cafeteria.mixin;

import io.github.lhj080902.cafeteria.itemlooks.ItemLooks;
import io.github.lhj080902.cafeteria.itemmodel.ModelCache;
import io.github.lhj080902.cafeteria.pack.PackLoading;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.ReloadInstance;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import net.minecraft.util.Unit;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/**
 * 리소스를 다시 읽는 데 걸린 시간을 재고 로그에 남긴다. 느리다는 사람에게 로그만 받으면 어디가 문제인지 알 수 있다.
 * 다 읽으면 "3D 모델 빨리 그리기"가 풀어 둔 옛 모델도 버린다 (붙지 않으면 쓰지 않는 모델로 보고 5~10초 뒤에 버린다).
 * 아이템 모습 바꾸기도 여기서 리소스가 바뀌는 것을 안다 (붙지 않으면 처음 읽은 목록을 계속 쓴다).
 */
@Mixin(ReloadableResourceManager.class)
public abstract class ReloadableResourceManagerMixin {
	@Inject(method = "createReload", at = @At("HEAD"), require = 0)
	private void cafeteria$reloadStarted(Executor prepare, Executor apply, CompletableFuture<Unit> ready, List<PackResources> packs, CallbackInfoReturnable<ReloadInstance> info) {
		PackLoading.reloadStarted((int) packs.stream().filter(pack -> pack.location().source() == PackSource.SERVER).count());
	}

	/** 실패한 다시 읽기는 재지 않는다 (thenRun 은 성공했을 때만 부른다). */
	@Inject(method = "createReload", at = @At("RETURN"), require = 0)
	private void cafeteria$reloadFinished(Executor prepare, Executor apply, CompletableFuture<Unit> ready, List<PackResources> packs, CallbackInfoReturnable<ReloadInstance> info) {
		ItemLooks.resourcesReloading(info.getReturnValue().done());
		info.getReturnValue().done().thenRun(PackLoading::reloadFinished);
		info.getReturnValue().done().thenRun(() -> Minecraft.getInstance().execute(ModelCache::clearAll));
	}
}
