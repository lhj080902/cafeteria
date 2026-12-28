package io.github.lhj080902.cafeteria.module;

import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.module.setting.BooleanSetting;
import io.github.lhj080902.cafeteria.module.setting.ColorSetting;
import io.github.lhj080902.cafeteria.module.setting.ModeSetting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

/**
 * 히트박스 표시. 바닐라의 F3+B 히트박스를 색상·대상 필터가 있는 버전으로 바꿔 그린다.
 * 바닐라와 똑같이 투명 상태인 엔티티와 "디버그 정보 축소" 서버에서는 표시하지 않는다.
 * "장식 제외"가 켜져 있으면(기본) 장식과 클릭할 자리(디스플레이, interaction, marker)에는 그리지 않는다: 때리는 상대가 아니고, 3D 리소스팩 서버에는 수백 개씩 있다.
 * 그리는 자리와 방법은 판마다 달라서 compat 의 HitboxRenderer 가 이 설정으로 그린다.
 */
public class HitboxModule extends Module {
	public final ModeSetting target = add(new ModeSetting("hitbox_target", "all", "all", "living", "players"));
	public final BooleanSetting skipDecorations = add(new BooleanSetting("hitbox_skip_decorations", true));
	public final ColorSetting color = add(new ColorSetting("hitbox_color", 0xFFFFFFFF));
	public final BooleanSetting hurtHighlight = add(new BooleanSetting("hitbox_hurt", true));
	public final ColorSetting hurtColor = add(new ColorSetting("hitbox_hurt_color", 0xFFFF5555));
	public final BooleanSetting eyeLine = add(new BooleanSetting("hitbox_eye", false));
	public final BooleanSetting lookVector = add(new BooleanSetting("hitbox_look", false));
	public final BooleanSetting showSelf = add(new BooleanSetting("hitbox_self", false));

	public HitboxModule() {
		super("hitbox", true);
	}

	/** 모드 설정 화면의 키 버튼이 바꾸는 키. */
	@Override
	public KeyMapping keyMapping() {
		return CafeteriaClient.hitboxKey;
	}

	public boolean shouldRender(Entity entity) {
		if (entity == Minecraft.getInstance().player && !showSelf.get()) {
			return false;
		}

		if (target.is("players")) {
			return entity instanceof Player;
		}

		return (!target.is("living") || entity instanceof LivingEntity) && !(skipDecorations.get() && isDecoration(entity));
	}

	private static boolean isDecoration(Entity entity) {
		if (entity instanceof Display || entity instanceof Interaction || entity instanceof Marker) {
			return true;
		}

		// 크기가 없는 상자(marker 갑옷 거치대 등)는 점으로만 찍힌다.
		AABB box = entity.getBoundingBox();
		return box.getXsize() == 0.0 && box.getYsize() == 0.0 && box.getZsize() == 0.0;
	}
}
