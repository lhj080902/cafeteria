package io.github.lhj080902.cafeteria.jamsucraft;

import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.KeyState;
import io.github.lhj080902.cafeteria.compat.Game;
import io.github.lhj080902.cafeteria.compat.Keys;
import io.github.lhj080902.cafeteria.jamsucraft.core.Jamsu;
import io.github.lhj080902.cafeteria.jamsucraft.core.Joining;
import io.github.lhj080902.cafeteria.jamsucraft.gui.MainScreen;
import io.github.lhj080902.cafeteria.jamsucraft.gui.OpenButton;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

/**
 * 내장한 잠수크래프트 연동 (jamsucraft.com 의 클라우드 잠수를 게임 안에서 보고 켜고 끈다. 잠수 중인 서버에 들어가면 잠수가 먼저 비켜 준다).
 * 모듈이 아니라 늘 켜져 있고 전체 스위치(MasterSwitch)도 보지 않는다. 계정을 연결하기 전에는 통신하지 않는다.
 * 게임이 부르는 곳(시작·틱·화면 열림·서버에 들어가기·끝냄)을 모두 여기서 받아 나눠 준다. CafeteriaClient 와 ConnectScreenMixin 이 부른다.
 * 독립 잠수크래프트 모드(id jamsucraft)가 함께 올라와 있으면 아무것도 하지 않는다. 둘은 토큰 파일이 같아서 연결이 그대로 이어진다.
 */
public final class Jamsucraft {
	private static final String STANDALONE_ID = "jamsucraft";
	/** 내장한 연동 모드의 버전. 우리 서버에 보내는 이름(User-Agent)에 들어간다 */
	private static final String VERSION = "1.0.1";

	/** 게임이 다 켜지기 전이거나 켜다가 오류가 났거나 독립 모드가 있으면 null. 그동안 아무 일도 하지 않는다 */
	private static Jamsu jamsu;
	private static GameSide side;
	private static JoinFlow flow;
	/** 여는 키 (처음에는 비어 있다). 독립 모드가 같은 이름의 키를 등록하므로 그때는 null */
	private static KeyMapping openKey;

	private Jamsucraft() {}

	public static boolean standalonePresent() {
		return FabricLoader.getInstance().isModLoaded(STANDALONE_ID);
	}

	/** 키를 등록한다. 이름은 독립 모드의 것 그대로라서 거기서 정해 둔 키가 이어진다 */
	public static void registerKey() {
		if (standalonePresent()) return;
		openKey = Keys.register("key.jamsucraft.open", Keys.UNKNOWN);
		KeyState.track(openKey);
	}

	/** 화면들이 쓴다 ({@link #start} 가 끝나야 화면이 열린다) */
	public static Jamsu jamsu() {
		return jamsu;
	}

	/** 게임이 다 켜졌다. 모드를 불러오는 때에는 게임 계정이 아직 없어서 이때 만든다 */
	public static void start() {
		if (standalonePresent()) {
			CafeteriaClient.LOGGER.info("[잠수크래프트] 독립 모드가 있어 내장 기능은 쉽니다");
			return;
		}
		Safe.run("시작", () -> start(Jamsu.Config.standard(
				FabricLoader.getInstance().getModContainer("minecraft").orElseThrow().getMetadata().getVersion().getFriendlyString(), VERSION)));
	}

	/** 이 값으로 (다시) 시작한다. 게임 테스트가 가짜 사이트를 가리키게 할 때도 쓴다 */
	public static void start(Jamsu.Config config) {
		stop();
		GameSide newSide = new GameSide();
		Jamsu made = new Jamsu(config, () -> Minecraft.getInstance().getUser().getProfileId(), newSide);
		side = newSide;
		flow = new JoinFlow(made);
		jamsu = made;
	}

	public static void tick() {
		if (jamsu == null) return;
		Safe.run("틱", side::tick);
		Safe.run("들어가고 나오기", flow::tick);
		while (KeyState.consumeClick(openKey)) {
			if (Game.screen() == null) Safe.run("화면 열기", () -> MainScreen.open(null));
		}
	}

	/** 화면이 열리거나 크기가 바뀐 뒤 */
	public static void screenOpened(Screen screen) {
		if (jamsu != null) Safe.run("여는 단추", () -> OpenButton.place(screen));
	}

	/** 게임이 꺼진다. 우리 서버에 나왔다고 알리느라 길면 3초 걸린다 */
	public static void stop() {
		if (jamsu == null) return;
		Safe.run("끝내며 나가기", flow::stop);
		Safe.run("끝냄", jamsu::close);
		jamsu = null;
	}

	/**
	 * 바닐라가 서버에 접속하려고 한다 (ConnectScreenMixin).
	 *
	 * @param transfer 서버가 다른 주소로 옮기는 것
	 * @param again    같은 접속을 나중에 다시 부른다
	 * @return 그대로 접속해도 되면 true, 멈추고 기다리는 화면을 띄웠으면 false
	 */
	public static boolean joining(Screen parent, ServerAddress address, ServerData data, boolean transfer, Runnable again) {
		if (jamsu == null) return true;
		return Safe.get("서버에 들어가기", () -> flow.connecting(parent, JoinFlow.typed(address, data), transfer, again), true);
	}

	/** 지금 들어가 있는 서버. 없으면 null */
	static Joining inside() {
		return flow.inside();
	}

	/** core 가 시켜서 지금 서버에서 나간다 */
	static void leave() {
		flow.leave();
	}
}
