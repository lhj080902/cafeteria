package io.github.lhj080902.cafeteria.fastpack;

import net.minecraft.network.Connection;

import java.util.concurrent.CompletableFuture;

/**
 * 서버에서 나온 뒤에도 내리지 않고 남겨 둔 서버 리소스팩을 다루는 쪽.
 * 서버 리소스팩을 관리하는 바닐라 클래스에 믹스인으로 더해지는 메서드라서, 그 클래스의 다른 메서드와 이름이 겹치지 않게 cafeteria$ 를 붙인다.
 *
 * <p>기본 구현이 있는 메서드들은 1.20.1 에만 있다. 1.20.1 의 서버 팩 클래스는 서버에 들어가고 나가는 것과 팩을 거절하는 것을 스스로 알지 못해서,
 * 그 일이 일어나는 바닐라 코드의 믹스인(ClientPacketListenerMixin, MinecraftMixin)이 여기로 알린다. 기본 구현은 아무것도 하지 않는다.
 */
public interface PackKeeper {
	/** 남겨 둔(지금 서버에서 쓰고 있지 않은) 서버 팩이 있으면 그 서버 주소, 없으면 null. */
	String cafeteria$keptServer();

	/** 남겨 둔 팩을 내리고 리소스를 다시 읽는다. 정리했으면 true. 게임 스레드에서만 부른다. */
	boolean cafeteria$dropKeptNow();

	/** 싱글 월드에 들어가기 직전에 부른다. 남겨 둔 팩을 정리하느라 리소스를 다시 읽기 시작했으면 그 작업, 정리할 것이 없었으면 null. */
	CompletableFuture<Void> cafeteria$enterLocalWorld();

	/** 틱마다 그 끝에서 부른다. 남겨 둔 팩을 뺀 뒤로 미뤄 둔 리소스 다시 읽기가 있고 지금 시작해도 되면 시작한다. 게임 스레드에서만 부른다. */
	void cafeteria$reloadIfDeferred();

	/**
	 * 서버에 들어갈 때(접속이 게임 단계로 넘어갈 때) 부른다. 게임 스레드가 아니라 접속 스레드에서 불린다. 싱글 월드(메모리 접속)에서는 부르지 않는다.
	 * declined: 서버 목록에서 이 서버의 "서버 리소스팩"을 사용 안 함으로 해 두었다.
	 */
	default void cafeteria$joinServer(Connection connection, boolean declined) {
	}

	/** 월드를 닫으며 바닐라가 서버 팩을 내리기 직전에 부른다. 팩을 남겨 두면 바닐라 대신 돌려줄 작업, 바닐라대로 내리면 null. 게임 스레드에서만 부른다. */
	default CompletableFuture<Void> cafeteria$leaveServer() {
		return null;
	}

	/** 서버 리소스팩을 받지 않겠다고 서버에 알리기 직전에 부른다 (받겠느냐는 물음의 "아니요"·"연결 끊기", 사용 안 함으로 해 둔 서버). */
	default void cafeteria$declinePacks() {
	}

	/** 리소스 적용이 실패해서 바닐라가 고른 팩을 비우고 다시 읽기 직전에 부른다. 게임 스레드에서만 부른다. */
	default void cafeteria$onRecovery() {
	}
}
