package io.github.lhj080902.cafeteria.itemmodel;

import io.github.lhj080902.cafeteria.CafeteriaClient;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import org.joml.Matrix3f;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * Sodium 은 putBakedQuad 를 자기 것으로 바꾼다. 우리는 그 함수를 거치지 않으므로 거기서 바닐라와 다르게 하는 두 가지를 똑같이 해 준다:
 * <ul>
 *   <li>법선: 바닐라는 면의 방향(여섯 가지)을 쓰지만 Sodium 은 면의 진짜 기울기를 쓴다. 다르면 돌려 놓은 부분의 밝기가 달라진다.</li>
 *   <li>움직이는 텍스처: Sodium 은 그 프레임에 그린 텍스처만 움직인다. 그렸다고 표시하지 않으면 멈춘다.</li>
 * </ul>
 * Sodium 의 클래스는 컴파일할 때 없어서 이름으로 찾는다. 하나라도 찾지 못하면 빠른 길을 쓰지 않는다.
 */
final class SodiumBridge {
	private static final boolean PRESENT = FabricLoader.getInstance().isModLoaded("sodium");
	private static final MethodHandle MARK_SPRITE;
	private static final MethodHandle QUAD_NORMAL;
	private static final MethodHandle TRANSFORM_NORMAL;

	static {
		MethodHandle mark = null;
		MethodHandle normal = null;
		MethodHandle transform = null;

		if (PRESENT) {
			try {
				MethodHandles.Lookup lookup = MethodHandles.publicLookup();
				Class<?> sprites = Class.forName("net.caffeinemc.mods.sodium.api.texture.SpriteUtil");
				Class<?> quads = Class.forName("net.caffeinemc.mods.sodium.client.model.quad.ModelQuadView");
				Class<?> matrices = Class.forName("net.caffeinemc.mods.sodium.api.math.MatrixHelper");
				mark = lookup.findVirtual(sprites, "markSpriteActive", MethodType.methodType(void.class, TextureAtlasSprite.class))
					.bindTo(sprites.getField("INSTANCE").get(null));
				normal = lookup.findVirtual(quads, "sodium$getAccurateNormal", MethodType.methodType(int.class, int.class))
					.asType(MethodType.methodType(int.class, BakedQuad.class, int.class));
				transform = lookup.findStatic(matrices, "transformNormal", MethodType.methodType(int.class, Matrix3f.class, boolean.class, int.class));
			} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
				CafeteriaClient.LOGGER.warn("이 Sodium 과 맞춰 그리는 방법을 찾지 못해 3D 모델은 원래 방식으로 그립니다: {}", e.toString());
				transform = null;
			}
		}

		MARK_SPRITE = mark;
		QUAD_NORMAL = normal;
		TRANSFORM_NORMAL = transform;
	}

	private SodiumBridge() {
	}

	static boolean present() {
		return PRESENT;
	}

	/** Sodium 이 없거나, 있으면 맞춰 그릴 수 있는지. */
	static boolean supported() {
		return !PRESENT || TRANSFORM_NORMAL != null;
	}

	static void markSprites(TextureAtlasSprite[] sprites) {
		try {
			for (TextureAtlasSprite sprite : sprites) {
				MARK_SPRITE.invokeExact(sprite);
			}
		} catch (Throwable e) {
			throw failed(e);
		}
	}

	/** Sodium 이 셈해 둔 면의 법선 (x, y, z 한 바이트씩). 네 꼭짓점이 모두 같다. */
	static int normal(BakedQuad quad) {
		try {
			return (int) QUAD_NORMAL.invokeExact(quad, 0);
		} catch (Throwable e) {
			throw failed(e);
		}
	}

	static int transformNormal(Matrix3f matrix, boolean trusted, int normal) {
		try {
			return (int) TRANSFORM_NORMAL.invokeExact(matrix, trusted, normal);
		} catch (Throwable e) {
			throw failed(e);
		}
	}

	private static IllegalStateException failed(Throwable e) {
		return new IllegalStateException("Sodium 의 함수를 부르지 못했습니다", e);
	}
}
