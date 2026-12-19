package io.github.lhj080902.cafeteria.module;

/**
 * 토글 달리기 유지. 조작 설정에서 달리기를 "토글"로 쓸 때, 죽었다가 부활해도 달리기 토글이 풀리지 않게 한다.
 * 바닐라는 부활할 때(LocalPlayer#respawn) 토글 키를 모두 끈다. LocalPlayerMixin 이 그 직전의 달리기 토글 상태를 기억했다가 되돌린다.
 * "홀드" 방식에서는 아무것도 하지 않는다.
 */
public class KeepSprintModule extends Module {
	public KeepSprintModule() {
		super("keep_sprint", true);
	}
}
