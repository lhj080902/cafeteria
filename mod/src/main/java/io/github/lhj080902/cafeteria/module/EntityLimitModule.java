package io.github.lhj080902.cafeteria.module;

import io.github.lhj080902.cafeteria.module.setting.BooleanSetting;
import io.github.lhj080902.cafeteria.module.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/**
 * 엔티티·입자 제한. 엔티티나 입자가 아주 많은 곳에서 프레임이 떨어지지 않도록, 내 화면에 그리는 수만 줄인다.
 * 서버의 엔티티는 그대로 있고 그리지만 않는다.
 * <ul>
 *   <li>엔티티: 틱마다 가까운 순서로 세어 정한 수를 넘는 먼 엔티티를 그리지 않는다 (LevelRendererMixin).
 *       다른 플레이어(설정), 카메라·내가 탄 것, 조준한 엔티티는 세지 않고 항상 그린다.</li>
 *   <li>입자: 동시에 떠 있는 입자가 정한 수에 이르면 새 입자를 만들지 않는다 (ParticleEngineMixin).</li>
 * </ul>
 * 숨길 엔티티를 기억하므로 틱 사이에 새로 나타난 엔티티는 다음 틱까지 그려진다.
 */
public class EntityLimitModule extends Module {
	public final NumberSetting maxEntities = add(new NumberSetting("entity_limit_entities", 100.0, 20.0, 500.0, 10.0, ""));
	public final BooleanSetting keepPlayers = add(new BooleanSetting("entity_limit_players", true));
	public final NumberSetting maxParticles = add(new NumberSetting("entity_limit_particles", 1000.0, 100.0, 5000.0, 100.0, ""));

	private Set<Entity> hidden = Collections.emptySet();

	public EntityLimitModule() {
		super("entity_limit", false);
	}

	@Override
	public void tick(Minecraft minecraft) {
		if (!isEnabled() || minecraft.level == null || minecraft.player == null) {
			hidden = Collections.emptySet();
			return;
		}

		Entity camera = minecraft.getCameraEntity() != null ? minecraft.getCameraEntity() : minecraft.player;
		Entity aimed = minecraft.hitResult instanceof EntityHitResult hit ? hit.getEntity() : null;
		List<Entity> counted = new ArrayList<>();

		for (Entity entity : minecraft.level.entitiesForRendering()) {
			if (entity == camera || entity == minecraft.player || entity == aimed || entity.hasIndirectPassenger(minecraft.player)
				|| (keepPlayers.get() && entity instanceof Player)) {
				continue;
			}

			counted.add(entity);
		}

		int limit = maxEntities.get().intValue();

		if (counted.size() <= limit) {
			hidden = Collections.emptySet();
			return;
		}

		Vec3 eye = camera.getEyePosition();
		counted.sort(Comparator.comparingDouble(entity -> entity.distanceToSqr(eye)));
		Set<Entity> far = Collections.newSetFromMap(new IdentityHashMap<>());
		far.addAll(counted.subList(limit, counted.size()));
		hidden = far;
	}

	/** 이번 틱에 그리지 않기로 한 엔티티인지. */
	public boolean hides(Entity entity) {
		return isEnabled() && hidden.contains(entity);
	}

	/** 지금 그리지 않는 엔티티 수 (게임 테스트용). */
	public int hiddenCount() {
		return hidden.size();
	}

	/** 동시에 떠 있을 수 있는 입자 수. 꺼져 있으면 제한하지 않는다. */
	public int particleLimit() {
		return isEnabled() ? maxParticles.get().intValue() : Integer.MAX_VALUE;
	}
}
