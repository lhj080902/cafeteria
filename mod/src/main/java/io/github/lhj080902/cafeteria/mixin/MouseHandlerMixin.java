package io.github.lhj080902.cafeteria.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.lhj080902.cafeteria.KeyState;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.hud.ClickTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
	@Shadow
	@Final
	private Minecraft minecraft;

	/**
	 * 마우스 이동을 캐릭터 회전으로 넘기는 지점. 프리룩 중이면 카메라를 돌린다.
	 * 줌 감도 보정은 여기가 아니라 EntityMixin(Entity#turn)에서 한다. 이 자리를 자기 코드로 감싸 캐릭터 회전을 직접 부르는 모드
	 * (SoupVisuals 등)가 있으면 여기 코드를 건너뛰기 때문이다.
	 */
	@WrapOperation(method = "turnPlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
	private void cafeteria$turn(LocalPlayer player, double yaw, double pitch, Operation<Void> original) {
		if (Modules.FREELOOK.isActive()) {
			Modules.FREELOOK.turn(yaw, pitch);
		} else {
			original.call(player, yaw, pitch);
		}
	}

	/** 마우스 버튼에 연결한 Cafeteria 키와 CPS 측정. CPS 는 화면(GUI)이 열려 있지 않을 때의 누름만 센다. */
	@Inject(method = "onPress", at = @At("HEAD"))
	private void cafeteria$trackButton(long window, int button, int action, int modifiers, CallbackInfo ci) {
		if (window != minecraft.getWindow().getWindow()) {
			return;
		}

		KeyState.onMouseButtonEvent(button, action);

		if (action == 1 && minecraft.screen == null) {
			ClickTracker.record(button);
		}

		// 매크로: 게임 중 누른 마우스 가운데·엄지 버튼에 묶인 채팅·명령어를 보낸다.
		if (action == 1) {
			Modules.MACRO.onMousePressed(minecraft, button, modifiers);
		}
	}

	/** 줌 중에는 휠이 핫바 대신 줌 배율을 바꾸고, 핫바 빠른 변경 키를 누르고 있으면 핫바 줄을 바꾼다 (줌이 먼저). */
	@Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
	private void cafeteria$zoomScroll(long window, double horizontal, double vertical, CallbackInfo ci) {
		if (window == minecraft.getWindow().getWindow() && minecraft.screen == null && minecraft.getOverlay() == null
			&& (Modules.ZOOM.onScroll(vertical) || Modules.HOTBAR_CYCLE.onScroll(vertical))) {
			ci.cancel();
		}
	}
}
