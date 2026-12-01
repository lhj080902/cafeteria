package io.github.lhj080902.cafeteria.hud;

import io.github.lhj080902.cafeteria.module.setting.TextSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * 시계. 지금 날짜와 시각을 보여 준다. 무엇을 보일지는 설정의 "형식"에서 직접 고친다.
 * 형식 글자: yyyy 년, MM 월, dd 일, E 요일, a 오전/오후, HH 시(24시간), hh 시(12시간), mm 분, ss 초.
 * 글자를 그대로 넣으려면 작은따옴표로 감싼다 (예: M'월' d'일' HH:mm).
 */
public class ClockHud extends TextHudElement {
	public static final String DEFAULT_FORMAT = "yyyy.MM.dd (E) HH:mm";

	public final TextSetting format = add(new TextSetting("clock_format", DEFAULT_FORMAT, 64));

	/** 마지막으로 만든 형식 (형식 글자나 언어가 바뀔 때만 다시 만든다). */
	private String cachedKey;
	private DateTimeFormatter cachedFormatter;

	public ClockHud(double anchorX, double anchorY) {
		super("clock", false, anchorX, anchorY);
	}

	/** 형식에 맞춘 시각. 형식이 틀렸으면 그렇다고 알려 준다. */
	public String format(LocalDateTime time) {
		String pattern = format.get();
		Minecraft minecraft = Minecraft.getInstance();
		boolean korean = minecraft != null && minecraft.getLanguageManager().getSelected().startsWith("ko");
		String key = korean + pattern;

		if (!key.equals(cachedKey)) {
			cachedKey = key;

			try {
				cachedFormatter = pattern.isBlank() ? null : DateTimeFormatter.ofPattern(pattern, korean ? Locale.KOREAN : Locale.ENGLISH);
			} catch (IllegalArgumentException e) {
				cachedFormatter = null;
			}
		}

		if (cachedFormatter == null) {
			return I18n.get("cafeteria.clock.invalid");
		}

		try {
			return cachedFormatter.format(time);
		} catch (RuntimeException e) {
			return I18n.get("cafeteria.clock.invalid");
		}
	}

	@Override
	protected String text(Minecraft minecraft) {
		return format(LocalDateTime.now());
	}

	@Override
	protected String widestText() {
		return format(LocalDateTime.of(2026, 12, 31, 23, 59, 59));
	}

	/** 형식에 따라 길이가 크게 달라지므로 지금 글자에 맞춘다. */
	@Override
	protected boolean fixedWidth() {
		return false;
	}
}
