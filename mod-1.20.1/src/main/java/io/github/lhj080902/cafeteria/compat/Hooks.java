package io.github.lhj080902.cafeteria.compat;

import com.mojang.brigadier.arguments.StringArgumentType;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.gui.ContainerPreviewTooltip;
import io.github.lhj080902.cafeteria.hud.HudLayers;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.TooltipComponentCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;

/**
 * Fabric API 에 등록하는 것 (1.20.1): HUD 층, 체력바가 쓸 그 프레임의 행렬, 명령어, 컨테이너 미리보기의 툴팁, 멘션 알림의 채팅 이벤트.
 * 판마다 Fabric API 의 이름과 모양이 다르다.
 */
public final class Hooks {
	private Hooks() {
	}

	/** 게임을 켤 때(CafeteriaClient.onInitializeClient) 한 번 부른다. */
	public static void register() {
		// 1.20.1 의 Fabric API 에는 HUD 층 API 가 없고, 바닐라 HUD 를 다 그린 뒤에 부르는 이 콜백 하나뿐이다.
		// Cafeteria 의 세 층(Cafeteria HUD, 체력바, 핫바 빠른 변경의 줄 표시)은 GuiMixin 이 1.21.4 와 같은 자리에서 그리고,
		// 이 콜백은 그 자리의 주입이 다른 모드와 겹쳐 붙지 않은 층만 대신 그린다 (HudLayers).
		HudRenderCallback.EVENT.register(HudLayers::fallback);
		// 체력바가 머리 위 지점을 화면 좌표로 옮길 때 쓸, 그 프레임의 행렬과 카메라 위치를 받아 둔다.
		WorldRenderEvents.END.register(WorldToScreen::captureFrame);
		// 스크린샷 안내의 [복사] 버튼이 실행하는 명령어: /cafeteria screenshot copy <파일 이름>
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> dispatcher.register(
			ClientCommandManager.literal("cafeteria").then(ClientCommandManager.literal("screenshot").then(ClientCommandManager.literal("copy").then(
				ClientCommandManager.argument("file", StringArgumentType.greedyString()).executes(context -> {
					Modules.SCREENSHOT.copyByName(StringArgumentType.getString(context, "file"));
					return 1;
				}))))));
		// 컨테이너 미리보기가 툴팁에 넣은 자료를 실제로 그리는 쪽과 이어 준다.
		TooltipComponentCallback.EVENT.register(data -> data instanceof ContainerPreviewTooltip preview ? new ContainerPreviewTooltip.Renderer(preview) : null);
		// 멘션 알림에 받은 채팅 줄과, 내가 채팅이나 명령어를 보낸 때를 알려 준다.
		// 바닐라에서는 넷 다 클라이언트 스레드에서 불린다 (받은 줄은 패킷 처리가 클라이언트 스레드로 넘긴 뒤에, 보내기는 채팅 화면에서).
		// 서버가 보낸 줄(시스템 메시지)은 1.21.4 처럼 ClientReceiveMessageEvents.GAME 으로 받지 않고 ChatListenerMixin 이 알린다
		// (1.20.1 의 Fabric API 는 채팅 설정 "일치하는 이름 숨기기"가 꺼져 있으면 그 이벤트를 부르지 않는다).
		ClientReceiveMessageEvents.CHAT.register((message, signedMessage, sender, params, receptionTimestamp) -> Modules.MENTION.onPlayerChat(message, sender));
		ClientSendMessageEvents.CHAT.register(message -> Modules.MENTION.onSent());
		ClientSendMessageEvents.COMMAND.register(command -> Modules.MENTION.onSent());
	}
}
