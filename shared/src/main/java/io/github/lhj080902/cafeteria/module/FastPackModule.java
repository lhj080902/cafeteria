package io.github.lhj080902.cafeteria.module;

import io.github.lhj080902.cafeteria.fastpack.FastPack;
import io.github.lhj080902.cafeteria.fastpack.FastPackState;
import io.github.lhj080902.cafeteria.module.setting.BooleanSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * FastPack. 서버 리소스팩을 서버에서 나간 뒤에도 내리지 않고 남겨 두어, 같은 서버에 같은 팩으로 다시 들어올 때 리소스를 다시 읽지 않게 한다.
 * 여기에는 스위치와 설정 화면에 보일 것만 있다. 독립 FastPack 모드가 함께 설치돼 있으면 잠기고 내장 쪽은 아무것도 하지 않는다.
 */
public class FastPackModule extends Module {
	public final BooleanSetting rejoin = add(new BooleanSetting("fastpack_rejoin", true));
	/** "서버 재접속 때 유지"가 켜져 있어야 동작한다 (FastPack.restart). */
	public final BooleanSetting restart = add(new BooleanSetting("fastpack_restart", true));
	/** 켜면 리소스팩 화면에서 완료를 누를 때마다 리소스를 다시 읽는다. 꺼 두면 팩 구성이 실제로 바뀌었을 때만 다시 읽는다. */
	public final BooleanSetting reapplyOnDone = add(new BooleanSetting("fastpack_reapply_on_done", false));
	public final BooleanSetting parallel = add(new BooleanSetting("fastpack_parallel", true));
	public final BooleanSetting chat = add(new BooleanSetting("fastpack_chat", true));
	/** 켜면 서버 리소스팩을 맨 위에 고정하지 않고 리소스팩 화면에서 내 팩과 순서를 바꿀 수 있다 (ServerPackOrder). */
	public final BooleanSetting serverOrder = add(new BooleanSetting("fastpack_server_order", false));

	/** 지난 틱의 FastPack.rejoin(), FastPack.restart(). 스위치(또는 모듈)가 꺼지는 순간을 알아내는 데 쓴다. */
	private boolean lastRejoin;
	private boolean lastRestart;
	private boolean ticked;

	public FastPackModule() {
		super("fastpack", true);
	}

	@Override
	public String lockedReason() {
		return FastPack.standalonePresent() ? "cafeteria.locked.fastpack" : null;
	}

	@Override
	public List<ModuleAction> actions() {
		return List.of(new ModuleAction("fastpack_cleanup", FastPack::dropKeptNow));
	}

	@Override
	public Component status() {
		String server = FastPack.keptServer();
		return server == null ? Component.translatable("cafeteria.fastpack.kept_none") : Component.translatable("cafeteria.fastpack.kept", server);
	}

	@Override
	public void tick(Minecraft minecraft) {
		if (isLocked()) {
			return;
		}

		boolean rejoinNow = FastPack.rejoin();
		boolean restartNow = FastPack.restart();

		// 첫 틱에는 비교할 지난 값이 없으므로 기억만 한다. restart 는 rejoin 이 참일 때만 참이라서, 아래 둘째 조건은 rejoin 이 그대로 참일 때만 맞는다.
		if (ticked) {
			if (lastRejoin && !rejoinNow) {
				onRejoinOff();
			} else if (lastRestart && !restartNow) {
				onRestartOff();
			}
		}

		ticked = true;
		lastRejoin = rejoinNow;
		lastRestart = restartNow;
	}

	/** "서버 재접속 때 유지"가 꺼졌다 (모듈을 끈 것도 포함). 남겨 둔 팩이 있으면 내리고, 다음에 게임을 켤 때 미리 불러올 기록도 지운다. */
	protected void onRejoinOff() {
		FastPack.dropKeptNow();
		FastPackState.clear();
	}

	/** "서버 재접속 때 유지"는 켜진 채로 "게임을 다시 켜도 유지"만 꺼졌다. 다음에 게임을 켤 때 미리 불러올 기록을 지운다. */
	protected void onRestartOff() {
		FastPackState.clear();
	}
}
