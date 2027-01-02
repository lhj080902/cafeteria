package io.github.lhj080902.cafeteria.compat;

import com.mojang.brigadier.arguments.StringArgumentType;
import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.gui.ContainerPreviewTooltip;
import io.github.lhj080902.cafeteria.hud.HudRenderer;
import io.github.lhj080902.cafeteria.itemlooks.ItemLookCommand;
import io.github.lhj080902.cafeteria.render.HealthBarRenderer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.ClientTooltipComponentCallback;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.resources.Identifier;

/**
 * Fabric API 에 등록하는 것 (26.3): HUD 층, 체력바가 쓸 그 프레임의 행렬, 명령어, 컨테이너 미리보기의 툴팁, 멘션 알림의 채팅 이벤트.
 * 판마다 Fabric API 의 이름과 모양이 다르다.
 */
public final class Hooks {
	private Hooks() {
	}

	/** 게임을 켤 때(CafeteriaClient.onInitializeClient) 한 번 부른다. */
	public static void register() {
		// 채팅보다 위 층에 그려서 채팅 글자와 배경이 HUD 를 가리지 않게 한다. (Tab 플레이어 목록보다는 아래)
		HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath(CafeteriaClient.MOD_ID, "hud"), (graphics, deltaTracker) -> HudRenderer.render(new Canvas(graphics)));
		// 체력바는 바닐라 HUD 의 맨 앞 단계보다 먼저 그린다. 월드보다는 앞이고 조준선·핫바·채팅보다는 뒤다. F1 로 HUD 를 숨기면 같이 숨는다.
		HudElementRegistry.attachElementBefore(VanillaHudElements.MISC_OVERLAYS, Identifier.fromNamespaceAndPath(CafeteriaClient.MOD_ID, "health_bar"), (graphics, deltaTracker) -> HealthBarRenderer.render(new Canvas(graphics), new WorldToScreen.PartialTicks(deltaTracker)));
		// 핫바 빠른 변경의 줄 표시는 핫바 바로 다음 층이다. 핫바 층의 조건을 물려받아 F1 이면 그리지 않는다.
		// 26.3 의 Fabric API 는 핫바(HOTBAR)와 체력·배고픔 등의 막대를 따로 나눠서, 1.21.4 의 HOTBAR_AND_BARS 대신 핫바 다음에 둔다.
		HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, Identifier.fromNamespaceAndPath(CafeteriaClient.MOD_ID, "hotbar_cycle"), (graphics, deltaTracker) -> Modules.HOTBAR_CYCLE.renderIndicator(new Canvas(graphics)));
		// 체력바가 머리 위 지점을 화면 좌표로 옮길 때 쓸, 그 프레임의 행렬과 카메라 위치를 받아 둔다.
		LevelRenderEvents.END_EXTRACTION.register(WorldToScreen::captureFrame);
		// 스크린샷 안내의 [복사] 버튼이 실행하는 명령어: /cafeteria screenshot copy <파일 이름>
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> dispatcher.register(
			ClientCommands.literal("cafeteria").then(ClientCommands.literal("screenshot").then(ClientCommands.literal("copy").then(
				ClientCommands.argument("file", StringArgumentType.greedyString()).executes(context -> {
					Modules.SCREENSHOT.copyByName(StringArgumentType.getString(context, "file"));
					return 1;
				}))))));
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> ItemLookCommand.register(dispatcher));
		// 컨테이너 미리보기가 툴팁에 넣은 자료를 실제로 그리는 쪽과 이어 준다.
		ClientTooltipComponentCallback.EVENT.register(data -> data instanceof ContainerPreviewTooltip preview ? new ContainerPreviewTooltip.Renderer(preview) : null);
		// 멘션 알림에 받은 채팅 줄과, 내가 채팅이나 명령어를 보낸 때를 알려 준다.
		// 바닐라에서는 넷 다 클라이언트 스레드에서 불린다 (받은 줄은 패킷 처리가 클라이언트 스레드로 넘긴 뒤에, 보내기는 채팅 화면에서).
		ClientReceiveMessageEvents.CHAT.register((message, signedMessage, sender, params, receptionTimestamp) -> Modules.MENTION.onPlayerChat(message, sender));
		ClientReceiveMessageEvents.GAME.register(Modules.MENTION::onSystemMessage);
		ClientSendMessageEvents.CHAT.register(message -> Modules.MENTION.onSent());
		ClientSendMessageEvents.COMMAND.register(command -> Modules.MENTION.onSent());
	}
}
