package io.github.lhj080902.cafeteria.hud;

import io.github.lhj080902.cafeteria.module.setting.HoldSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;

/** 연속 적중 횟수. 유지 시간 안에 다시 때리면 이어지고, 지나면 끊기며 사라진다. 내가 맞아도 끊기지만 마지막 숫자는 유지 시간까지 남는다. */
public class ComboHud extends TextHudElement {
	private static final int SAMPLE = 5;

	public final HoldSetting hold = add(new HoldSetting());

	public ComboHud(double anchorX, double anchorY) {
		super("combo", false, anchorX, anchorY);
	}

	/** 지금 보여 줄 콤보. 마지막으로 때린 뒤 유지 시간이 지났으면 0. */
	public int shown() {
		return CombatTracker.lastCombo();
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
