package io.github.lhj080902.cafeteria.module;

import org.lwjgl.glfw.GLFW;

/**
 * 한글 채팅. 영문 자판 그대로 두벌식으로 한글을 친다. 입력창에서 한/영 키(오른쪽 Alt) 또는 Ctrl+Space 로 한글·영문을 바꾼다.
 * 조합은 HangulComposer, 입력창 연결은 EditBoxMixin, 채팅창의 한/영 표시는 ChatScreenMixin 이 한다.
 * 윈도우 한글 입력기(IME)를 한글 상태로 두면 그쪽 글자가 그대로 들어가므로, 이 기능은 윈도우 입력기를 영문으로 두고 쓴다.
 */
public class KoreanChatModule extends Module {
	/** 지금 한글로 치는지. 게임을 켤 때마다 영문에서 시작한다. */
	private boolean korean;

	public KoreanChatModule() {
		super("korean_chat", true);
	}

	/** 한글로 칠 때인지 (모듈이 켜져 있고 한글 상태). */
	public boolean active() {
		return isEnabled() && korean;
	}

	public boolean isKorean() {
		return korean;
	}

	public void setKorean(boolean korean) {
		this.korean = korean;
	}

	public void toggleKorean() {
		korean = !korean;
	}

	/** 한/영 전환 키인지: 오른쪽 Alt(한국어 자판의 한/영 키가 이렇게 오는 경우가 많다), 한/영 키 자체, Ctrl+Space. */
	public static boolean isToggleKey(int keyCode, int scanCode, int modifiers) {
		if (keyCode == GLFW.GLFW_KEY_RIGHT_ALT) {
			return true;
		}

		// 한/영 키: 자판과 드라이버에 따라 스캔코드가 다르게 온다 (0x72, 0xF2 와 확장 키 표시가 붙은 값).
		if (keyCode == GLFW.GLFW_KEY_UNKNOWN && (scanCode == 0x72 || scanCode == 0xF2 || scanCode == 0x172 || scanCode == 0x1F2)) {
			return true;
		}

		// 수정 키 정보가 비어 오는 경우(다른 모드가 키 이벤트를 다시 보낼 때 등)를 위해 Ctrl 이 눌려 있는지도 직접 본다.
		return keyCode == GLFW.GLFW_KEY_SPACE && ((modifiers & GLFW.GLFW_MOD_CONTROL) != 0 || net.minecraft.client.gui.screens.Screen.hasControlDown());
	}
}
