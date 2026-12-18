package io.github.lhj080902.cafeteria.util;

/** 채팅 검색: 채팅창(ChatComponent)의 표시 줄을 검색 결과로 바꾸고 되돌린다 (ChatComponentMixin 이 더한다). */
public interface ChatSearchView {
	/** 검색을 시작한다. 지금 표시 줄과 스크롤 자리를 남겨 둔다. */
	void cafeteria$beginSearch();

	/** 표시 줄을 지금 검색 결과로 다시 만든다. */
	void cafeteria$showSearchResults();

	/** 검색을 끝낸다. 남겨 둔 표시 줄을 되돌리고 검색하는 동안 온 메시지만 더한다. */
	void cafeteria$endSearch();
}
