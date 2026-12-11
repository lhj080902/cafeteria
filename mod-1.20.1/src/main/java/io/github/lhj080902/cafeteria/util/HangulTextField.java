package io.github.lhj080902.cafeteria.util;

/**
 * 한글 채팅을 표지판·책의 입력(TextFieldHelper)에도 쓰기 위한 연결 (TextFieldHelperMixin 이 더한다).
 * 책의 본문은 바닐라가 charTyped 를 거치지 않고 글자를 바로 넣어서, 책 화면이 이것으로 직접 조합을 부른다.
 */
public interface HangulTextField {
	/** 한글로 칠 때 영문 자판 글자를 조합해 넣는다. 넣었으면 참, 한글 자판에 없는 글자이거나 한글 상태가 아니면 거짓 (바닐라가 넣는다). */
	boolean cafeteria$typeHangul(char character);
}
