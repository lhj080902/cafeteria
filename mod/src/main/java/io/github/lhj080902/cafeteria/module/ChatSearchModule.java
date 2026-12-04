package io.github.lhj080902.cafeteria.module;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.github.lhj080902.cafeteria.config.ConfigManager;
import io.github.lhj080902.cafeteria.gui.ChatSearchBar;
import io.github.lhj080902.cafeteria.mixin.ChatScreenAccessor;
import io.github.lhj080902.cafeteria.mixin.MinecraftInvoker;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.Mth;
import net.minecraft.util.StringDecomposer;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

/**
 * 채팅 검색. 채팅창을 열면 채팅 위에 검색칸(ChatSearchBar)이 붙고, 검색어를 치면 채팅창이 검색어와 맞는 메시지만 보여 준다.
 * 맞는 부분은 노란색 밑줄로 바꾸고, 시간·줄바꿈·들여쓰기·복사·클릭은 바닐라 채팅 그대로다 (표시는 ChatComponentMixin 이 바꾼다).
 * 검색 기록은 이번 게임 실행 동안 채팅창에 들어온 메시지다 (모듈이 켜져 있는 동안, 메모리에만, 최대 10만 개).
 * 채팅창을 비우거나 서버를 옮겨도 남고, 무한 채팅이 꺼져 있어도 따로 둔다. 서버가 지운 메시지만 뺀다.
 */
public class ChatSearchModule extends Module {
	/** 검색 기록의 최대 메시지 수. 넘으면 오래된 것부터 버린다. */
	public static final int LOG_LIMIT = 100_000;
	/** 채팅창에 보여 주는 검색 결과의 최대 수 (최근 것부터). */
	public static final int SHOW_LIMIT = 1000;
	/** 맞는 부분의 글자색. */
	private static final int HIGHLIGHT = 0xFFFF55;
	/** 기본 자리의 왼쪽 여백. */
	private static final int DEFAULT_X = 2;

	/** 검색 기록의 한 줄: 채팅창에 들어간 메시지와, 찾을 때 쓰는 본문 글자. */
	private record Entry(GuiMessage message, String text) {
	}

	/** 오래된 것부터. */
	private final ArrayDeque<Entry> log = new ArrayDeque<>();
	private String query = "";
	/** 글자마다 소문자로 바꾼 검색어. */
	private String folded = "";
	private int matchCount;
	/** 검색칸 자리: 화면에서 남는 공간에 대한 비율 (0~1). 옮긴 적이 없으면 NaN 이고 기본 자리에 둔다. */
	private double anchorX = Double.NaN;
	private double anchorY = Double.NaN;
	/** 채팅 검색 키로 채팅을 여는 중인지. 그때 붙는 검색칸에 초점을 준다. */
	private boolean focusOnOpen;

	public ChatSearchModule() {
		super("chat_search", true);
	}

	/** 끄면 검색을 풀고 채팅창을 원래대로 돌린다. 검색 기록은 지우지 않는다. */
	@Override
	public void setEnabled(boolean enabled) {
		super.setEnabled(enabled);

		if (!enabled && !query.isEmpty()) {
			setQuery(Minecraft.getInstance().gui.getChat(), "");
		}
	}

	/**
	 * 채팅창에 들어온 메시지(시간을 붙인 뒤)를 기록하고, 채팅창에 보일 메시지를 돌려준다.
	 * 검색 중이면 검색어와 맞을 때 맞는 부분을 강조한 복사본을, 맞지 않으면 null 을 돌려준다 (채팅창에 넣지 않는다).
	 */
	public GuiMessage record(GuiMessage message) {
		if (!isEnabled()) {
			return message;
		}

		Entry entry = new Entry(message, fold(visibleBody(message.content())));
		log.addLast(entry);

		if (log.size() > LOG_LIMIT) {
			log.removeFirst();
		}

		if (!filtering()) {
			return message;
		}

		if (!entry.text().contains(folded)) {
			return null;
		}

		matchCount++;
		return highlight(entry);
	}

	/** 서버가 지운 메시지를 기록에서 뺀다 (검색 결과에 지운 내용이 다시 보이지 않게). */
	public void forget(GuiMessage message) {
		log.removeIf(entry -> entry.message() == message);
	}

