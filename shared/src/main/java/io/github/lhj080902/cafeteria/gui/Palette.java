package io.github.lhj080902.cafeteria.gui;

/**
 * Cafeteria 화면들이 함께 쓰는 색 (0xAARRGGBB). 26.x 의 글자는 알파가 0 이면 그려지지 않으므로 모두 알파를 넣어 적는다.
 * 값은 이름을 붙이기 전에 화면마다 숫자로 적던 것 그대로다.
 */
public final class Palette {
	/** 강조색: 패널 위쪽 선, 켜진 스위치, 고른 탭의 밑줄, 묶음 제목. */
	public static final int ACCENT = 0xFFF2A65A;
	/** 패널의 바탕 (뒤가 조금 비친다). */
	public static final int PANEL = 0xE6141414;
	/** 카드·줄·납작한 버튼의 바탕. */
	public static final int CARD = 0xFF2A2A2A;
	/** 마우스를 올린 카드·납작한 버튼의 바탕. */
	public static final int CARD_HOVER = 0xFF3A3A3A;
	/** 흐린 글자 (설명, "설정 ›"). */
	public static final int DIM_TEXT = 0xFF9A9A9A;
	/** 꺼진 글자 (꺼짐, 잠긴 모듈의 이름, 고르지 않은 탭). */
	public static final int OFF_TEXT = 0xFF8A8A8A;
	/** 꺼진 스위치의 바탕. */
	public static final int SWITCH_OFF = 0xFF555555;
	/** 마우스를 올린 줄에 덮는 밝은 색. */
	public static final int ROW_HOVER = 0x14FFFFFF;
	/** 판 뒤를 어둡게 덮는 색. */
	public static final int SHADE = 0x80000000;

	private Palette() {
	}
}
