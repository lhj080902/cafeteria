package io.github.lhj080902.cafeteria.module;

import io.github.lhj080902.cafeteria.module.setting.BooleanSetting;
import io.github.lhj080902.cafeteria.module.setting.NumberSetting;

import java.util.concurrent.ThreadLocalRandom;

/**
 * 비 입자 줄이기. 비가 올 때 땅에 튀는 빗방울 입자를 정한 비율만 만들고, 원하면 하늘에서 떨어지는 빗줄기도 그리지 않는다.
 * 소리와 실제 날씨는 그대로다 (WeatherEffectRendererMixin).
 */
public class RainModule extends Module {
	/** 만들 빗방울 입자의 비율(%). 0 이면 하나도 만들지 않는다. */
	public final NumberSetting amount = add(new NumberSetting("rain_particle_amount", 25.0, 0.0, 100.0, 5.0, "%"));
	public final BooleanSetting hideStreaks = add(new BooleanSetting("rain_hide_streaks", false));

	public RainModule() {
		super("rain", true);
	}

	/** 빗방울 입자 하나를 만들지. */
	public boolean keepParticle() {
		if (!isEnabled()) {
			return true;
		}

		double percent = amount.get();
		return percent >= 100.0 || ThreadLocalRandom.current().nextDouble() * 100.0 < percent;
	}

	/** 하늘에서 떨어지는 빗줄기(눈 포함)를 그리지 않을지. */
	public boolean hidesStreaks() {
		return isEnabled() && hideStreaks.get();
	}
}
