package io.github.lhj080902.cafeteria.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.lhj080902.cafeteria.Modules;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.Objective;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
public abstract class GuiMixin {
	@Shadow
	private Component title;

	@Shadow
	private Component subtitle;

	@Shadow
	private int titleTime;

	/**
	 * 타이틀 위치·크기: 바닐라가 타이틀을 그리는 동안만 이동·배율 변환을 건다.
	 * 옮기지 않았고 100%면 아무것도 걸지 않는다. 다른 모드와 겹쳐 주입에 실패해도 게임은 켜지고 타이틀만 바닐라 그대로다.
	 */
	@WrapMethod(method = "extractTitle", require = 0)
	private void cafeteria$placeTitle(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, Operation<Void> original) {
		boolean transformed = title != null && titleTime > 0 && Modules.TITLE.begin(graphics, title, subtitle);

		try {
			original.call(graphics, deltaTracker);
		} finally {
			if (transformed) {
				graphics.pose().popMatrix();
			}
		}
	}

	/** 스코어보드 위치·크기: 바닐라가 사이드바를 그리는 동안만 이동·배율 변환을 건다. 타이틀과 같은 방식이다. */
	@WrapMethod(method = "displayScoreboardSidebar", require = 0)
	private void cafeteria$placeScoreboard(GuiGraphicsExtractor graphics, Objective objective, Operation<Void> original) {
		boolean transformed = Modules.SCOREBOARD.begin(graphics, objective);

		try {
			original.call(graphics, objective);
		} finally {
			if (transformed) {
				graphics.pose().popMatrix();
			}
		}
	}

	/** 포션 효과 HUD 의 "기본 효과 아이콘 숨기기": 화면 오른쪽 위에 뜨는 바닐라 효과 아이콘을 그리지 않는다. */
	@Inject(method = "extractEffects", at = @At("HEAD"), cancellable = true, require = 0)
	private void cafeteria$hideVanillaEffects(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
		if (Modules.POTIONS.hidesVanillaIcons()) {
			ci.cancel();
		}
	}

	/**
	 * 무한 채팅: 서버(또는 싱글플레이 월드)에서 나갈 때 바닐라는 채팅과 보낸 채팅 기록을 모두 지운다.
	 * 무한 채팅이 켜져 있으면 지우지 않고 구분선 한 줄만 남겨, 게임을 끌 때까지 지난 채팅을 올려 볼 수 있게 한다.
	 * 나간 서버에서 아직 화면에 올리지 않은 채팅(채팅 지연 설정)은 바닐라(clearMessages)처럼 구분선 앞에 한꺼번에 올린다. 26.3 은 큐를 버리는 방법이 없다.
	 */
	@WrapOperation(method = "onDisconnected", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;clearMessages(Z)V"), require = 0)
	private void cafeteria$keepChat(ChatComponent chat, boolean clearSent, Operation<Void> original) {
		if (!Modules.INFINITE_CHAT.isEnabled()) {
			original.call(chat, clearSent);
			return;
		}

		Minecraft.getInstance().gui.chatListener().flushQueue();
		chat.addClientSystemMessage(Component.translatable("cafeteria.chat.disconnected"));
	}
}
