package io.github.lhj080902.cafeteria.hud;

import io.github.lhj080902.cafeteria.module.setting.HoldSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;

import java.util.Locale;

/** 마지막 공격이 닿은 거리. 마지막으로 때린 뒤 유지 시간 동안 보인다. */
public class ReachHud extends TextHudElement {
	private static final double SAMPLE = 2.87;

	public final HoldSetting hold = add(new HoldSetting());

	public ReachHud(double anchorX, double anchorY) {
		super("reach", false, anchorX, anchorY);
	}

	/** 지금 보여 줄 거리(블록). 마지막으로 때린 뒤 유지 시간이 지났으면 음수. */
	public double shown() {
		return CombatTracker.reach(hold.ticks());
	}

	@Override
	public boolean hasContent(Minecraft minecraft) {
		return shown() >= 0.0;
	}

	@Override
	protected String text(Minecraft minecraft) {
		double reach = shown();
		return I18n.get("cafeteria.hud.reach", String.format(Locale.ROOT, "%.2f", reach >= 0.0 ? reach : SAMPLE));
	}

	@Override
	protected String widestText() {
		return I18n.get("cafeteria.hud.reach", "0.00");
	}
}
