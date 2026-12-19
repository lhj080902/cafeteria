package io.github.lhj080902.cafeteria.compat;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;

/**
 * 그리기 객체 (26.3 의 GuiGraphicsExtractor). 공통 코드는 이것으로만 그린다. 메서드마다 그 판의 바닐라 호출을 그대로 부른다.
 * 색은 모두 알파를 넣은 8자리(0xAARRGGBB)로 준다 (26.x 는 알파가 0 이면 그리지 않는다).
 * 그리는 곳(HUD 층, 화면, 믹스인)마다 한 프레임에 하나 만들어 넘겨 준다. 요소나 그리기마다 만들지 않는다.
 */
public final class Canvas {
	/** 체력바의 하트(바탕과 꽉 찬 하트)와 갑옷 그림 (heartIcon, armorIcon). */
	private static final Identifier HEART_CONTAINER = Identifier.withDefaultNamespace("hud/heart/container");
	private static final Identifier HEART_FULL = Identifier.withDefaultNamespace("hud/heart/full");
	private static final Identifier ARMOR_FULL = Identifier.withDefaultNamespace("hud/armor_full");
	/** 하트와 갑옷 그림의 크기. */
	private static final int ICON = 9;

	/** 마지막으로 감싼 Canvas (of). 그리는 스레드에서만 쓴다. */
	private static Canvas last;

	private final GuiGraphicsExtractor graphics;

	public Canvas(GuiGraphicsExtractor graphics) {
		this.graphics = graphics;
	}

	/**
	 * 이 그리기 객체를 감싼 Canvas. 바로 앞에 감싼 것과 같은 그리기 객체면 그 Canvas 를 다시 준다.
	 * 바닐라는 한 프레임의 화면과 위젯에 같은 그리기 객체를 넘기므로, 화면·위젯이 그릴 때마다 불러도 프레임마다 하나만 만든다.
	 * 그리는 스레드에서만 부른다.
	 */
	public static Canvas of(GuiGraphicsExtractor graphics) {
		Canvas canvas = last;

		if (canvas == null || canvas.graphics != graphics) {
			canvas = new Canvas(graphics);
			last = canvas;
		}

		return canvas;
	}

	/** 감싼 바닐라 그리기 객체. compat 과 믹스인만 부른다. */
	public GuiGraphicsExtractor raw() {
		return graphics;
	}

	/** 화면의 GUI 폭. */
	public int width() {
		return graphics.guiWidth();
	}

	/** 화면의 GUI 높이. */
	public int height() {
		return graphics.guiHeight();
	}

	public void fill(int left, int top, int right, int bottom, int color) {
		graphics.fill(left, top, right, bottom, color);
	}

	/** 위(from)에서 아래(to)로 바뀌는 색. */
	public void fillGradient(int left, int top, int right, int bottom, int from, int to) {
		graphics.fillGradient(left, top, right, bottom, from, to);
	}

	/** 1픽셀 테두리. */
	public void outline(int x, int y, int width, int height, int color) {
		graphics.outline(x, y, width, height, color);
	}

	/** 그림자 있는 글자. */
	public void text(Font font, String text, int x, int y, int color) {
		graphics.text(font, text, x, y, color);
	}

	public void text(Font font, String text, int x, int y, int color, boolean shadow) {
		graphics.text(font, text, x, y, color, shadow);
	}

	/** 그림자 있는 글자. */
	public void text(Font font, Component text, int x, int y, int color) {
		graphics.text(font, text, x, y, color);
	}

	public void text(Font font, Component text, int x, int y, int color, boolean shadow) {
		graphics.text(font, text, x, y, color, shadow);
	}

	/** 그림자 있는 글자. */
	public void text(Font font, FormattedCharSequence text, int x, int y, int color) {
		graphics.text(font, text, x, y, color);
	}

	public void text(Font font, FormattedCharSequence text, int x, int y, int color, boolean shadow) {
		graphics.text(font, text, x, y, color, shadow);
	}

	/** centerX 에 가운데를 맞춘 그림자 있는 글자. */
	public void centeredText(Font font, Component text, int centerX, int y, int color) {
		graphics.centeredText(font, text, centerX, y, color);
	}

	/** 바닐라 타이틀처럼, 접근성 설정의 "글자 배경"이 투명하지 않으면 글자 둘레로 2씩 넓은 배경(폭 width)을 깔고 그림자 있는 글자를 그린다. */
	public void textWithBackdrop(Font font, Component text, int x, int y, int width, int color) {
		graphics.textWithBackdrop(font, text, x, y, width, color);
	}

	public void item(ItemStack stack, int x, int y) {
		graphics.item(stack, x, y);
	}

	/** 바닐라의 내구도 게이지와 개수. count 가 null 이면 개수 글자도 바닐라대로 한다. */
	public void itemDecorations(Font font, ItemStack stack, int x, int y, String count) {
		if (count == null) {
			graphics.itemDecorations(font, stack, x, y);
		} else {
			graphics.itemDecorations(font, stack, x, y, count);
		}
	}

	/** 효과 아이콘 (바닐라가 화면 오른쪽 위에 그리는 그림)을 size×size 로 그린다. */
	public void effectIcon(MobEffectInstance effect, int x, int y, int size) {
		graphics.blitSprite(RenderPipelines.GUI_TEXTURED, Hud.getMobEffectSprite(effect.getEffect()), x, y, size, size);
	}

	/** 하트 바탕 위에 꽉 찬 하트 (9×9, 바닐라 HUD 의 체력 하트와 같은 그림). */
	public void heartIcon(int x, int y) {
		graphics.blitSprite(RenderPipelines.GUI_TEXTURED, HEART_CONTAINER, x, y, ICON, ICON);
		graphics.blitSprite(RenderPipelines.GUI_TEXTURED, HEART_FULL, x, y, ICON, ICON);
	}

	/** 꽉 찬 갑옷 (9×9, 바닐라 HUD 의 방어도와 같은 그림). */
	public void armorIcon(int x, int y) {
		graphics.blitSprite(RenderPipelines.GUI_TEXTURED, ARMOR_FULL, x, y, ICON, ICON);
	}

	public void push() {
		graphics.pose().pushMatrix();
	}

	public void pop() {
		graphics.pose().popMatrix();
	}

	public void translate(float x, float y) {
		graphics.pose().translate(x, y);
	}

	public void scale(float factor) {
		graphics.pose().scale(factor, factor);
	}

	/** 아무것도 하지 않는다. 26.3 의 GUI 는 깊이가 없고 겹치는 것을 그린 차례대로 위에 쌓는다. */
	public void raise(float depth) {
	}

	/** 이 뒤에 그리는 것을 이 사각형 안으로 자른다 (endClip 까지). */
	public void clip(int left, int top, int right, int bottom) {
		graphics.enableScissor(left, top, right, bottom);
	}

	public void endClip() {
		graphics.disableScissor();
	}

	/** body 를 그대로 부른다. 26.3 은 그릴 것을 모았다가 프레임 끝에 한꺼번에 그린다. */
	public void batch(Runnable body) {
		body.run();
	}
}
