package io.github.lhj080902.cafeteria.module.setting;

import net.minecraft.client.resources.language.I18n;

/**
 * 마지막으로 때리거나 맞은 뒤 HUD 표시를 띄워 두는 시간(초). 콤보 표시에서는 콤보가 이어지는 시간이기도 하다.
 * 0.5초부터 10초까지이고, 슬라이더의 오른쪽 끝(10초의 다음 칸)은 무기한이다.
 */
public class HoldSetting extends NumberSetting {
	private static final double FOREVER = 10.5;

	public HoldSetting() {
		super("hold_time", 3.0, 0.5, FOREVER, 0.5, "");
	}

	/** 유지 시간 (틱). */
	public int ticks() {
		return get() >= FOREVER ? Integer.MAX_VALUE : (int) Math.round(get() * 20.0);
	}

	@Override
	protected String format(double value) {
		return value >= FOREVER ? I18n.get("cafeteria.hold_time.forever") : I18n.get("cafeteria.hold_time.seconds", super.format(value));
	}
}
