package io.github.lhj080902.cafeteria.module;

import io.github.lhj080902.cafeteria.util.ImeControl;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.sdl.SDLScancode;
import com.mojang.blaze3d.platform.InputConstants;

/**
 * 한글 채팅 (Korean Chat Patch 와 같은 방식). 영문 자판 그대로 두벌식으로 한글을 친다.
 * 한/영 키(오른쪽 Alt 또는 LANG1)는 게임 어디서든(채팅창이 닫혀 있어도) Cafeteria 가 받아서 한글·영문을 바꾼다 (KeyboardHandlerFirstMixin).
 * 켜져 있는 동안은 게임 창에서 윈도우 입력기를 꺼 두므로(ImeControl), 한/영 키를 눌러도 WASD 등 조작이 그대로 먹는다.
 * 조합은 HangulComposer, 입력창 연결과 입력칸 오른쪽 끝의 한/A 표시는 EditBoxMixin 이 한다.
 * 입력칸을 EditBox 없이 직접 만든 모드 화면에서는 Cafeteria 가 조합할 수 없어서 윈도우 입력기를 다시 켜서 맡긴다 (usesWindowsIme).
 */
public class KoreanChatModule extends Module {
	/** 지금 한글로 치는지. 게임을 켤 때마다 영문에서 시작한다. */
	private boolean korean;
	/** 한/영이 바뀔 때마다 늘어난다. 입력창은 이 값이 바뀌면 조합 중인 글자를 끝낸다. */
	private int generation;
	/** 지금 윈도우 입력기에 맡겼는지. */
	private boolean delegated;
	/** 맡긴 동안 마지막으로 읽은 입력기의 한/영 상태 (읽지 못하면 null). */
	private Boolean imeKorean;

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

		// 윈도우 입력기에 맡긴 화면이면 입력기도 같은 상태로 맞춘다 (입력기가 같은 키로 스스로 바꿨어도 결과는 같다).
		if (delegated) {
			long window = Minecraft.getInstance().getWindow().handle();
			ImeControl.setKorean(window, korean);
			imeKorean = ImeControl.isKorean(window);
		}
	}

	public int generation() {
		return generation;
	}

	/**
	 * 켜져 있으면 게임 창의 윈도우 입력기를 꺼 두고, 꺼지면 되돌린다.
	 * 켜져 있어도 윈도우 입력기에 맡길 화면이면 입력기를 켜고, 맡길 때 입력기의 한/영을 지금 상태로 맞춘다.
	 * 맡긴 동안 입력기 쪽에서 한/영이 바뀌면(입력기가 한/영 키를 직접 받은 경우) 그 상태를 따라간다.
	 */
	@Override
	public void tick(Minecraft minecraft) {
		long window = minecraft.getWindow().handle();
		boolean ime = isEnabled() && usesWindowsIme(minecraft.gui.screen());
		ImeControl.setDisabled(window, isEnabled() && !ime);

		if (ime && !delegated) {
			ImeControl.setKorean(window, korean);
			imeKorean = ImeControl.isKorean(window);
		} else if (ime) {
			Boolean now = ImeControl.isKorean(window);

			if (now != null && imeKorean != null && now.booleanValue() != imeKorean.booleanValue() && now != korean) {
				setKorean(now);
			}

			imeKorean = now;
		}

		delegated = ime;
	}

	/**
	 * 윈도우 입력기에 맡길 화면인지. 입력칸을 EditBox 없이 직접 만든 모드 화면(SoupVisuals 메뉴, YACL 설정 등)은 Cafeteria 가 조합할 수 없어서 입력기를 켜 둔다.
	 * 게임 중, 바닐라 화면(채팅·표지판·책은 Cafeteria 가 조합하고, 인벤토리 등은 글자 단축키가 먹어야 한다), Cafeteria 화면,
	 * 그리고 다른 모드 화면이라도 EditBox 에 글을 쓰는 중(목록 안의 칸 포함)이면 입력기를 끄고 Cafeteria 가 조합한다.
	 * 입력칸이 있는지는 알 수 없어서, 다른 모드 화면은 EditBox 에 쓰는 중이 아니면 모두 맡긴다 (한글 상태에서는 그 화면의 글자 단축키가 먹지 않는다).
	 */
	public static boolean usesWindowsIme(@Nullable Screen screen) {
		if (screen == null) {
			return false;
		}

		String name = screen.getClass().getName();

		if (name.startsWith("net.minecraft.") || name.startsWith("io.github.lhj080902.cafeteria.gui.")) {
			return false;
		}

		GuiEventListener focused = screen.getFocused();

		// 초점이 목록 → 줄 → 입력칸처럼 이어지면 끝까지 따라간다 (서로를 가리키는 잘못된 화면에서 멈추지 않게 깊이는 제한한다).
		for (int depth = 0; depth < 16 && focused instanceof ContainerEventHandler container && container.getFocused() != null; depth++) {
			focused = container.getFocused();
		}

		return !(focused instanceof EditBox);
	}

	/**
	 * 한/영 전환 키인지: 오른쪽 Alt(한/영 키), 또는 SDL 이 한/영 키로 보내는 LANG1.
	 * 1.21.4(GLFW)는 한/영 키가 이름 없는 키의 스캔코드(0x72, 0xF2 와 확장 키 표시가 붙은 값)로만 오는 자판이 있어서 그것도 봤다.
	 * 26.3 에서 SDL 이 이름 없는 키로 넘기는 확장 0xF2(원래 값 0xE072)는 SDLEventHandlerMixin 이 LANG1 로 바꿔 넘긴다.
	 * 키는 KeyEvent.key() (SDL 스캔코드)로 본다.
	 */
	public static boolean isToggleKey(KeyEvent event) {
		return event.key() == InputConstants.KEY_RALT || event.key() == SDLScancode.SDL_SCANCODE_LANG1;
	}
}
