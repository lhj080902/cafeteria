package io.github.lhj080902.cafeteria.fastpack;

import net.minecraft.network.Connection;

import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicReference;

/**
 * "지금 들어가는 서버가 어느 서버인지"를 나타내는 문자열(호스트:포트)을 만든다.
 * 남겨 둔 리소스팩이 같은 서버의 것인지 비교하는 데 쓴다.
 *
 * <p>연결의 상대 주소를 그대로 쓰지 않는 까닭: 바닐라는 연결이 맺어지자마자 (네트워크 스레드가 주소를 채우기 전일 수도 있는 시점에)
 * 리소스팩 설정을 부르기 때문에 주소가 어떤 때는 null, 어떤 때는 "호스트/IP:포트" 로 읽힌다. 그러면 같은 서버인데도 다른 서버로 보고 팩을 다시 적용하게 된다.
 * 그래서 접속을 시작할 때 사용자가 고른 서버 주소를 미리 적어 두고 그것을 쓴다.
 */
public final class FastPackServer {
	/** 접속을 시작하면서 적어 둔 서버 주소. 한 번 쓰면 비운다 (다른 경로의 접속에 잘못 쓰이지 않게). */
	private static final AtomicReference<String> TARGET = new AtomicReference<>();
	/** 주소가 채워지기를 기다리는 최대 시간 (적어 둔 주소가 없을 때만). */
	private static final int WAIT_MS = 1000;
	/**
	 * 사용자가 고른 서버. 서버가 접속 중에 다른 주소로 넘겨도(transfer) 바뀌지 않는다.
	 * 넘겨받은 주소를 새 서버로 보면 같은 서버가 이름 두 개를 갖게 되어, 게임을 다시 켠 뒤 들어갈 때 "다른 서버"로 판정돼 미리 불러온 팩을 내렸다가 다시 올리게 된다.
	 * 접속 시작은 항상 게임 스레드에서 일어나므로 이 값은 게임 스레드에서만 읽고 쓴다.
	 */
	private static String chosen;

	private FastPackServer() {
	}

	/**
	 * 서버 접속을 시작할 때 부른다 (서버 목록, 직접 연결, 서버 이동 모두 여기를 거친다).
	 * transfer 는 사용자가 고른 접속이 아니라 서버가 다른 주소로 넘겨서 시작된 접속이면 true.
	 */
	public static void connecting(String host, int port, boolean transfer) {
		if (transfer) {
			FastPack.log("서버가 다른 주소(" + key(host, port) + ")로 넘겼습니다. 처음 고른 서버(" + chosen + ")와 같은 서버로 봅니다");
		} else {
			chosen = key(host, port);
		}

		TARGET.set(chosen);
	}

	/** 서버에 들어갈 때 부른다 (1.21.4·26.x 는 리소스팩 설정 시점, 1.20.1 은 접속이 게임 단계로 넘어올 때 접속 스레드에서). 알 수 없으면 null. */
	public static String current(Connection connection) {
		String target = TARGET.getAndSet(null);

		if (target != null) {
			return target;
		}

		// 적어 둔 주소가 없는 접속 경로(렐름 등): 연결의 상대 주소가 채워질 때까지 잠깐 기다린다.
		// 이 메서드는 게임 스레드가 아니라 접속용 스레드에서 불리므로 기다려도 화면이 멈추지 않는다.
		try {
			SocketAddress address = connection.getRemoteAddress();

			for (int waited = 0; address == null && waited < WAIT_MS; waited += 5) {
				Thread.sleep(5);
				address = connection.getRemoteAddress();
			}

			if (address instanceof InetSocketAddress inet) {
				return key(inet.getHostString(), inet.getPort());
			}

			return address == null ? null : address.toString();
		} catch (Throwable t) {
			return null;
		}
	}

	private static String key(String host, int port) {
		return host.toLowerCase(Locale.ROOT) + ":" + port;
	}
}
