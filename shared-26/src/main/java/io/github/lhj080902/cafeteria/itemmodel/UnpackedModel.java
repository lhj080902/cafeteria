package io.github.lhj080902.cafeteria.itemmodel;

import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import org.joml.Vector3fc;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 아이템 모델 하나의 면을 배열로 풀어 둔 것. 바닐라는 프레임마다 면 객체를 하나씩 따라가며 재질과 좌표를 다시 읽는데,
 * 그 값은 리소스를 다시 읽을 때까지 바뀌지 않으므로 한 번만 읽어 둔다. 만든 뒤에는 바뀌지 않아서 여러 스레드가 함께 읽어도 된다.
 */
public final class UnpackedModel {
	static final int VERTICES = 4;

	/** 잇달아 있고 그리는 방법과 색이 같은 면들 [from, to). glintType 은 마법 부여로 반짝일 때 그리는 방법이다. */
	record Run(RenderType type, RenderType glintType, int tint, int from, int to) {
	}

	final int quads;
	/** 꼭짓점마다 x, y, z. */
	final float[] positions;
	/** 꼭짓점마다 u, v. */
	final float[] uvs;
	/** 서로 다른 법선들 (QuadNormals 의 값). */
	final int[] normals;
	/** 면마다 normals 의 차례. */
	final short[] normalOf;
	/** 면마다 스스로 내는 빛 (0~15). */
	final byte[] emissions;
	final Run[] runs;
	/** 이 모델이 쓰는 텍스처들 (Sodium 에 쓰는 중이라고 알린다). */
	final TextureAtlasSprite[] sprites;
	/** 실제 putBakedQuad 가 쓴 것과 맞춰 봤는지 (ItemModelWriter.verify). 렌더 스레드에서만 만진다. */
	boolean verified;

	UnpackedModel(List<BakedQuad> source) {
		quads = source.size();
		positions = new float[quads * VERTICES * 3];
		uvs = new float[quads * VERTICES * 2];
		normalOf = new short[quads];
		emissions = new byte[quads];
		List<Run> runs = new ArrayList<>();
		List<TextureAtlasSprite> sprites = new ArrayList<>();
		// 돌려 놓은 네모가 많아도 법선은 몇백 가지를 넘지 않는다. 넘더라도 차례가 short 를 벗어나지 않게 면 수를 ModelCache 가 막는다.
		Map<Integer, Integer> normals = new LinkedHashMap<>();
		RenderType type = null;
		RenderType glintType = null;
		int tint = 0;
		int from = 0;

		for (int quad = 0; quad < quads; quad++) {
			BakedQuad baked = source.get(quad);
			BakedQuad.MaterialInfo material = baked.materialInfo();
			normalOf[quad] = normals.computeIfAbsent(QuadNormals.of(baked), key -> normals.size()).shortValue();
			emissions[quad] = (byte) material.lightEmission();

			for (int vertex = 0; vertex < VERTICES; vertex++) {
				int index = quad * VERTICES + vertex;
				Vector3fc position = baked.position(vertex);
				long uv = baked.packedUV(vertex);
				positions[index * 3] = position.x();
				positions[index * 3 + 1] = position.y();
				positions[index * 3 + 2] = position.z();
				uvs[index * 2] = UVPair.unpackU(uv);
				uvs[index * 2 + 1] = UVPair.unpackV(uv);
			}

			if (material.sprite() != null && !sprites.contains(material.sprite())) {
				sprites.add(material.sprite());
			}

			if (quad > 0 && (type != material.itemRenderType() || glintType != material.itemGlintRenderType() || tint != material.tintIndex())) {
				runs.add(new Run(type, glintType, tint, from, quad));
				from = quad;
			}

			type = material.itemRenderType();
			glintType = material.itemGlintRenderType();
			tint = material.tintIndex();
		}

		if (quads > 0) {
			runs.add(new Run(type, glintType, tint, from, quads));
		}

		this.normals = normals.keySet().stream().mapToInt(Integer::intValue).toArray();
		this.runs = runs.toArray(Run[]::new);
		this.sprites = sprites.toArray(TextureAtlasSprite[]::new);
	}
}
