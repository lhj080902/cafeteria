package io.github.lhj080902.cafeteria.compat;

import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

/** 포션 효과 (1.21.4). 판마다 이름이 다른 효과와, 효과 이름을 읽는 방법이 판마다 다른 것을 공통 코드가 한 이름으로 부른다. */
public final class Effects {
	private Effects() {
	}

	/** 효과의 이름 (단계는 붙지 않는다). */
	public static Component name(MobEffectInstance effect) {
		return effect.getEffect().value().getDisplayName();
	}

	/** 힘 (MobEffects.DAMAGE_BOOST). */
	public static MobEffectInstance strength(int duration, int amplifier) {
		return new MobEffectInstance(MobEffects.DAMAGE_BOOST, duration, amplifier);
	}

	/** 신속 (MobEffects.MOVEMENT_SPEED). */
	public static MobEffectInstance speed(int duration, int amplifier) {
		return new MobEffectInstance(MobEffects.MOVEMENT_SPEED, duration, amplifier);
	}
}