	/** 검색어를 바꾸고 채팅창 표시를 다시 만든다. 빈 검색어면 원래 채팅창으로 돌아간다. */
	public void setQuery(ChatComponent chat, String query) {
		String next = isEnabled() ? query : "";

		if (next.equals(this.query)) {
			return;
		}

		this.query = next;
		folded = fold(next);
		// 바닐라가 표시 줄을 다시 만드는 곳(refreshTrimmedMessages)을 ChatComponentMixin 이 감싸서, 검색 중이면 results() 로 채운다.
		chat.rescaleChat();
	}

	public String query() {
		return query;
	}

	/** 채팅창이 검색 결과를 보여 주는 중인지. */
	public boolean filtering() {
		return isEnabled() && !query.isEmpty();
	}

	/** 검색어와 맞는 메시지 수 (보여 주는 최대 수를 넘는 것까지). */
	public int matchCount() {
		return matchCount;
	}

	/**
	 * 검색어와 맞는 메시지를 최근 것부터 최대 SHOW_LIMIT 개 골라, 맞는 부분을 강조한 복사본으로 오래된 것부터 돌려준다.
	 * 맞는 메시지 수는 SHOW_LIMIT 를 넘는 것까지 센다.
	 */
	public List<GuiMessage> results() {
		List<GuiMessage> shown = new ArrayList<>();
		matchCount = 0;

		for (Iterator<Entry> newestFirst = log.descendingIterator(); newestFirst.hasNext(); ) {
			Entry entry = newestFirst.next();

			if (entry.text().contains(folded)) {
				matchCount++;

				if (shown.size() < SHOW_LIMIT) {
					shown.add(highlight(entry));
				}
			}
		}

		Collections.reverse(shown);
		return shown;
	}

	/** 검색칸 오른쪽에 보일 개수 글자. 검색 중이 아니면 null. */
	public Component countText() {
		if (!filtering()) {
			return null;
		}

		if (matchCount == 0) {
			return Component.translatable("cafeteria.chat_search.none");
		}

		return matchCount > SHOW_LIMIT
			? Component.translatable("cafeteria.chat_search.more", SHOW_LIMIT)
			: Component.translatable("cafeteria.chat_search.count", matchCount);
	}

	/** 채팅 검색 키: 바닐라 채팅 키와 같은 방법으로 채팅을 열고, 붙는 검색칸에 바로 초점을 준다. */
	public void openChat(Minecraft minecraft) {
		focusOnOpen = true;

		try {
			((MinecraftInvoker) minecraft).cafeteria$openChatScreen("");
		} finally {
			focusOnOpen = false;
		}
	}

