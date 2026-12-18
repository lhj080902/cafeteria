package io.github.lhj080902.cafeteria.module;

import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.KeyState;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.module.setting.ModeSetting;
import io.github.lhj080902.cafeteria.util.MathUtil;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/**
 * 360° 프리룩. 키를 누르는 동안 캐릭터가 바라보는 방향은 그대로 두고 카메라만 3인칭으로 자유롭게 돌린다.
 * 마우스 입력은 MouseHandlerMixin 이 가로채서 turn() 으로 넘기고, CameraMixin 이 yaw()/pitch() 를 카메라에 적용한다.
 * 토글 방식은 키를 누를 때 켜고 끈다. 단, 핫바 빠른 변경이 켜져 있고 키가 같으면 뗄 때 바꾼다 (tick 참고). 이때 누른 채 화면이 열리거나 창이 비활성이 되면 바꾸지 않는다.
 */
public class FreelookModule extends Module {
	public final ModeSetting mode = add(new ModeSetting("freelook_mode", "hold", "hold", "toggle"));

	private boolean active;
	private float yaw;
	private float pitch;
	private CameraType previousCamera = CameraType.FIRST_PERSON;
	/** 뗄 때 바꾸는 토글에서, 눌렀는데 아직 떼지 않은 누름이 있는지. */
	private boolean pressPending;
	/** 그 누름이 시작될 때 핫바 빠른 변경이 휠을 가져간 횟수 (HotbarCycleModule#wheelTakes). */
	private int wheelTakesAtPress;
	/** 지난 틱에 본 핫바 빠른 변경이 휠을 가져간 횟수. */
	private int wheelTakesAtLastTick;

	public FreelookModule() {
		super("freelook", true);
	}

	/** 모드 설정 화면의 키 버튼이 바꾸는 키. */
	@Override
	public KeyMapping keyMapping() {
		return CafeteriaClient.freelookKey;
	}

	@Override
	public boolean needsKey() {
		return true;
	}

	public boolean isActive() {
		return active;
	}

	public float yaw() {
		return yaw;
	}

	public float pitch() {
		return pitch;
	}

	/** 바닐라 Entity#turn 과 같은 감도(0.15)로 카메라 각도만 바꾼다. */
	public void turn(double deltaYaw, double deltaPitch) {
		yaw += (float) deltaYaw * 0.15F;
		pitch = MathUtil.clamp(pitch + (float) deltaPitch * 0.15F, -90.0F, 90.0F);
	}

	@Override
	public void tick(Minecraft minecraft) {
		KeyMapping key = CafeteriaClient.freelookKey;

		if (key == null) {
			return;
		}

		// 이번 틱에 처음 본 누름은 지난 틱 뒤에 눌렸고, 핫바 빠른 변경은 그 키를 누르고 있을 때만 휠을 가져간다 (휠과 누름은 틱 사이에 온다).
		// 그래서 지난 틱에 본 횟수가 그 누름이 시작될 때의 횟수다. 모듈이 도는 차례와는 상관없다.
		int wheelTakesBefore = wheelTakesAtLastTick;
		wheelTakesAtLastTick = Modules.HOTBAR_CYCLE.wheelTakes();

		if (!isEnabled() || minecraft.player == null) {
			KeyState.clearClicks(key);
			pressPending = false;
			stop(minecraft);
			return;
		}

		boolean wanted;

		if (mode.is("toggle")) {
			wanted = active;

			if (Modules.HOTBAR_CYCLE.isEnabled() && key.same(CafeteriaClient.hotbarCycleKey)) {
				// 핫바 빠른 변경과 키가 같으면 (기본은 둘 다 왼쪽 Alt) 누를 때가 아니라 뗄 때 바꾸고, 누르고 있는 동안 휠로 줄을 바꿨으면 바꾸지 않는다.
				// 그래야 줄을 바꿀 때마다 프리룩이 켜졌다 꺼졌다 하지 않는다. 한 틱 안에 누르고 뗀 짧은 누름은 그 틱에 바뀐다.
				while (KeyState.consumeClick(key)) {
					if (!pressPending) {
						pressPending = true;
						wheelTakesAtPress = wheelTakesBefore;
					}
				}

				if (pressPending && !KeyState.isHeld(key)) {
					pressPending = false;

					// 키를 뗀 것이 아니라 화면이 열렸거나(채팅·메뉴, 창이 포커스를 잃어 뜬 일시 정지 화면) 창이 비활성이 되어 눌림을 읽을 수 없게 된 것이면
					// 바꾸지 않는다 (Alt+Tab 으로 프리룩이 바뀌지 않게). 그 누름은 버린다.
					if (KeyState.canReadKeys() && Modules.HOTBAR_CYCLE.wheelTakes() == wheelTakesAtPress) {
						wanted = !wanted;
					}
				}
			} else {
				pressPending = false;

				while (KeyState.consumeClick(key)) {
					wanted = !wanted;
				}
			}
		} else {
			pressPending = false;
			wanted = KeyState.isHeld(key);
			KeyState.clearClicks(key);
		}

		if (wanted) {
			start(minecraft);
		} else {
			stop(minecraft);
		}
	}

	private void start(Minecraft minecraft) {
		if (active) {
			return;
		}

		previousCamera = minecraft.options.getCameraType();
		yaw = minecraft.player.getYRot();
		pitch = minecraft.player.getXRot();
		minecraft.options.setCameraType(CameraType.THIRD_PERSON_BACK);
		active = true;
	}

	private void stop(Minecraft minecraft) {
		if (!active) {
			return;
		}

		active = false;
		minecraft.options.setCameraType(previousCamera);
	}
}
