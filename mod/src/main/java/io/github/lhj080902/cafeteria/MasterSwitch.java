package io.github.lhj080902.cafeteria;

import com.google.gson.JsonElement;
import io.github.lhj080902.cafeteria.module.Module;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * 전체 스위치. 끄면 모든 모듈이 꺼진 것처럼 동작한다 (Module.isEnabled). 모듈마다 저장된 켜짐 값(Module.isSwitchedOn)과 설정은 바꾸지 않는다.
 * 값은 config/cafeteria.json 맨 위의 "enabled" 에 남는다 (ConfigManager). 메뉴 키와 게임 실행 표지(RunningMarker)는 이 값을 보지 않는다.
 */
public final class MasterSwitch {
	/** 리소스팩을 받는 스레드 같은 다른 스레드에서도 읽는다 (FastPack.active). */
	private static volatile boolean on = true;

	private MasterSwitch() {
	}

	public static boolean isOn() {
		return on;
	}

	/** 켜거나 끈다. 저장은 부른 쪽이 ConfigManager.save() 로 한다. */
	public static void set(Minecraft minecraft, boolean value) {
		if (value == on) {
			return;
		}

		if (!value) {
			// 끄면 검색칸도 없어지므로, 채팅창에 검색 결과만 남지 않게 검색을 먼저 푼다.
			Modules.CHAT_SEARCH.setQuery(minecraft.gui.getChat(), "");
		}

		for (Module module : Modules.ALL) {
			KeyMapping key = module.keyMapping();

			if (key != null) {
				// 바꾸기 전의 누름을 바꾼 뒤에 처리하지 않는다. 켜는 순간 누르고 있던 키(줌, 프리룩)는 뗄 때까지 듣지 않는다.
				KeyState.clearClicks(key);
				KeyState.ignoreUntilReleased(key);
			}
		}

		on = value;
	}

	/** 저장된 값을 읽는다. 없거나(2.3.1 까지의 설정 파일) 참·거짓이 아니면 켜짐으로 본다. */
	public static void read(JsonElement value) {
		on = value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean() || value.getAsBoolean();
	}

	/**
	 * 꺼져 있는 동안 모듈의 키를 누르면 핫바 위에 꺼져 있다고 알리고 누름은 버린다.
	 * 켜져 있어도 일하지 않을 키(따로 꺼 둔 모듈의 키)에는 알리지 않는다. 풀브라이트와 히트박스의 키는 꺼진 모듈을 켜는 키라서 늘 알린다.
	 */
	public static void tick(Minecraft minecraft) {
		if (on) {
			return;
		}

		boolean pressed = false;

		for (Module module : Modules.ALL) {
			KeyMapping key = module.keyMapping();

			if (key != null && KeyState.consumeClick(key)) {
				KeyState.clearClicks(key);
				pressed |= module.isSwitchedOn() || module == Modules.FULLBRIGHT || module == Modules.HITBOX;
			}
		}

		if (pressed) {
			minecraft.gui.setOverlayMessage(Component.translatable("cafeteria.message.master_off"), false);
		}
	}
}
