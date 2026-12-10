package io.github.lhj080902.cafeteria.util;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * 두벌식 한글 조합기. 영문 자판으로 친 글자(r, k, s ...)를 받아 지금 조합 중인 한 글자를 만든다.
 * 입력창은 결과(지울 글자 수, 넣을 글자)대로 고치기만 하면 된다. Minecraft 와 상관없는 순수한 계산이라 게임 테스트에서 바로 검사한다.
 */
public final class HangulComposer {
	/** 한 번의 입력으로 입력창에서 커서 앞 글자를 delete 개 지우고 insert 를 넣는다. */
	public record Edit(int delete, String insert) {
	}

	private static final String CHO = "ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎ";
	private static final String JUNG = "ㅏㅐㅑㅒㅓㅔㅕㅖㅗㅘㅙㅚㅛㅜㅝㅞㅟㅠㅡㅢㅣ";
	/** 받침. 0번(받침 없음)은 자리만 차지한다. */
	private static final String JONG = " ㄱㄲㄳㄴㄵㄶㄷㄹㄺㄻㄼㄽㄾㄿㅀㅁㅂㅄㅅㅆㅇㅈㅊㅋㅌㅍㅎ";
	/** 영문 자판 → 자모. 대문자는 쌍자음·ㅒ·ㅖ 만 따로 있고 나머지는 소문자와 같다. */
	private static final String KEYS = "qwertyuiopasdfghjklzxcvbnm";
	private static final String JAMO = "ㅂㅈㄷㄱㅅㅛㅕㅑㅐㅔㅁㄴㅇㄹㅎㅗㅓㅏㅣㅋㅌㅊㅍㅠㅜㅡ";
	private static final String SHIFT_KEYS = "QWERTOP";
	private static final String SHIFT_JAMO = "ㅃㅉㄸㄲㅆㅒㅖ";
	private static final String[] VOWEL_PAIRS = {"ㅗㅏㅘ", "ㅗㅐㅙ", "ㅗㅣㅚ", "ㅜㅓㅝ", "ㅜㅔㅞ", "ㅜㅣㅟ", "ㅡㅣㅢ"};
	private static final String[] FINAL_PAIRS = {"ㄱㅅㄳ", "ㄴㅈㄵ", "ㄴㅎㄶ", "ㄹㄱㄺ", "ㄹㅁㄻ", "ㄹㅂㄼ", "ㄹㅅㄽ", "ㄹㅌㄾ", "ㄹㅍㄿ", "ㄹㅎㅀ", "ㅂㅅㅄ"};

	/** 지금 조합 중인 글자: 초성·중성·종성(없으면 0 문자). */
	private char cho;
	private char jung;
	private char jong;
	/** 지우기(Backspace)로 한 단계씩 되돌리기 위한 이전 상태. */
	private final Deque<char[]> history = new ArrayDeque<>();

	/** 영문 자판 글자를 자모로 바꾼다. 한글 자판에 없는 글자면 0. */
	public static char jamo(char key) {
		int shifted = SHIFT_KEYS.indexOf(key);

		if (shifted >= 0) {
			return SHIFT_JAMO.charAt(shifted);
		}

		int index = KEYS.indexOf(Character.toLowerCase(key));
		return index >= 0 ? JAMO.charAt(index) : 0;
	}

	/**
	 * 입력칸에 들어온 글자(코드 포인트)를 type 에 넘길 글자로 바꾼다. 26.3 의 글자 입력은 코드 포인트 하나로 온다.
	 * char 하나에 담기지 않는 글자는 0 으로 바꿔서, 한글 자판에 없는 글자처럼 조합을 끝내고 입력칸이 그대로 넣게 한다
	 * (그냥 char 로 자르면 U+10061 이 'a' 가 되는 것처럼 엉뚱한 자판 글자가 된다).
	 */
	public static char key(int codepoint) {
		return Character.isBmpCodePoint(codepoint) ? (char) codepoint : 0;
	}

	public boolean isComposing() {
		return cho != 0 || jung != 0;
	}

	public void reset() {
		cho = 0;
		jung = 0;
		jong = 0;
		history.clear();
	}

	/** 지금 조합 중인 글자 (없으면 빈 문자열). */
	public String current() {
		return render(cho, jung, jong);
	}

	/** 영문 자판 글자 하나를 넣는다. 한글 자판에 없는 글자면 null (조합은 그대로 둔다). */
	public Edit type(char key) {
		char input = jamo(key);

		if (input == 0) {
			return null;
		}

		int before = current().length();
		String committed = JUNG.indexOf(input) >= 0 ? addVowel(input) : addConsonant(input);
		return new Edit(before, committed + current());
	}

	/** 조합 중인 글자를 한 단계 되돌린다. 조합 중이 아니면 null. */
	public Edit backspace() {
		if (!isComposing()) {
			return null;
		}

		int before = current().length();
		char[] previous = history.pollLast();

		if (previous == null) {
			reset();
		} else {
			cho = previous[0];
			jung = previous[1];
			jong = previous[2];
		}

		return new Edit(before, current());
	}

	private String addConsonant(char consonant) {
		if (cho != 0 && jung != 0) {
			if (jong == 0 && JONG.indexOf(consonant) > 0) {
				remember();
				jong = consonant;
				return "";
			}

			char pair = pair(FINAL_PAIRS, jong, consonant);

			if (jong != 0 && pair != 0) {
				remember();
				jong = pair;
				return "";
			}
		}

		String committed = current();
		reset();
		cho = consonant;
		return committed;
	}

	private String addVowel(char vowel) {
		if (jong != 0) {
			// 받침이 다음 글자의 초성으로 넘어간다. 겹받침이면 뒤쪽 하나만 넘어간다.
			char moved = jong;
			char kept = 0;

			for (String pair : FINAL_PAIRS) {
				if (pair.charAt(2) == jong) {
					kept = pair.charAt(0);
					moved = pair.charAt(1);
				}
			}

			String committed = render(cho, jung, kept);
			reset();
			cho = moved;
			remember();
			jung = vowel;
			return committed;
		}

		if (jung != 0) {
			char pair = pair(VOWEL_PAIRS, jung, vowel);

			if (pair != 0) {
				remember();
				jung = pair;
				return "";
			}

			String committed = current();
			reset();
			jung = vowel;
			return committed;
		}

		remember();
		jung = vowel;
		return "";
	}

	private void remember() {
		history.addLast(new char[] {cho, jung, jong});
	}

	private static char pair(String[] pairs, char first, char second) {
		for (String pair : pairs) {
			if (pair.charAt(0) == first && pair.charAt(1) == second) {
				return pair.charAt(2);
			}
		}

		return 0;
	}

	private static String render(char cho, char jung, char jong) {
		if (cho != 0 && jung != 0) {
			int code = 0xAC00 + (CHO.indexOf(cho) * 21 + JUNG.indexOf(jung)) * 28 + Math.max(0, JONG.indexOf(jong));
			return String.valueOf((char) code);
		}

		if (cho != 0) {
			return String.valueOf(cho);
		}

		return jung != 0 ? String.valueOf(jung) : "";
	}
}
