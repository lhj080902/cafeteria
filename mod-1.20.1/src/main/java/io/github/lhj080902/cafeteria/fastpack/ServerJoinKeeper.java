package io.github.lhj080902.cafeteria.fastpack;

import net.minecraft.network.Connection;

import java.util.concurrent.CompletableFuture;

/**
 * 남겨 둔 서버 리소스팩을 다루는 쪽(PackKeeper)이 1.20.1 에서만 더 듣는 것.
 * 1.20.1 의 서버 팩 클래스는 서버에 들어가고 나가는 것과 팩을 거절하는 것을 스스로 알지 못해서,
 * 그 일이 일어나는 바닐라 코드의 믹스인(ClientPacketListenerMixin, MinecraftMixin)이 여기로 알린다.
 * PackKeeper 처럼 바닐라 클래스에 믹스인으로 더해지는 메서드라서 이름에 cafeteria$ 를 붙인다.
 */
public interface ServerJoinKeeper {
	/**
	 * 서버에 들어갈 때(접속이 게임 단계로 넘어갈 때) 부른다. 게임 스레드가 아니라 접속 스레드에서 불린다. 싱글 월드(메모리 접속)에서는 부르지 않는다.
	 * declined: 서버 목록에서 이 서버의 "서버 리소스팩"을 사용 안 함으로 해 두었다.
	 */
	void cafeteria$joinServer(Connection connection, boolean declined);

	/** 월드를 닫으며 바닐라가 서버 팩을 내리기 직전에 부른다. 팩을 남겨 두면 바닐라 대신 돌려줄 작업, 바닐라대로 내리면 null. 게임 스레드에서만 부른다. */
	CompletableFuture<Void> cafeteria$leaveServer();

	/** 서버 리소스팩을 받지 않겠다고 서버에 알리기 직전에 부른다 (받겠느냐는 물음의 "아니요"·"연결 끊기", 사용 안 함으로 해 둔 서버). */
	void cafeteria$declinePacks();

	/** 리소스 적용이 실패해서 바닐라가 고른 팩을 비우고 다시 읽기 직전에 부른다. 게임 스레드에서만 부른다. */
	void cafeteria$onRecovery();
}