	/**
	 * 채팅 화면이 만들어질 때마다(창 크기가 바뀔 때 포함) 검색칸을 붙이고, 이 화면에만 쓰는 입력 처리를 건다.
	 * Fabric 은 화면을 다시 만들 때 화면별 이벤트를 새로 만들므로 붙일 때마다 다시 건다.
	 */
	public void attach(Minecraft minecraft, ChatScreen screen) {
		if (!isEnabled()) {
			return;
		}

		ChatComponent chat = minecraft.gui.getChat();
		EditBox input = ((ChatScreenAccessor) screen).cafeteria$input();
		// 창 크기가 바뀌면 바닐라가 위젯을 모두 지우고 다시 만들므로, 그때마다 새 검색칸을 지금 검색어로 붙인다.
		ChatSearchBar bar = new ChatSearchBar(minecraft, screen.width, screen.height, query, value -> setQuery(chat, value));
		Screens.getButtons(screen).add(bar);
		// 바닐라 입력칸은 초점을 놓지 않게 돼 있다. 검색칸에 초점이 있을 때 입력칸의 커서가 같이 깜빡이지 않게 놓을 수 있게 한다.
		input.setCanLoseFocus(true);

		if (focusOnOpen) {
			screen.setFocused(bar);
		}

		// 검색칸에서는 Enter·↑·↓·Tab 을 막는다. 바닐라는 이 키를 초점과 상관없이 채팅 입력칸에 쓴다 (보내기, 보낸 기록 넘기기, 초점 옮기기).
		ScreenKeyboardEvents.allowKeyPress(screen).register((current, key, scancode, modifiers) -> current.getFocused() != bar || !blocked(key));
		// 검색칸 위의 클릭은 그 아래의 채팅 줄(링크 등)보다 검색칸이 먼저 받는다.
		ScreenMouseEvents.allowMouseClick(screen).register((current, mouseX, mouseY, button) -> {
			if (!bar.isMouseOver(mouseX, mouseY)) {
				return true;
			}

			if (bar.mouseClicked(mouseX, mouseY, button)) {
				current.setFocused(bar);

				if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
					current.setDragging(true);
				}
			}

			return false;
		});
		// 바닐라는 입력칸을 눌러도 초점을 옮기지 않는다 (원래 다른 칸이 없으므로). 검색칸에 초점이 있으면 입력칸으로 옮긴다.
		ScreenMouseEvents.beforeMouseClick(screen).register((current, mouseX, mouseY, button) -> {
			if (current.getFocused() == bar && input.isMouseOver(mouseX, mouseY)) {
				current.setFocused(input);
			}
		});
		// 채팅을 닫으면 검색을 지우고 채팅창을 원래대로.
		ScreenEvents.remove(screen).register(current -> setQuery(chat, ""));
	}

	private static boolean blocked(int key) {
		return key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER || key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_DOWN || key == GLFW.GLFW_KEY_TAB;
	}

	/** 검색칸 왼쪽 위 (화면 좌표). 옮긴 적이 없으면 기본 자리: 채팅창 왼쪽, 채팅창이 가장 높을 때(초점 높이)의 위 끝 바로 위. 항상 화면 안이다. */
	public int[] position(Minecraft minecraft, int screenWidth, int screenHeight) {
		int freeX = Math.max(0, screenWidth - ChatSearchBar.WIDTH);
		int freeY = Math.max(0, screenHeight - ChatSearchBar.HEIGHT);

		if (Double.isNaN(anchorX) || Double.isNaN(anchorY)) {
			return new int[] {Math.min(DEFAULT_X, freeX), Mth.clamp(defaultY(minecraft, screenHeight), 0, freeY)};
		}

		return new int[] {(int) Math.round(anchorX * freeX), (int) Math.round(anchorY * freeY)};
	}

	/** 검색칸을 (x, y) 로 옮긴다 (손잡이를 끌 때). 창 크기가 바뀌어도 화면 안의 같은 비율 자리에 오도록 남는 공간에 대한 비율로 둔다. */
	public void setPosition(double x, double y, int screenWidth, int screenHeight) {
		int freeX = screenWidth - ChatSearchBar.WIDTH;
		int freeY = screenHeight - ChatSearchBar.HEIGHT;
		anchorX = freeX <= 0 ? 0.0 : Mth.clamp(x / freeX, 0.0, 1.0);
		anchorY = freeY <= 0 ? 0.0 : Mth.clamp(y / freeY, 0.0, 1.0);
	}

	public void resetPosition() {
		anchorX = Double.NaN;
		anchorY = Double.NaN;
	}

	/** 설정 화면의 "위치 초기화" 버튼. */
	@Override
	public List<ModuleAction> actions() {
		return List.of(new ModuleAction("chat_search_reset_position", () -> {
			resetPosition();
			ConfigManager.save();
		}));
	}

	@Override
	public JsonObject toJson() {
		JsonObject json = super.toJson();

		if (!Double.isNaN(anchorX) && !Double.isNaN(anchorY)) {
			json.addProperty("x", anchorX);
			json.addProperty("y", anchorY);
		}

		return json;
	}

	@Override
	public void fromJson(JsonObject json) {
		super.fromJson(json);
		anchorX = readAnchor(json.get("x"));
		anchorY = readAnchor(json.get("y"));
	}

	/** 저장된 자리 비율. 없거나 숫자가 아니면 NaN (기본 자리). */
	private static double readAnchor(JsonElement json) {
		if (json == null || !json.isJsonPrimitive() || !json.getAsJsonPrimitive().isNumber()) {
			return Double.NaN;
		}

		double value = json.getAsDouble();
		return Double.isNaN(value) ? Double.NaN : Mth.clamp(value, 0.0, 1.0);
	}

	/** 기본 자리의 위쪽: 바닐라가 채팅을 그릴 때와 같은 계산으로 구한, 초점 높이일 때 채팅창 위 끝의 바로 위. */
	private static int defaultY(Minecraft minecraft, int screenHeight) {
		ChatComponent chat = minecraft.gui.getChat();
		double scale = chat.getScale();
		int lineHeight = (int) (9.0 * (minecraft.options.chatLineSpacing().get() + 1.0));
		int lines = ChatComponent.getHeight(minecraft.options.chatHeightFocused().get()) / lineHeight;
		// 채팅창 아랫변은 화면 아래에서 40 위이고, 배율을 곱한 좌표에서 줄 수만큼 올라간 곳이 위 끝이다.
		double top = (Mth.floor((screenHeight - 40) / scale) - lines * lineHeight) * scale;
		return Mth.floor(top) - ChatSearchBar.HEIGHT - 1;
	}

	/**
	 * 메시지 본문에서 검색어와 맞는 부분만 노란색 밑줄로 바꾼 복사본. 받은 시각·서명·태그와 글자의 클릭·마우스 올림 동작은 그대로 둔다.
	 * 시간을 붙인 메시지는 시간을 그대로 두고 다시 묶는다 (그래야 줄바꿈 들여쓰기와 채팅 복사가 그대로 동작한다).
	 */
	private GuiMessage highlight(Entry entry) {
		GuiMessage message = entry.message();
		Component[] parts = ChatTimeModule.split(message.content());
		BitSet marked = new BitSet(entry.text().length());

		for (int at = entry.text().indexOf(folded); at >= 0; at = entry.text().indexOf(folded, at + 1)) {
			marked.set(at, at + folded.length());
		}

		MutableComponent body = Component.empty();
		StringBuilder run = new StringBuilder();
		Style[] runStyle = {null};
		int[] offset = {0};
		// 글자마다 실제로 보이는 모양(색 코드까지 적용한 스타일)을 받아서, 모양이 같은 글자끼리 한 조각으로 다시 만든다.
		// offset 은 그 글자가 검색용 글자(entry.text)에서 시작하는 자리다. 검색용 글자를 만들 때와 같은 순서·같은 소문자 변환으로 센다.
		StringDecomposer.iterateFormatted(parts != null ? parts[1] : message.content(), Style.EMPTY, (index, style, codePoint) -> {
			Style shown = marked.get(offset[0]) ? style.withColor(HIGHLIGHT).withUnderlined(true) : style;
			offset[0] += Character.charCount(Character.toLowerCase(codePoint));

			if (run.length() > 0 && !shown.equals(runStyle[0])) {
				body.append(Component.literal(run.toString()).setStyle(runStyle[0]));
				run.setLength(0);
			}

			runStyle[0] = shown;
			run.appendCodePoint(codePoint);
			return true;
		});

		if (run.length() > 0) {
			body.append(Component.literal(run.toString()).setStyle(runStyle[0]));
		}

		Component content = parts != null ? ChatTimeModule.join(parts[0], body) : body;
		return new GuiMessage(message.addedTime(), content, message.signature(), message.tag());
	}

	/** 화면에 보이는 본문 글자: 채팅 시간은 빼고, 색 코드(§)는 적용해서 보이는 글자만. */
	private static String visibleBody(Component content) {
		Component[] parts = ChatTimeModule.split(content);
		StringBuilder text = new StringBuilder();
		StringDecomposer.iterateFormatted(parts != null ? parts[1] : content, Style.EMPTY, (index, style, codePoint) -> {
			text.appendCodePoint(codePoint);
			return true;
		});
		return text.toString();
	}

	/** 글자 하나씩 소문자로 바꾼다 (찾은 자리를 강조할 글자에 그대로 맞출 수 있게, 글자 단위로만 바꾼다). */
	private static String fold(String text) {
		StringBuilder folded = new StringBuilder(text.length());
		text.codePoints().forEach(codePoint -> folded.appendCodePoint(Character.toLowerCase(codePoint)));
		return folded.toString();
	}
}
