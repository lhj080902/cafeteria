package io.github.lhj080902.cafeteria.hud;

import io.github.lhj080902.cafeteria.module.ModuleAction;
import io.github.lhj080902.cafeteria.module.setting.TextSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 시계. 지금 날짜와 시각을 보여 준다. 무엇을 보일지는 설정의 "형식"에서 직접 고친다.
 * 형식 글자: yyyy 년, MM 월, dd 일, E 요일, a 오전/오후, HH 시(24시간), hh 시(12시간), mm 분, ss 초.
 * 글자를 그대로 넣으려면 작은따옴표로 감싼다 (예: M'월' d'일' HH:mm). 세로 막대(|)를 넣으면 거기서 줄을 바꾼다.
 * 설정 화면에는 자주 쓰는 형식 버튼(기본 형식)과 지금 형식의 미리보기가 있다.
 */
public class ClockHud extends TextHudElement {
	public static final String DEFAULT_FORMAT = "yyyy.MM.dd (E) HH:mm";
	/** 줄을 바꾸는 글자. */
	public static final String LINE_BREAK = "|";
	/** 설정 화면의 기본 형식 버튼: 번역 키 cafeteria.action.clock_preset_<이름> 과 형식. */
	public static final String[][] PRESETS = {
		{"full", DEFAULT_FORMAT},
		{"time", "HH:mm"},
		{"seconds", "HH:mm:ss"},
		{"korean", "M'월' d'일' (E) a h:mm"},
		{"two_lines", "yyyy.MM.dd (E)|HH:mm:ss"}
	};
	private static final int PADDING = 3;

	public final TextSetting format = add(new TextSetting("clock_format", DEFAULT_FORMAT, 64));


	public ClockHud(double anchorX, double anchorY) {
		super("clock", false, anchorX, anchorY);
	}

	/** 형식에 맞춘 시각. 세로 막대(|)가 있으면 그 자리에서 줄을 바꾼다 (줄마다 하나씩). */
	public List<String> lines(LocalDateTime time) {
		List<String> lines = new ArrayList<>();

		for (String part : format.get().split("\\" + LINE_BREAK, -1)) {
			lines.add(formatLine(part, time));
		}

		return lines;
	}

	/** 여러 줄이면 줄 사이를 " / " 로 이은 한 줄 (게임 테스트와 미리보기용). */
	public String format(LocalDateTime time) {
		return String.join(" / ", lines(time));
	}

	private final java.util.Map<String, DateTimeFormatter> formatters = new java.util.HashMap<>();

	private String formatLine(String pattern, LocalDateTime time) {
		Minecraft minecraft = Minecraft.getInstance();
		boolean korean = minecraft != null && minecraft.getLanguageManager().getSelected().startsWith("ko");
		String key = korean + pattern;
		DateTimeFormatter formatter;

		if (formatters.containsKey(key)) {
			formatter = formatters.get(key);
		} else {
			try {
				formatter = pattern.isBlank() ? null : DateTimeFormatter.ofPattern(pattern, korean ? Locale.KOREAN : Locale.ENGLISH);
			} catch (IllegalArgumentException e) {
				formatter = null;
			}

			if (formatters.size() > 32) {
				formatters.clear();
			}

			formatters.put(key, formatter);
		}

		if (formatter == null) {
			return pattern.isBlank() ? "" : I18n.get("cafeteria.clock.invalid");
		}

		try {
			return formatter.format(time);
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

	@Override
	protected int contentWidth(Minecraft minecraft) {
		int widest = 0;

		for (String line : lines(LocalDateTime.now())) {
			widest = Math.max(widest, minecraft.font.width(line));
		}

		return widest + PADDING * 2;
	}

	@Override
	protected int contentHeight(Minecraft minecraft) {
		return lines(LocalDateTime.now()).size() * (minecraft.font.lineHeight + 1) + PADDING * 2 - 2;
	}

	/** 줄마다 가운데 맞춰 그린다. */
	@Override
	protected void draw(GuiGraphics graphics, Minecraft minecraft) {
		List<String> lines = lines(LocalDateTime.now());
		int width = contentWidth(minecraft);

		if (background.get()) {
			graphics.fill(0, 0, width, contentHeight(minecraft), 0x80000000);
		}

		for (int i = 0; i < lines.size(); i++) {
			String line = lines.get(i);
			graphics.drawString(minecraft.font, line, (width - minecraft.font.width(line)) / 2, PADDING + i * (minecraft.font.lineHeight + 1), textColor.get() | 0xFF000000, shadow.get());
		}
	}

	/** 설정 화면 아래쪽: 지금 형식의 미리보기. */
	@Override
	public Component status() {
		return Component.translatable("cafeteria.clock.preview", format(LocalDateTime.now()));
	}

	/** 기본 형식 버튼들(누르면 형식이 그것으로 바뀐다)과 위치 초기화. */
	@Override
	public List<ModuleAction> actions() {
		List<ModuleAction> actions = new ArrayList<>();

		for (String[] preset : PRESETS) {
			actions.add(new ModuleAction("clock_preset_" + preset[0], () -> {
				format.set(preset[1]);
				io.github.lhj080902.cafeteria.config.ConfigManager.save();
			}));
		}

		actions.addAll(super.actions());
		return actions;
	}

	/** 형식에 따라 길이가 크게 달라지므로 지금 글자에 맞춘다. */
	@Override
	protected boolean fixedWidth() {
		return false;
	}
}
