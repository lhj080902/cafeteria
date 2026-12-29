package io.github.lhj080902.cafeteria.itemmodel;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.lhj080902.cafeteria.mixin.itemmodel.PoseAccessor;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import org.joml.Vector3f;

/**
 * 면의 법선. 모델마다 서로 다른 법선만 모아 두고(보통 몇 개에서 몇십 개) 그릴 때 한 번씩만 돌린다.
 * 모아 두는 값은 바닐라면 Direction 의 차례, Sodium 이 있으면 Sodium 의 법선이다.
 */
final class QuadNormals {
	private static final Direction[] DIRECTIONS = Direction.values();

	private QuadNormals() {
	}

	static int of(BakedQuad quad) {
		return SodiumBridge.present() ? SodiumBridge.normal(quad) : quad.direction().ordinal();
	}

	/** 자세대로 돌린 법선들을 꼭짓점에 적는 모양(x, y, z 한 바이트씩)으로 돌려준다. */
	static int[] transform(PoseStack.Pose pose, int[] normals) {
		int[] transformed = new int[normals.length];

		if (SodiumBridge.present()) {
			boolean trusted = ((PoseAccessor) (Object) pose).cafeteria$trustedNormals();

			for (int i = 0; i < normals.length; i++) {
				transformed[i] = SodiumBridge.transformNormal(pose.normal(), trusted, normals[i]);
			}
		} else {
			Vector3f normal = new Vector3f();

			for (int i = 0; i < normals.length; i++) {
				pose.transformNormal(DIRECTIONS[normals[i]].getUnitVec3f(), normal);
				transformed[i] = packed(normal.x) | packed(normal.y) << 8 | packed(normal.z) << 16;
			}
		}

		return transformed;
	}

	/** BufferBuilder.normalIntValue 와 같다. */
	private static int packed(float value) {
		return (int) (Math.clamp(value, -1.0F, 1.0F) * 127.0F) & 0xFF;
	}
}
