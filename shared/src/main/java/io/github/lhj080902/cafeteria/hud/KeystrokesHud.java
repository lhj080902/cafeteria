package io.github.lhj080902.cafeteria.hud;

import io.github.lhj080902.cafeteria.compat.Canvas;
import io.github.lhj080902.cafeteria.module.setting.BooleanSetting;
import io.github.lhj080902.cafeteria.module.setting.ColorSetting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.Font;

import java.util.ArrayList;
import java.util.List;

/** 이동 키(WASD)와 마우스 버튼, 스페이스바가 눌렸는지 보여 주는 키스트로크 HUD. */
public class KeystrokesHud extends HudElement {
	private static final int KEY = 20;
	private static final int GAP = 2;
	private static final int WIDTH = KEY * 3 + GAP * 2;
	private static final int MOUSE_WIDTH = (WIDTH - GAP) / 2;
	private static final int SPACE_HEIGHT = 12;

	public final BooleanSetting mouseButtons = add(new BooleanSetting("keys_mouse", true));
	public final BooleanSetting spaceBar = add(new BooleanSetting("keys_space", true));
	public final ColorSetting textColor = add(new ColorSetting("text_color", 0xFFFFFFFF));
	public final ColorSetting pressedColor = add(new ColorSetting("keys_pressed_color", 0xFFFFFFFF));

	public KeystrokesHud(double anchorX, double anchorY) {
		super("keystrokes", true, anchorX, anchorY);
	}

	@Override
	protected int contentWidth(Minecraft minecraft) {
		return WIDTH;
	}

	@Override
	protected int contentHeight(Minecraft minecraft) {
		int height = KEY * 2 + GAP;

		if (mouseButtons.get()) {
			height += GAP + KEY;
		}

		if (spaceBar.get()) {
			height += GAP + SPACE_HEIGHT;
		}

		return height;
	}

	/** 글자가 있는 키 하나. 높이는 모두 KEY 다. */
	private record Key(int x, int y, int width, String label, boolean down) {
	}

	private List<Key> keys(Options options) {
		int row = KEY + GAP;
		List<Key> keys = new ArrayList<>();
		keys.add(new Key(KEY + GAP, 0, KEY, label(options.keyUp), options.keyUp.isDown()));
		keys.add(new Key(0, row, KEY, label(options.keyLeft), options.keyLeft.isDown()));
		keys.add(new Key(KEY + GAP, row, KEY, label(options.keyDown), options.keyDown.isDown()));
		keys.add(new Key((KEY + GAP) * 2, row, KEY, label(options.keyRight), options.keyRight.isDown()));

		if (mouseButtons.get()) {
			keys.add(new Key(0, row * 2, MOUSE_WIDTH, "LMB", options.keyAttack.isDown()));
			keys.add(new Key(MOUSE_WIDTH + GAP, row * 2, MOUSE_WIDTH, "RMB", options.keyUse.isDown()));
		}

		return keys;
	}

	/** 바탕을 모두 그린 다음 글자를 모두 그린다. 키마다 번갈아 그리면 1.x 는 그리기 호출이 2번이 아니라 13번 나간다 (26.x 는 겹치지 않는 것끼리 게임이 모아서 그린다). */
	@Override
	protected void draw(Canvas canvas, Minecraft minecraft) {
		Font font = minecraft.font;
		List<Key> keys = keys(minecraft.options);

		for (Key key : keys) {
			canvas.fill(key.x(), key.y(), key.x() + key.width(), key.y() + KEY, background(key.down()));
		}

		if (spaceBar.get()) {
			int y = contentHeight(minecraft) - SPACE_HEIGHT;
			boolean down = minecraft.options.keyJump.isDown();
			canvas.fill(0, y, WIDTH, y + SPACE_HEIGHT, background(down));
			canvas.fill(WIDTH / 2 - 14, y + SPACE_HEIGHT / 2 - 1, WIDTH / 2 + 14, y + SPACE_HEIGHT / 2 + 1, foreground(down));
		}

		for (Key key : keys) {
			canvas.text(font, key.label(), key.x() + (key.width() - font.width(key.label())) / 2 + 1, key.y() + (KEY - font.lineHeight) / 2 + 1, foreground(key.down()), false);
		}
	}

	private int background(boolean down) {
		return down ? 0xC0000000 | pressedColor.get() & 0xFFFFFF : 0x80000000;
	}

	/** 눌린 키는 밝은 배경 위에 그려지므로, 배경 밝기에 따라 검정/글자색을 고른다. */
	private int foreground(boolean down) {
		if (!down) {
			return textColor.get() | 0xFF000000;
		}

		int color = pressedColor.get();
		int brightness = ((color >> 16 & 0xFF) * 299 + (color >> 8 & 0xFF) * 587 + (color & 0xFF) * 114) / 1000;
		return brightness > 140 ? 0xFF000000 : 0xFFFFFFFF;
	}

	/** 키 설정에서 바꾼 키 이름을 그대로 보여 준다. 너무 긴 이름은 앞 세 글자만 쓴다. */
	private static String label(KeyMapping key) {
		String name = key.getTranslatedKeyMessage().getString().toUpperCase(java.util.Locale.ROOT);
		return name.length() > 3 ? name.substring(0, 3) : name;
	}
}
