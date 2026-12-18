package io.github.lhj080902.cafeteria.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;

/**
 * 그리기 객체 (1.21.4 의 GuiGraphics). 공통 코드는 이것으로만 그린다. 메서드마다 그 판의 바닐라 호출을 그대로 부른다.
 * 색은 모두 알파를 넣은 8자리(0xAARRGGBB)로 준다 (26.x 는 알파가 0 이면 그리지 않는다).
 * 그리는 곳(HUD 층, 화면, 믹스인)마다 한 프레임에 하나 만들어 넘겨 준다. 요소나 그리기마다 만들지 않는다.
 */
public final class Canvas {
	/** 체력바의 하트(바탕과 꽉 찬 하트)와 갑옷 그림 (heartIcon, armorIcon). */
	private static final ResourceLocation HEART_CONTAINER = ResourceLocation.withDefaultNamespace("hud/heart/container");
	private static final ResourceLocation HEART_FULL = ResourceLocation.withDefaultNamespace("hud/heart/full");
	private static final ResourceLocation ARMOR_FULL = ResourceLocation.withDefaultNamespace("hud/armor_full");
	/** 하트와 갑옷 그림의 크기. */
	private static final int ICON = 9;

	/** 마지막으로 감싼 Canvas (of). 그리는 스레드에서만 쓴다. */
	private static Canvas last;

	private final GuiGraphics graphics;

	public Canvas(GuiGraphics graphics) {
		this.graphics = graphics;
	}

	/**
	 * 이 그리기 객체를 감싼 Canvas. 바로 앞에 감싼 것과 같은 그리기 객체면 그 Canvas 를 다시 준다.
	 * 바닐라는 한 프레임의 화면과 위젯에 같은 그리기 객체를 넘기므로, 화면·위젯이 그릴 때마다 불러도 프레임마다 하나만 만든다.
	 * 그리는 스레드에서만 부른다.
	 */
	public static Canvas of(GuiGraphics graphics) {
		Canvas canvas = last;

		if (canvas == null || canvas.graphics != graphics) {
			canvas = new Canvas(graphics);
			last = canvas;
		}

		return canvas;
	}

	/** 감싼 바닐라 그리기 객체. compat 과 믹스인만 부른다. */
	public GuiGraphics raw() {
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
		graphics.renderOutline(x, y, width, height, color);
	}

	/** 그림자 있는 글자. */
	public void text(Font font, String text, int x, int y, int color) {
		graphics.drawString(font, text, x, y, color);
	}

	public void text(Font font, String text, int x, int y, int color, boolean shadow) {
		graphics.drawString(font, text, x, y, color, shadow);
	}

	/** 그림자 있는 글자. */
	public void text(Font font, Component text, int x, int y, int color) {
		graphics.drawString(font, text, x, y, color);
	}

	public void text(Font font, Component text, int x, int y, int color, boolean shadow) {
		graphics.drawString(font, text, x, y, color, shadow);
	}

	/** 그림자 있는 글자. */
	public void text(Font font, FormattedCharSequence text, int x, int y, int color) {
		graphics.drawString(font, text, x, y, color);
	}

	public void text(Font font, FormattedCharSequence text, int x, int y, int color, boolean shadow) {
		graphics.drawString(font, text, x, y, color, shadow);
	}

	/** centerX 에 가운데를 맞춘 그림자 있는 글자. */
	public void centeredText(Font font, Component text, int centerX, int y, int color) {
		graphics.drawCenteredString(font, text, centerX, y, color);
	}

	/** 바닐라 타이틀처럼, 접근성 설정의 "글자 배경"이 투명하지 않으면 글자 둘레로 2씩 넓은 배경(폭 width)을 깔고 그림자 있는 글자를 그린다. */
	public void textWithBackdrop(Font font, Component text, int x, int y, int width, int color) {
		graphics.drawStringWithBackdrop(font, text, x, y, width, color);
	}

	public void item(ItemStack stack, int x, int y) {
		graphics.renderItem(stack, x, y);
	}

	/** 바닐라의 내구도 게이지와 개수. count 가 null 이면 개수 글자도 바닐라대로 한다. */
	public void itemDecorations(Font font, ItemStack stack, int x, int y, String count) {
		if (count == null) {
			graphics.renderItemDecorations(font, stack, x, y);
		} else {
			graphics.renderItemDecorations(font, stack, x, y, count);
		}
	}

	/** 효과 아이콘 (바닐라가 화면 오른쪽 위에 그리는 그림)을 size×size 로 그린다. */
	public void effectIcon(MobEffectInstance effect, int x, int y, int size) {
		graphics.blitSprite(RenderType::guiTextured, Minecraft.getInstance().getMobEffectTextures().get(effect.getEffect()), x, y, size, size);
	}

	/** 하트 바탕 위에 꽉 찬 하트 (9×9, 바닐라 HUD 의 체력 하트와 같은 그림). */
	public void heartIcon(int x, int y) {
		graphics.blitSprite(RenderType::guiTextured, HEART_CONTAINER, x, y, ICON, ICON);
		graphics.blitSprite(RenderType::guiTextured, HEART_FULL, x, y, ICON, ICON);
	}

	/** 꽉 찬 갑옷 (9×9, 바닐라 HUD 의 방어도와 같은 그림). */
	public void armorIcon(int x, int y) {
		graphics.blitSprite(RenderType::guiTextured, ARMOR_FULL, x, y, ICON, ICON);
	}

	public void push() {
		graphics.pose().pushPose();
	}

	public void pop() {
		graphics.pose().popPose();
	}

	public void translate(float x, float y) {
		graphics.pose().translate(x, y, 0.0F);
	}

	public void scale(float factor) {
		graphics.pose().scale(factor, factor, 1.0F);
	}

	/** 이 뒤에 그리는 것을 depth 만큼 앞으로 당긴다. 1.21.4 의 GUI 는 깊이 검사를 해서, 나중에 그려도 뒤에 있으면 가려진다. */
	public void raise(float depth) {
		graphics.pose().translate(0.0F, 0.0F, depth);
	}

	/** 이 뒤에 그리는 것을 이 사각형 안으로 자른다 (endClip 까지). */
	public void clip(int left, int top, int right, int bottom) {
		graphics.enableScissor(left, top, right, bottom);
	}

	public void endClip() {
		graphics.disableScissor();
	}

	/** body 를 그대로 부른다. 1.21.4 의 GuiGraphics 는 늘 모아 두었다가 그리는 종류가 바뀔 때만 그리기 호출을 낸다. */
	public void batch(Runnable body) {
		body.run();
	}
}
