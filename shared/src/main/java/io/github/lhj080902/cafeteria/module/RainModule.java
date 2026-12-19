package io.github.lhj080902.cafeteria.module;

import io.github.lhj080902.cafeteria.module.setting.BooleanSetting;
import io.github.lhj080902.cafeteria.module.setting.NumberSetting;

import java.util.concurrent.ThreadLocalRandom;

/**
 * 비 입자 줄이기. 비가 올 때 땅에 튀는 빗방울 입자를 정한 비율만 만들고, 하늘에서 떨어지는 빗줄기도 정한 비율만 그린다
 * (원하면 빗줄기를 아예 숨긴다). 빗줄기는 칸의 위치로 그릴지를 정하므로 움직여도 깜빡이지 않는다.
 * 소리와 실제 날씨는 그대로다 (1.x 는 WeatherEffectRendererMixin, 26.x 는 빗방울 입자는 ClientLevelMixin, 빗줄기는 WeatherEffectRendererMixin).
 */
public class RainModule extends Module {
	/** 만들 빗방울 입자의 비율(%). 0 이면 하나도 만들지 않는다. */
	public final NumberSetting amount = add(new NumberSetting("rain_particle_amount", 25.0, 0.0, 100.0, 5.0, "%"));
	/** 하늘에서 떨어지는 빗줄기(눈 포함)를 그릴 비율(%). */
	public final NumberSetting streakAmount = add(new NumberSetting("rain_streak_amount", 50.0, 0.0, 100.0, 5.0, "%"));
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

	/** 그 위치(블록 x, z)의 빗줄기 칸을 그릴지. 위치로 정해서 매 프레임 같은 칸이 남는다. */
	public boolean keepColumn(int x, int z) {
		if (!isEnabled()) {
			return true;
		}

		double percent = streakAmount.get();

		if (percent >= 100.0) {
			return true;
		}

		int hash = x * 73428767 ^ z * 912931;
		hash ^= hash >>> 13;
		hash *= 0x5bd1e995;
		hash ^= hash >>> 15;
		return Math.floorMod(hash, 100) < percent;
	}

	/** 하늘에서 떨어지는 빗줄기(눈 포함)를 그리지 않을지. */
	public boolean hidesStreaks() {
		return isEnabled() && hideStreaks.get();
	}
}
