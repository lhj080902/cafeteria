package io.github.lhj080902.cafeteria.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.module.TabPingModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 탭 목록 핑 숫자. 다른 모드와 겹쳐 적용하지 못하면 바닐라 신호 막대가 그대로 나온다. */
@Mixin(PlayerTabOverlay.class)
public abstract class PlayerTabOverlayMixin {
	/** 목록 한 칸의 폭에 들어가는 신호 막대 자리(13)를 숫자가 들어가게 넓힌다. */
	@ModifyExpressionValue(method = "render", at = @At(value = "CONSTANT", args = "intValue=13"), require = 0)
	private int cafeteria$widenForPing(int width) {
		return Modules.TAB_PING.isEnabled() ? width + TabPingModule.EXTRA_WIDTH : width;
	}

	/** 신호 막대 대신 핑 숫자를 칸의 오른쪽 끝에 맞춰 그린다. */
	@Inject(method = "renderPingIcon", at = @At("HEAD"), cancellable = true, require = 0)
	private void cafeteria$pingNumber(GuiGraphicsExtractor graphics, int width, int x, int y, PlayerInfo info, CallbackInfo ci) {
		if (!Modules.TAB_PING.isEnabled()) {
			return;
		}

		Font font = Minecraft.getInstance().font;
		int latency = info.getLatency();
		String text = TabPingModule.text(latency);
		graphics.pose().pushPose();
		graphics.pose().translate(0.0F, 0.0F, 100.0F);
		graphics.drawString(font, text, x + width - 1 - font.width(text), y, TabPingModule.color(latency));
		graphics.pose().popPose();
		ci.cancel();
	}
}
