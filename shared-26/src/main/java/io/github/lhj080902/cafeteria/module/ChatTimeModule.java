package io.github.lhj080902.cafeteria.module;

import com.google.common.collect.MapMaker;
import io.github.lhj080902.cafeteria.module.setting.BooleanSetting;
import io.github.lhj080902.cafeteria.module.setting.ColorSetting;
import io.github.lhj080902.cafeteria.module.setting.ModeSetting;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.Locale;
import java.util.Set;

/** 채팅 시간. 채팅창에 올라오는 메시지 왼쪽에 받은 시각을 붙인다. 켠 뒤에 올라온 메시지부터 적용된다. */
public class ChatTimeModule extends Module {
	private static final DateTimeFormatter HOUR_MINUTE = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);
	private static final DateTimeFormatter HOUR_MINUTE_SECOND = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.ROOT);
	private static final DateTimeFormatter TWELVE_HOUR_KOREAN = DateTimeFormatter.ofPattern("a h:mm", Locale.KOREAN);
	private static final DateTimeFormatter TWELVE_HOUR_ENGLISH = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);

	public final ModeSetting format = add(new ModeSetting("chat_time_format", "hm24", "hm24", "hms24", "hm12"));
	public final ColorSetting color = add(new ColorSetting("chat_time_color", 0xFFAAAAAA));
	public final BooleanSetting brackets = add(new BooleanSetting("chat_time_brackets", true));

	/**
	 * 시간을 붙인 메시지들. 줄바꿈할 때 시간과 본문을 나눠서, 둘째 줄부터를 본문 첫 글자에 맞춰 들여 쓰는 데 쓴다 (GuiMessageMixin).
	 * 같은 객체인지로만 찾고, 채팅창에서 지워진 메시지는 저절로 빠진다.
	 */
	private static final Set<Component> DECORATED = Collections.newSetFromMap(new MapMaker().weakKeys().makeMap());

	/** 시간을 붙인 메시지면 [시간, 본문], 아니면 null. */
	public static Component[] split(Object message) {
		if (message instanceof Component component && DECORATED.contains(component) && component.getSiblings().size() == 2) {
			return new Component[] {component.getSiblings().get(0), component.getSiblings().get(1)};
		}

		return null;
	}

	/**
	 * 시간과 본문을 시간을 붙인 메시지로 묶는다. split 이 다시 나눌 수 있게 적어 둔다.
	 * 채팅 검색이 본문의 글자 모양만 바꾼 복사본을 만들 때도 쓴다 (그래야 들여쓰기와 채팅 복사가 그대로 동작한다).
	 */
	public static Component join(Component time, Component body) {
		// 빈 컴포넌트를 뿌리로 써서, 시간 글자의 색이 원래 메시지로 번지지 않게 한다.
		Component joined = Component.empty().append(time).append(body);
		DECORATED.add(joined);
		return joined;
	}

	public ChatTimeModule() {
		super("chat_time", true);
	}

	/** 채팅창에 넣을 메시지에 지금 시각을 붙인다. 모듈이 꺼져 있으면 그대로 돌려준다. */
	public GuiMessage decorate(GuiMessage message) {
		if (!isEnabled()) {
			return message;
		}

		return new GuiMessage(message.addedTime(), withTime(message.content(), LocalTime.now()), message.signature(), message.source(), message.tag());
	}

	public Component withTime(Component content, LocalTime time) {
		String text = formatTime(time);

		if (brackets.get()) {
			text = "[" + text + "]";
		}

		return join(Component.literal(text + " ").withStyle(style -> style.withColor(TextColor.fromRgb(color.get() & 0xFFFFFF))), content);
	}

	public String formatTime(LocalTime time) {
		if (format.is("hms24")) {
			return HOUR_MINUTE_SECOND.format(time);
		}

		if (format.is("hm12")) {
			return (isKorean() ? TWELVE_HOUR_KOREAN : TWELVE_HOUR_ENGLISH).format(time);
		}

		return HOUR_MINUTE.format(time);
	}

	private static boolean isKorean() {
		Minecraft minecraft = Minecraft.getInstance();
		return minecraft != null && minecraft.getLanguageManager().getSelected().startsWith("ko");
	}
}
