package io.github.lhj080902.cafeteria.test.mixin;

import io.github.lhj080902.cafeteria.hud.HudLayers;
import io.github.lhj080902.cafeteria.test.CafeteriaClientGameTest.HudLayersProbe;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 게임 테스트 전용 (testHudFallback): HUD 세 자리를 처음에서 취소해 GuiMixin 의 주입이 붙지 않은 것과 같게 만들고,
 * HudRenderer.render 가 프레임마다 몇 번 불렸는지 센다. 상태는 HudLayersProbe 에 있다.
 */
@Mixin(HudLayers.class)
public abstract class HudLayersTestMixin {
	/** 맨 처음 자리는 Gui.render 의 맨 처음에서 불리므로, 여기를 프레임의 시작으로 센다. 세는 것은 취소하기 전에 한다. */
	@Inject(method = "beforeAll", at = @At("HEAD"), cancellable = true)
	private static void cafeteriaTest$beforeAll(GuiGraphics graphics, float partialTick, CallbackInfo ci) {
		HudLayersProbe.frameStarted();

		if (HudLayersProbe.skipBeforeAll) {
			ci.cancel();
		}
	}

	@Inject(method = "afterHotbar", at = @At("HEAD"), cancellable = true)
	private static void cafeteriaTest$afterHotbar(GuiGraphics graphics, float partialTick, CallbackInfo ci) {
		if (HudLayersProbe.skipAfterHotbar) {
			ci.cancel();
		}
	}

	@Inject(method = "afterChat", at = @At("HEAD"), cancellable = true)
	private static void cafeteriaTest$afterChat(GuiGraphics graphics, float partialTick, CallbackInfo ci) {
		if (HudLayersProbe.skipAfterChat) {
			ci.cancel();
		}
	}

	/** HudRenderer.render 는 HudLayers 만 부른다 (채팅 뒤 자리와 fallback 이 함께 쓰는 drawHud). */
	@Inject(method = "drawHud", at = @At(value = "INVOKE", target = "Lio/github/lhj080902/cafeteria/hud/HudRenderer;render(Lio/github/lhj080902/cafeteria/compat/Canvas;)V"))
	private static void cafeteriaTest$countHud(GuiGraphics graphics, CallbackInfo ci) {
		HudLayersProbe.hudRendered();
	}
}
