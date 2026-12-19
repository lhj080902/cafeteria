package io.github.lhj080902.cafeteria.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.compat.Canvas;
import io.github.lhj080902.cafeteria.hud.HudLayers;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public abstract class GuiMixin {
	@Shadow
	private Component title;

	@Shadow
	private Component subtitle;

	/**
	 * HUD 세 자리 (HudLayers): 1.21.4 의 HUD 층과 같은 자리에서 Cafeteria 의 층을 그린다. 붙지 않은 자리의 층은 HudRenderCallback 이 대신 그린다.
	 * 맨 처음은 체력바(모든 HUD 아래)다.
	 */
	@Inject(method = "render", at = @At("HEAD"), require = 0)
	private void cafeteria$beforeAllHud(GuiGraphics graphics, float partialTick, CallbackInfo ci) {
		HudLayers.beforeAll(graphics, partialTick);
	}

	/** HUD 세 자리: 핫바를 그린 바로 뒤는 핫바 빠른 변경의 줄 표시다. */
	@Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Gui;renderHotbar(FLnet/minecraft/client/gui/GuiGraphics;)V", shift = At.Shift.AFTER), require = 0)
	private void cafeteria$afterHotbar(GuiGraphics graphics, float partialTick, CallbackInfo ci) {
		HudLayers.afterHotbar(graphics, partialTick);
	}

	/** HUD 세 자리: 채팅을 그린 바로 뒤는 Cafeteria HUD 다 (채팅 위, Tab 플레이어 목록 아래). */
	@Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;render(Lnet/minecraft/client/gui/GuiGraphics;III)V", shift = At.Shift.AFTER), require = 0)
	private void cafeteria$afterChat(GuiGraphics graphics, float partialTick, CallbackInfo ci) {
		HudLayers.afterChat(graphics, partialTick);
	}

	/**
	 * Tab 플레이어 목록이 Cafeteria HUD 를 덮게 목록을 앞으로 당겨 그린다 (1.21.4 와 같은 차례, HudLayers.TAB_LIST_DEPTH).
	 * 다른 모드와 겹쳐 주입에 실패해도 게임은 켜지고, 목록과 겹친 곳에서 HUD 가 목록 위로 비칠 뿐이다.
	 */
	@WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/PlayerTabOverlay;render(Lnet/minecraft/client/gui/GuiGraphics;ILnet/minecraft/world/scores/Scoreboard;Lnet/minecraft/world/scores/Objective;)V"), require = 0)
	private void cafeteria$tabListAboveHud(PlayerTabOverlay tabList, GuiGraphics graphics, int width, Scoreboard scoreboard, Objective objective, Operation<Void> original) {
		graphics.pose().pushPose();
		graphics.pose().translate(0.0F, 0.0F, HudLayers.TAB_LIST_DEPTH);
		original.call(tabList, graphics, width, scoreboard, objective);
		graphics.pose().popPose();
	}

	/**
	 * 타이틀 위치·크기: 바닐라가 타이틀을 그리는 동안만 이동·배율 변환을 건다.
	 * 옮기지 않았고 100%면 아무것도 걸지 않는다. 다른 모드와 겹쳐 주입에 실패해도 게임은 켜지고 타이틀만 바닐라 그대로다.
	 * 1.20.1 에는 renderTitle 이 없고 render 안에서 바로 그린다. 그 구간("titleAndSubtitle" 프로파일러 구간)의 시작에서 변환을 걸고,
	 * 그 구간 바로 뒤(자막 그리기 앞)에서 푼다. 시작은 타이틀이 있을 때(title != null, titleTime > 0)만 지난다.
	 */
	@Inject(method = "render", at = @At(value = "INVOKE_STRING", target = "Lnet/minecraft/util/profiling/ProfilerFiller;push(Ljava/lang/String;)V", args = "ldc=titleAndSubtitle"), require = 0)
	private void cafeteria$placeTitle(GuiGraphics graphics, float partialTick, CallbackInfo ci, @Share("titleTransformed") LocalBooleanRef transformed) {
		transformed.set(Modules.TITLE.begin(new Canvas(graphics), title, subtitle));
	}

	@Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/SubtitleOverlay;render(Lnet/minecraft/client/gui/GuiGraphics;)V"), require = 0)
	private void cafeteria$restoreTitle(GuiGraphics graphics, float partialTick, CallbackInfo ci, @Share("titleTransformed") LocalBooleanRef transformed) {
		if (transformed.get()) {
			transformed.set(false);
			graphics.pose().popPose();
		}
	}

	/**
	 * 타이틀 변환을 거는 주입과 푸는 주입은 따로 붙는다. 거는 쪽만 붙고 푸는 쪽이 다른 모드와 겹쳐 빠지면 변환이 쌓이지 않게, render 가 끝날 때 아직 걸려 있으면 푼다.
	 * 둘 다 붙어 있으면 위에서 이미 풀었으므로 아무것도 하지 않는다.
	 */
	@Inject(method = "render", at = @At("RETURN"), require = 0)
	private void cafeteria$restoreTitleAtEnd(GuiGraphics graphics, float partialTick, CallbackInfo ci, @Share("titleTransformed") LocalBooleanRef transformed) {
		if (transformed.get()) {
			transformed.set(false);
			graphics.pose().popPose();
		}
	}

	/** 스코어보드 위치·크기: 바닐라가 사이드바를 그리는 동안만 이동·배율 변환을 건다. 타이틀과 같은 방식이다. 숨기기를 켰으면 그리지 않는다. */
	@WrapMethod(method = "displayScoreboardSidebar", require = 0)
	private void cafeteria$placeScoreboard(GuiGraphics graphics, Objective objective, Operation<Void> original) {
		if (Modules.SCOREBOARD.isEnabled() && Modules.SCOREBOARD.isHidden()) {
			return;
		}

		boolean transformed = Modules.SCOREBOARD.begin(new Canvas(graphics), objective);

		try {
			original.call(graphics, objective);
		} finally {
			if (transformed) {
				graphics.pose().popPose();
			}
		}
	}

	/**
	 * 핫바 빠른 변경의 미끄러지는 애니메이션: 줄을 바꾼 뒤 SLIDE_MILLIS 동안 핫바 아홉 칸의 물건을 그 칸의 물건 영역(16×16) 안으로 잘라서,
	 * 옛 물건(바뀌기 직전의 것)은 휠을 돌린 방향으로 나가고 새 물건은 반대쪽에서 들어오게 세로로 옮겨 그린다 (휠 위 = 위로).
	 * 보조손 칸은 다른 renderSlot 호출이라 건드리지 않는다. 애니메이션이 끝났거나 모듈이 꺼져 있으면 바닐라 호출 그대로다.
	 */
	@WrapOperation(method = "renderHotbar", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Gui;renderSlot(Lnet/minecraft/client/gui/GuiGraphics;IIFLnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;I)V", ordinal = 0), require = 0)
	private void cafeteria$slideHotbarSlot(Gui gui, GuiGraphics graphics, int x, int y, float partialTick, Player player, ItemStack stack, int seed, Operation<Void> original) {
		// 바닐라는 핫바 아홉 칸에 seed 1~9 를 차례로 넘긴다.
		int column = seed - 1;

		if (!Modules.HOTBAR_CYCLE.isEnabled() || column < 0 || column >= Inventory.getSelectionSize()) {
			original.call(gui, graphics, x, y, partialTick, player, stack, seed);
			return;
		}

		float progress = Modules.HOTBAR_CYCLE.slideProgress(Util.getMillis());

		if (progress >= 1.0F) {
			original.call(gui, graphics, x, y, partialTick, player, stack, seed);
			return;
		}

		int shift = (int) (16 * progress);
		int direction = Modules.HOTBAR_CYCLE.switchDirection();
		graphics.enableScissor(x, y, x + 16, y + 16);

		try {
			original.call(gui, graphics, x, y + direction * shift, partialTick, player, Modules.HOTBAR_CYCLE.previousStack(column), seed);
			original.call(gui, graphics, x, y + direction * (shift - 16), partialTick, player, stack, seed);
		} finally {
			graphics.disableScissor();
		}
	}

	/** 포션 효과 HUD 의 "기본 효과 아이콘 숨기기": 화면 오른쪽 위에 뜨는 바닐라 효과 아이콘을 그리지 않는다. */
	@Inject(method = "renderEffects", at = @At("HEAD"), cancellable = true, require = 0)
	private void cafeteria$hideVanillaEffects(GuiGraphics graphics, CallbackInfo ci) {
		if (Modules.POTIONS.hidesVanillaIcons()) {
			ci.cancel();
		}
	}

	/**
	 * 무한 채팅: 서버(또는 싱글플레이 월드)에서 나갈 때 바닐라는 채팅과 보낸 채팅 기록을 모두 지운다.
	 * 무한 채팅이 켜져 있으면 지우지 않고 구분선 한 줄만 남겨, 게임을 끌 때까지 지난 채팅을 올려 볼 수 있게 한다.
	 * 나간 서버에서 아직 화면에 올리지 않은 채팅(채팅 지연 설정)은 버린다. 보관 한도처럼 전체 스위치는 보지 않는다 (InfiniteChatModule.limit).
	 */
	@WrapOperation(method = "onDisconnected", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;clearMessages(Z)V"), require = 0)
	private void cafeteria$keepChat(ChatComponent chat, boolean clearSent, Operation<Void> original) {
		if (!Modules.INFINITE_CHAT.isSwitchedOn()) {
			original.call(chat, clearSent);
			return;
		}

		Minecraft.getInstance().getChatListener().clearQueue();
		chat.addMessage(Component.translatable("cafeteria.chat.disconnected"));
	}
}
