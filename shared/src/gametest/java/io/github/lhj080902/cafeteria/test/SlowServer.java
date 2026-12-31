package io.github.lhj080902.cafeteria.test;

/**
 * 느린 서버 흉내: 테스트가 띄운 전용 서버가 아직 보내지 않는 청크를 정한다. 서버 쪽 테스트 믹스인(test/mixin)이 묻는다.
 * 붙잡아 둔 청크는 서버에게 "보낼 차례인데 아직 못 보낸 것"이라, 밀린 서버와 똑같이 그 청크의 엔티티도 보내지 않는다 (1.20.1 은 엔티티를 거리로만 보낸다).
 */
public final class SlowServer {
	public interface Gate {
		boolean sends(int x, int z);
	}

	private static final Gate ALL = (x, z) -> true;
	private static volatile Gate gate = ALL;

	private SlowServer() {
	}

	/** 이제부터 gate 가 허락하는 청크만 보낸다. 이미 보낸 것은 그대로다. */
	static void allow(Gate gate) {
		SlowServer.gate = gate;
	}

	static void allowAll() {
		gate = ALL;
	}

	public static boolean sends(int x, int z) {
		return gate.sends(x, z);
	}
}
