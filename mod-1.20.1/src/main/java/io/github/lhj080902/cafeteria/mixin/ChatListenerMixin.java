package io.github.lhj080902.cafeteria.mixin;

import io.github.lhj080902.cafeteria.Modules;
import net.minecraft.client.multiplayer.chat.ChatListener;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 멘션 알림: 서버가 보낸 줄(시스템 메시지)을 바닐라가 채팅창에 넣을 때 모듈에 알린다.
 * 1.21.4 는 Fabric API 의 ClientReceiveMessageEvents.GAME 으로 받는다. 1.20.1 의 Fabric API(0.92)는 그 이벤트를 handleSystemMessage 안에서
 * 줄을 처음 읽는 곳에서 부르는데, 그곳은 채팅 설정 "일치하는 이름 숨기기"가 켜져 있을 때만 지난다. 그 설정을 끄면 서버 줄이 와도 이벤트가 없다.
 * 그래서 1.20.1 에서는 바닐라가 줄을 채팅창에 넣는 호출 바로 앞에서 받는다. 액션바 줄, 바닐라가 숨긴 사람의 줄, 다른 모드가 막은 줄은 여기까지 오지 않는다
 * (1.21.4 에서 모듈이 거르거나 이벤트가 오지 않는 줄과 같다).
 */
@Mixin(ChatListener.class)
public abstract class ChatListenerMixin {
	@Inject(method = "handleSystemMessage", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;addMessage(Lnet/minecraft/network/chat/Component;)V"), require = 0)
	private void cafeteria$mentionSystemMessage(Component message, boolean overlay, CallbackInfo ci) {
		Modules.MENTION.onSystemMessage(message, overlay);
	}
}
