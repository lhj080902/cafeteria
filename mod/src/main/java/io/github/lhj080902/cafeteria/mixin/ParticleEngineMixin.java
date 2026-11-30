package io.github.lhj080902.cafeteria.mixin;

import io.github.lhj080902.cafeteria.Modules;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 입자 제한: 떠 있는 입자가 정한 수에 이르면 새 입자를 받지 않는다.
 * 떠 있는 수는 틱 끝마다 바닐라의 F3 용 개수(countParticles)로 다시 세고, 그 사이에는 받은 만큼 더한다.
 * 다른 모드와 겹쳐 적용하지 못하면 제한만 동작하지 않는다.
 */
@Mixin(ParticleEngine.class)
public abstract class ParticleEngineMixin {
	@Unique
	private int cafeteria$count;

	@Inject(method = "add(Lnet/minecraft/client/particle/Particle;)V", at = @At("HEAD"), cancellable = true, require = 0)
	private void cafeteria$limitParticles(Particle particle, CallbackInfo ci) {
		if (cafeteria$count >= Modules.ENTITY_LIMIT.particleLimit()) {
			ci.cancel();
			return;
		}

		cafeteria$count++;
	}

	@Inject(method = "tick", at = @At("TAIL"), require = 0)
	private void cafeteria$recount(CallbackInfo ci) {
		try {
			cafeteria$count = Integer.parseInt(((ParticleEngine) (Object) this).countParticles());
		} catch (NumberFormatException e) {
			cafeteria$count = 0;
		}
	}
}
