package io.github.lhj080902.cafeteria.compat;

import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

/** 소리 (26.4). 판마다 만드는 방법이 다른 소리를 공통 코드가 한 이름으로 만든다. */
public final class Sounds {
	private Sounds() {
	}

	/** 소리 블록의 종소리 한 음. 화면 조작음처럼 위치 없이 들린다. 26.4 의 forUI 는 SoundEvent 대신 Holder 를 받는다. */
	public static SimpleSoundInstance bell(float pitch, float volume) {
		return SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL, pitch, volume);
	}

	/** 바닐라 버튼을 누를 때의 소리. 26.4 에는 높낮이만 받는 forUI 가 없다 (높낮이를 받지 않는 것이 1.0 으로 만든다). */
	public static SimpleSoundInstance buttonClick() {
		return SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK);
	}
}
