package io.github.lhj080902.cafeteria.fastpack;

import java.util.concurrent.CompletableFuture;

/**
 * 서버에서 나온 뒤에도 내리지 않고 남겨 둔 서버 리소스팩을 다루는 쪽.
 * 서버 리소스팩을 관리하는 바닐라 클래스에 믹스인으로 더해지는 메서드라서, 그 클래스의 다른 메서드와 이름이 겹치지 않게 cafeteria$ 를 붙인다.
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
}
