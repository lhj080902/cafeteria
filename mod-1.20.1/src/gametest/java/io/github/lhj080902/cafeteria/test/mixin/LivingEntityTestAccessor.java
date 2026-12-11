package io.github.lhj080902.cafeteria.test.mixin;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 게임 테스트 전용: 1.20.1 의 효과 입자 색 데이터. 0 이 아니면 클라이언트가 효과 입자를 새로 만든다 (LivingEntity.tickEffects). */
@Mixin(LivingEntity.class)
public interface LivingEntityTestAccessor {
	@Accessor("DATA_EFFECT_COLOR_ID")
	static EntityDataAccessor<Integer> cafeteriaTest$effectColor() {
		throw new AssertionError();
	}
}
