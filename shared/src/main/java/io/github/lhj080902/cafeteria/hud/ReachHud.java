package io.github.lhj080902.cafeteria.hud;

import io.github.lhj080902.cafeteria.module.setting.HoldSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;

import java.util.Locale;
import java.util.function.IntToDoubleFunction;

/** 공격이 닿은 거리: 내가 마지막으로 때린 거리(reach)와 마지막으로 맞은 거리(reach_taken). 때리거나 맞은 뒤 유지 시간 동안 보인다. */
public class ReachHud extends TextHudElement {
	private static final double SAMPLE = 2.87;

	public final HoldSetting hold = add(new HoldSetting());
	/** 유지 시간(틱)을 받아 보여 줄 거리를 주는 것 (CombatTracker). */
	private final IntToDoubleFunction distance;

	public ReachHud(String id, double anchorX, double anchorY, IntToDoubleFunction distance) {
		super(id, false, anchorX, anchorY);
		this.distance = distance;
	}

	/** 지금 보여 줄 거리(블록). 마지막으로 때리거나 맞은 뒤 유지 시간이 지났으면 음수. */
	public double shown() {
		return distance.applyAsDouble(hold.ticks());
	}

	@Override
	public boolean hasContent(Minecraft minecraft) {
		return shown() >= 0.0;
	}

	@Override
	protected String text(Minecraft minecraft) {
		double reach = shown();
		return I18n.get("cafeteria.hud." + id(), String.format(Locale.ROOT, "%.2f", reach >= 0.0 ? reach : SAMPLE));
	}

	@Override
	protected String widestText() {
		return I18n.get("cafeteria.hud." + id(), "0.00");
	}
}
