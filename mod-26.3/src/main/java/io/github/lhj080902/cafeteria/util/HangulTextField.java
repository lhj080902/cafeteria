package io.github.lhj080902.cafeteria.util;

/**
 * 한글 채팅을 표지판(TextFieldHelper, TextFieldHelperMixin 이 더한다)과 책 본문(MultilineTextField, MultilineTextFieldMixin 이 더한다)의
 * 입력에도 쓰기 위한 연결. 책 본문은 입력칸(MultiLineEditBox)이 글자를 받아 MultilineTextField 에 바로 넣어서,
 * MultiLineEditBoxMixin 이 이것으로 조합을 부른다.
 */
public interface HangulTextField {
	/** 한글로 칠 때 영문 자판 글자를 조합해 넣는다. 넣었으면 참, 한글 자판에 없는 글자이거나 한글 상태가 아니면 거짓 (바닐라가 넣는다). */
	boolean cafeteria$typeHangul(char character);
}
