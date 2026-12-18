package io.github.lhj080902.cafeteria.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.lhj080902.cafeteria.fastpack.FastPack;
import io.github.lhj080902.cafeteria.fastpack.PackKeeper;
import io.github.lhj080902.cafeteria.fastpack.ServerJoinKeeper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.DownloadedPackSource;
import net.minecraft.network.chat.Component;
import net.minecraft.server.WorldStem;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.concurrent.CompletableFuture;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
	/** 창 제목 앞에 클라이언트 이름을 붙인다. */
	@ModifyReturnValue(method = "createTitle", at = @At("RETURN"))
	private String cafeteria$windowTitle(String title) {
		return "Cafeteria Client | " + title;
	}

	/**
	 * FastPack: 싱글 월드를 열거나 새로 만들 때는 모두 이 메서드를 거친다. 서버에서 남겨 둔 리소스팩을 여기서 정리한다.
	 *
	 * <p>월드를 불러오는 동안에는 게임 스레드가 다른 작업을 처리하지 않아서 리소스 다시 읽기가 끝나지 못한다 (둘이 서로를 기다리며 멈춘다).
	 * 그래서 정리할 팩이 있으면 월드 불러오기를 잠깐 미루고, 다시 읽기가 끝난 뒤에 같은 인수로 이어서 부른다. 바닐라가 월드에 들어 있는 리소스팩을 적용할 때 쓰는 순서와 같다.
	 */
	@Inject(method = "doWorldLoad", at = @At("HEAD"), cancellable = true, require = 0)
	private void cafeteria$beforeLocalWorld(String levelId, LevelStorageSource.LevelStorageAccess access, PackRepository packs, WorldStem stem, boolean newWorld, CallbackInfo ci) {
		if (FastPack.standalonePresent()) {
			return;
		}

		Minecraft self = (Minecraft) (Object) this;

		if (!(self.getDownloadedPackSource() instanceof PackKeeper keeper)) {
			return;
		}

		CompletableFuture<Void> cleanup = keeper.cafeteria$enterLocalWorld();

		if (cleanup == null) {
			return;
		}

		ci.cancel();
		// 정리가 실패해도 월드에는 들어가야 하므로 결과와 상관없이 이어서 부른다 (두 번째에는 정리할 것이 없어 그대로 진행된다).
		cleanup.whenComplete((ok, error) -> self.execute(() -> self.doWorldLoad(levelId, access, packs, stem, newWorld)));
	}

	/**
	 * FastPack: 월드를 닫을 때(서버에서 나갈 때) 바닐라가 서버 리소스팩을 내리는 자리. 1.20.1 은 여기서 팩을 내린다.
	 * 남겨 둘 팩이면 내리지 않고(ServerJoinKeeper.cafeteria$leaveServer), 아니면 바닐라대로 내린다.
	 */
	@WrapOperation(method = "clearLevel(Lnet/minecraft/client/gui/screens/Screen;)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/resources/DownloadedPackSource;clearServerPack()Ljava/util/concurrent/CompletableFuture;"), require = 0)
	private CompletableFuture<Void> cafeteria$keepServerPack(DownloadedPackSource source, Operation<CompletableFuture<Void>> original) {
		if (!FastPack.standalonePresent() && source instanceof ServerJoinKeeper keeper) {
			CompletableFuture<Void> kept = keeper.cafeteria$leaveServer();

			if (kept != null) {
				return kept;
			}
		}

		return original.call(source);
	}

	/** FastPack: 리소스 적용이 실패해서 바닐라가 고른 팩을 비우고 다시 읽기 직전. 남겨 둔 서버 팩이 실패의 원인일 수 있으므로 복구에서 뺀다. */
	@Inject(method = "clearResourcePacksOnError", at = @At("HEAD"), require = 0)
	private void cafeteria$beforeRecovery(Throwable error, Component message, CallbackInfo ci) {
		if (!FastPack.standalonePresent() && ((Minecraft) (Object) this).getDownloadedPackSource() instanceof ServerJoinKeeper keeper) {
			keeper.cafeteria$onRecovery();
		}
	}
}
