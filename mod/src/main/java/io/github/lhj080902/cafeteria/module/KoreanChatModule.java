package io.github.lhj080902.cafeteria.module;

import org.lwjgl.glfw.GLFW;

/**
 * 한글 채팅 (Korean Chat Patch 와 같은 방식). 영문 자판 그대로 두벌식으로 한글을 친다.
 * 한/영 키(오른쪽 Alt)는 게임 어디서든(채팅창이 닫혀 있어도) Cafeteria 가 받아서 한글·영문을 바꾼다 (KeyboardHandlerMixin).
 * 켜져 있는 동안은 게임 창에서 윈도우 입력기를 꺼 두므로(ImeControl), 한/영 키를 눌러도 WASD 등 조작이 그대로 먹는다.
 * 조합은 HangulComposer, 입력창 연결과 입력칸 오른쪽 끝의 한/A 표시는 EditBoxMixin 이 한다.
 */
public class KoreanChatModule extends Module {
	/** 지금 한글로 치는지. 게임을 켤 때마다 영문에서 시작한다. */
	private boolean korean;
	/** 한/영이 바뀔 때마다 늘어난다. 입력창은 이 값이 바뀌면 조합 중인 글자를 끝낸다. */
	private int generation;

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
		generation++;
	}

	public void toggleKorean() {
		setKorean(!korean);
	}

	public int generation() {
		return generation;
	}

	/** 켜져 있으면 게임 창의 윈도우 입력기를 꺼 두고, 꺼지면 되돌린다. */
	@Override
	public void tick(net.minecraft.client.Minecraft minecraft) {
		io.github.lhj080902.cafeteria.util.ImeControl.setDisabled(minecraft.getWindow().getWindow(), isEnabled());
	}

	/** 윈도우 입력기에 맡길 화면인지 (아직 판단하지 않음). */
	public static boolean usesWindowsIme(net.minecraft.client.gui.screens.Screen screen) {
		return false;
	}

	/** 한/영 전환 키인지: 오른쪽 Alt(한/영 키), 또는 한/영 키가 스캔코드로만 오는 자판 (0x72, 0xF2 와 확장 키 표시가 붙은 값). */
	public static boolean isToggleKey(int keyCode, int scanCode, int modifiers) {
		if (keyCode == GLFW.GLFW_KEY_RIGHT_ALT) {
			return true;
		}

		return keyCode == GLFW.GLFW_KEY_UNKNOWN && (scanCode == 0x72 || scanCode == 0xF2 || scanCode == 0x172 || scanCode == 0x1F2);
	}
}
