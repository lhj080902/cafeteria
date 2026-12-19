package io.github.lhj080902.cafeteria.util;

/**
 * 한글 채팅을 EditBox 가 아닌 입력에도 쓰기 위한 연결. 판마다 붙는 곳이 다르다.
 * <ul>
 *   <li>1.20.1, 1.21.4: 표지판·책의 입력(TextFieldHelper, TextFieldHelperMixin 이 더한다).
 *       책의 본문은 바닐라가 charTyped 를 거치지 않고 글자를 바로 넣어서, 책 화면이 이것으로 직접 조합을 부른다.</li>
 *   <li>26.3: 표지판(TextFieldHelper, TextFieldHelperMixin 이 더한다)과 책 본문(MultilineTextField, MultilineTextFieldMixin 이 더한다).
 *       책 본문은 입력칸(MultiLineEditBox)이 글자를 받아 MultilineTextField 에 바로 넣어서, MultiLineEditBoxMixin 이 이것으로 조합을 부른다.</li>
 *   <li>26.4: 책 본문(MultilineTextField, MultilineTextFieldMixin 이 더한다). 조합은 26.3 과 같이 MultiLineEditBoxMixin 이 부른다.</li>
 * </ul>
 */
public interface HangulTextField {
	/** 한글로 칠 때 영문 자판 글자를 조합해 넣는다. 넣었으면 참, 한글 자판에 없는 글자이거나 한글 상태가 아니면 거짓 (바닐라가 넣는다). */
	boolean cafeteria$typeHangul(char character);
}
