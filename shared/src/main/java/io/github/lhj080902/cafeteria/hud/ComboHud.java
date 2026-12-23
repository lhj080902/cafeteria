package io.github.lhj080902.cafeteria.hud;

import io.github.lhj080902.cafeteria.module.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;

/** 연속 적중 횟수. 마지막으로 때린 뒤 유지 시간 동안 보인다 (그사이에 콤보가 끊겨도 마지막 숫자가 남는다). */
public class ComboHud extends TextHudElement {
	private static final int SAMPLE = 5;
	/** 유지 시간 슬라이더의 오른쪽 끝(10초의 다음 칸): 무기한. */
	private static final double FOREVER = 10.5;

	/** 유지 시간 (초). */
	public final NumberSetting hold = add(new NumberSetting("combo_hold", 3.0, 0.5, FOREVER, 0.5, "") {
		@Override
		protected String format(double value) {
			return value >= FOREVER ? I18n.get("cafeteria.combo_hold.forever") : I18n.get("cafeteria.combo_hold.seconds", super.format(value));
		}
	});

	public ComboHud(double anchorX, double anchorY) {
		super("combo", false, anchorX, anchorY);
	}

	/** 지금 보여 줄 콤보. 마지막으로 때린 뒤 유지 시간이 지났으면 0. */
	public int shown() {
		return CombatTracker.lastCombo(hold.get() >= FOREVER ? Integer.MAX_VALUE : (int) Math.round(hold.get() * 20.0));
	}

	@Override
	public boolean hasContent(Minecraft minecraft) {
		return shown() > 0;
	}

	@Override
	protected String text(Minecraft minecraft) {
		int combo = shown();
		return I18n.get("cafeteria.hud.combo", combo > 0 ? combo : SAMPLE);
	}

	@Override
	protected String widestText() {
		return I18n.get("cafeteria.hud.combo", 10);
	}
}
