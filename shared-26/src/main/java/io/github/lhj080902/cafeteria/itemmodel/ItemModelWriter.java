package io.github.lhj080902.cafeteria.itemmodel;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.mixin.itemmodel.BufferBuilderAccessor;
import io.github.lhj080902.cafeteria.mixin.itemmodel.ByteBufferBuilderAccessor;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.util.ARGB;
import org.joml.Math;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

/**
 * 아이템 모델(손에 든 것, 머리에 쓴 것, item_display)의 꼭짓점을 쓰는 빠른 길. 쓰는 내용은 원래 방식과 바이트까지 같다.
 * 다른 모드가 원래 방식(putBakedQuad)을 바꿔 놓았을 수 있으므로, 모델을 처음 쓸 때 한 번은 둘 다 써서 맞춰 본다 ({@link #verify}).
 *
 * <p>바닐라의 ItemFeatureRenderer 는 면마다 재질을 찾고, 버퍼에서 꼭짓점 하나만큼씩 자리를 얻고, 꼭짓점마다 객체를 만들어 좌표를 옮긴다.
 * 3D 리소스팩을 쓰는 서버에서는 이 일이 프레임마다 수만~십수만 면이라 렌더 스레드의 시간을 많이 쓴다.
 * 여기서는 풀어 둔 모델({@link UnpackedModel})로 묶음마다 자리를 한 번에 얻어 두고, 내용은 {@link #finish} 에서 한꺼번에 쓴다 (많으면 여러 코어로).
 *
 * <p>렌더 스레드에서만 부른다. {@link #begin} 과 {@link #finish} 사이에서만 모델을 받는다:
 * 두 믹스인 가운데 하나만 붙었을 때 자리만 얻고 내용을 쓰지 않는 일이 없게 하기 위한 것이다.
 */
public final class ItemModelWriter {
	/** 엔티티 꼭짓점 형식의 크기: 위치 12, 색 4, 텍스처 좌표 8, 덧씌우는 색 4, 빛 4, 법선 4 (마지막 바이트는 쓰지 않는다). */
	private static final int VERTEX_SIZE = 36;
	private static final int MAX_BUFFER_VERTICES = 0xFFFFFF;
	/** 면이 이보다 적으면 나누는 비용이 더 들어서 렌더 스레드가 혼자 쓴다. */
	private static final int PARALLEL_QUADS = 4_000;
	/** 한 스레드가 한 번에 가져가는 면의 수. */
	private static final int PIECE_QUADS = 1_000;
	private static final int MAX_THREADS = 6;
	private static final boolean SUPPORTED = ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN && SodiumBridge.supported();

	/** 빠른 길로 쓴 면의 수 (검사용). 렌더 스레드에서만 만진다. */
	private static long fastQuads;
	/** 빠른 길을 쓸지. 바닐라와 견주거나 문제를 가를 때 -Dcafeteria.vanillaItemModels=true 로 끈다. */
	private static volatile boolean enabled = !Boolean.getBoolean("cafeteria.vanillaItemModels");

	/** 자리를 얻어 둔 묶음 하나. 버퍼가 커지면 주소가 바뀌므로 자리는 버퍼 처음부터의 거리로 적는다. */
	private record Piece(UnpackedModel model, int from, int to, PoseStack.Pose pose, int[] normals, int color, int overlay, int light, ByteBufferBuilder buffer, long offset) {
	}

	private final ModelCache cache = new ModelCache();
	private final List<Piece> pieces = new ArrayList<>();
	private int pendingQuads;
	private boolean open;
	/** 형식을 알아보는 데만 쓰는 작은 버퍼. */
	private final ByteBufferBuilder probe = new ByteBufferBuilder(256);
	private static boolean mismatchReported;

	public static boolean enabled() {
		return SUPPORTED && enabled;
	}

	public static void setEnabled(boolean enabled) {
		ItemModelWriter.enabled = enabled;
	}

	public static boolean supported() {
		return SUPPORTED;
	}

	public static long fastQuads() {
		return fastQuads;
	}

	/** 아이템 묶음 하나를 그리기 시작한다. */
	public void begin() {
		discard();
		cache.age(System.nanoTime());
		open = enabled() && plainFormat();
	}

	/** 셰이더 모드가 엔티티 형식을 늘려 두지 않았는지. 늘려 두었으면 이 묶음은 모두 바닐라대로 그린다. */
	private boolean plainFormat() {
		return plain((BufferBuilderAccessor) new BufferBuilder(probe, PrimitiveTopology.QUADS, DefaultVertexFormat.ENTITY));
	}

	private static boolean plain(BufferBuilderAccessor builder) {
		return builder.cafeteria$entityFormat() && builder.cafeteria$vertexSize() == VERTEX_SIZE;
	}

	/**
	 * 아이템 하나를 받는다.
	 *
	 * @param builders 그리는 방법에 맞는 버퍼를 주는 바닐라의 함수
	 * @return 받지 않았으면 false (바닐라가 그린다). 받지 않을 때는 아무것도 쓰지 않는다
	 */
	public boolean submit(ItemFeatureRenderer.Submit submit, Function<RenderType, VertexConsumer> builders) {
		// 반짝이는 것과 외곽선은 다른 형식으로 쓰므로 바닐라에 맡긴다.
		if (!open || submit.foilType() != ItemStackRenderState.FoilType.NONE || submit.outlineColor() != 0) {
			return false;
		}

		UnpackedModel model = cache.get(submit.quads());

		if (model == null || !model.verified && !verify(submit, model)) {
			return false;
		}

		int[] normals = QuadNormals.transform(submit.pose(), model.normals);

		for (UnpackedModel.Run run : model.runs) {
			int color = color(submit, run);
			VertexConsumer builder = builders.apply(run.type());

			if (reserve(builder, model, run, submit, normals, color)) {
				fastQuads += run.to() - run.from();
			} else {
				writeOriginal(builder, submit, run, color);
			}
		}

		if (SodiumBridge.present()) {
			SodiumBridge.markSprites(model.sprites);
		}

		return true;
	}

	private static int color(ItemFeatureRenderer.Submit submit, UnpackedModel.Run run) {
		int[] tints = submit.tintLayers();
		return run.tint() < 0 || run.tint() >= tints.length ? ItemFeatureRenderer.NO_TINT : tints[run.tint()];
	}

	/**
	 * 처음 쓰는 모델을 원래 방식(putBakedQuad)과 빠른 길로 한 번씩 써서 바이트로 견준다. 다르면 그 모델은 계속 원래 방식으로 그린다.
	 * 우리가 모르는 모드나 Sodium 의 새 버전이 putBakedQuad 를 바꿔 놓아도 다르게 그리지 않기 위한 것이다.
	 */
	private boolean verify(ItemFeatureRenderer.Submit submit, UnpackedModel model) {
		int bytes = (int) quadBytes(model.quads);

		try (ByteBufferBuilder original = new ByteBufferBuilder(bytes); ByteBufferBuilder fast = new ByteBufferBuilder(bytes)) {
			BufferBuilder builder = new BufferBuilder(original, PrimitiveTopology.QUADS, DefaultVertexFormat.ENTITY);
			int[] normals = QuadNormals.transform(submit.pose(), model.normals);
			long offset = fast.reserve(bytes) - ((ByteBufferBuilderAccessor) fast).cafeteria$pointer();

			for (UnpackedModel.Run run : model.runs) {
				int color = color(submit, run);
				writeOriginal(builder, submit, run, color);
				write(new Piece(model, run.from(), run.to(), submit.pose(), normals, ARGB.toABGR(color), submit.overlayCoords(), submit.lightCoords(), fast, offset + quadBytes(run.from())));
			}

			try (MeshData mesh = builder.buildOrThrow()) {
				ByteBuffer expected = mesh.vertexBuffer();
				ByteBuffer actual = MemoryUtil.memByteBuffer(((ByteBufferBuilderAccessor) fast).cafeteria$pointer() + offset, bytes);
				model.verified = same(expected, actual, bytes);
			}
		}

		if (!model.verified) {
			cache.reject(submit.quads());

			if (!mismatchReported) {
				mismatchReported = true;
				CafeteriaClient.LOGGER.warn("다른 모드가 3D 모델을 다르게 그려서, 맞지 않는 모델은 원래 방식으로 그립니다");
			}
		}

		return model.verified;
	}

	private static boolean same(ByteBuffer expected, ByteBuffer actual, int bytes) {
		if (expected.remaining() != bytes) {
			return false;
		}

		for (int i = 0; i < bytes; i++) {
			// 꼭짓점의 마지막 바이트는 쓰지 않는 자리다.
			if (i % VERTEX_SIZE != VERTEX_SIZE - 1 && expected.get(expected.position() + i) != actual.get(i)) {
				return false;
			}
		}

		return true;
	}

	/** 버퍼에서 이 묶음의 자리를 한 번에 얻는다. 우리가 아는 버퍼와 형식이 아니면 false (셰이더 모드가 형식을 늘린 경우 등). */
	private boolean reserve(VertexConsumer consumer, UnpackedModel model, UnpackedModel.Run run, ItemFeatureRenderer.Submit submit, int[] normals, int color) {
		if (consumer.getClass() != BufferBuilder.class || !run.type().canConsolidateConsecutiveGeometry()) {
			return false;
		}

		BufferBuilderAccessor builder = (BufferBuilderAccessor) consumer;
		int vertices = (run.to() - run.from()) * UnpackedModel.VERTICES;

		if (!plain(builder) || builder.cafeteria$vertices() + vertices > MAX_BUFFER_VERTICES) {
			return false;
		}

		builder.cafeteria$ensureBuilding();
		builder.cafeteria$endLastVertex();
		ByteBufferBuilder buffer = builder.cafeteria$buffer();
		long pointer = buffer.reserve(vertices * VERTEX_SIZE);
		builder.cafeteria$setVertices(builder.cafeteria$vertices() + vertices);
		builder.cafeteria$setVertexPointer(pointer + (long) (vertices - 1) * VERTEX_SIZE);
		long offset = pointer - ((ByteBufferBuilderAccessor) buffer).cafeteria$pointer();
		int abgr = ARGB.toABGR(color);

		for (int from = run.from(); from < run.to(); from += PIECE_QUADS) {
			int to = java.lang.Math.min(from + PIECE_QUADS, run.to());
			pieces.add(new Piece(model, from, to, submit.pose(), normals, abgr, submit.overlayCoords(), submit.lightCoords(), buffer, offset + quadBytes(from - run.from())));
		}

		pendingQuads += run.to() - run.from();
		return true;
	}

	private static long quadBytes(int quads) {
		return (long) quads * UnpackedModel.VERTICES * VERTEX_SIZE;
	}

	private static void writeOriginal(VertexConsumer builder, ItemFeatureRenderer.Submit submit, UnpackedModel.Run run, int color) {
		QuadInstance instance = new QuadInstance();
		instance.setLightCoords(submit.lightCoords());
		instance.setOverlayCoords(submit.overlayCoords());
		instance.setColor(color);

		for (BakedQuad quad : submit.quads().subList(run.from(), run.to())) {
			builder.putBakedQuad(submit.pose(), quad, instance);
		}
	}

	/** 얻어 둔 자리에 내용을 모두 쓴다. 바닐라가 이 버퍼를 읽기 전에 끝난다. */
	public void finish() {
		open = false;

		try {
			int threads = java.lang.Math.min(java.lang.Math.min(ForkJoinPool.getCommonPoolParallelism() + 1, MAX_THREADS), pieces.size());

			if (pendingQuads < PARALLEL_QUADS || threads < 2) {
				pieces.forEach(ItemModelWriter::write);
			} else {
				new Batch(pieces.toArray(Piece[]::new)).run(threads);
			}
		} finally {
			discard();
		}
	}

	/** 쓰지 않은 것을 버린다. 그리다가 오류가 났을 때 옛 자리에 다음 프레임이 쓰지 않게 한다. */
	public void discard() {
		open = false;
		pieces.clear();
		pendingQuads = 0;
	}

	/**
	 * 여러 스레드가 나눠 쓰는 한 묶음. 렌더 스레드도 함께 쓰고, 다른 스레드가 이미 집어 간 조각만 기다린다.
	 * 다른 스레드가 모두 바쁘면 렌더 스레드가 혼자 끝까지 쓴다. 늦게 온 스레드는 남은 조각이 없으므로 아무것도 하지 않는다.
	 */
	private static final class Batch {
		private final Piece[] pieces;
		private final AtomicInteger next = new AtomicInteger();
		private final AtomicInteger done = new AtomicInteger();
		private volatile Throwable failure;

		private Batch(Piece[] pieces) {
			this.pieces = pieces;
		}

		private void run(int threads) {
			for (int i = 1; i < threads; i++) {
				ForkJoinPool.commonPool().execute(this::work);
			}

			work();

			while (done.get() < pieces.length) {
				Thread.onSpinWait();
			}

			if (failure != null) {
				throw new IllegalStateException("3D 모델을 쓰지 못했습니다", failure);
			}
		}

		/** 오류가 나도 조각을 끝난 것으로 센다. 그래야 모든 스레드가 버퍼에서 손을 뗀 뒤에 돌아간다. */
		private void work() {
			for (int i = next.getAndIncrement(); i < pieces.length; i = next.getAndIncrement()) {
				try {
					write(pieces[i]);
				} catch (Throwable e) {
					failure = e;
				} finally {
					done.incrementAndGet();
				}
			}
		}
	}

	private static void write(Piece piece) {
		UnpackedModel model = piece.model;
		float[] positions = model.positions;
		float[] uvs = model.uvs;
		Matrix4f pose = piece.pose.pose();
		float m00 = pose.m00(), m01 = pose.m01(), m02 = pose.m02();
		float m10 = pose.m10(), m11 = pose.m11(), m12 = pose.m12();
		float m20 = pose.m20(), m21 = pose.m21(), m22 = pose.m22();
		float m30 = pose.m30(), m31 = pose.m31(), m32 = pose.m32();
		QuadInstance emissive = null;
		long pointer = ((ByteBufferBuilderAccessor) piece.buffer).cafeteria$pointer() + piece.offset;

		for (int quad = piece.from; quad < piece.to; quad++) {
			int normal = piece.normals[model.normalOf[quad]];
			int light = piece.light;

			if (model.emissions[quad] != 0) {
				if (emissive == null) {
					emissive = new QuadInstance();
					emissive.setLightCoords(piece.light);
				}

				light = emissive.getLightCoordsWithEmission(0, model.emissions[quad]);
			}

			for (int vertex = quad * UnpackedModel.VERTICES, end = vertex + UnpackedModel.VERTICES; vertex < end; vertex++, pointer += VERTEX_SIZE) {
				float x = positions[vertex * 3];
				float y = positions[vertex * 3 + 1];
				float z = positions[vertex * 3 + 2];
				// Matrix4f.transformPosition 과 같은 차례로 셈해야 끝자리까지 같다. 반짝이는 부분은 바닐라가 그리므로 조금만 달라도 깜빡인다.
				MemoryUtil.memPutFloat(pointer, Math.fma(m00, x, Math.fma(m10, y, Math.fma(m20, z, m30))));
				MemoryUtil.memPutFloat(pointer + 4, Math.fma(m01, x, Math.fma(m11, y, Math.fma(m21, z, m31))));
				MemoryUtil.memPutFloat(pointer + 8, Math.fma(m02, x, Math.fma(m12, y, Math.fma(m22, z, m32))));
				MemoryUtil.memPutInt(pointer + 12, piece.color);
				MemoryUtil.memPutFloat(pointer + 16, uvs[vertex * 2]);
				MemoryUtil.memPutFloat(pointer + 20, uvs[vertex * 2 + 1]);
				MemoryUtil.memPutInt(pointer + 24, piece.overlay);
				MemoryUtil.memPutInt(pointer + 28, light);
				MemoryUtil.memPutShort(pointer + 32, (short) normal);
				MemoryUtil.memPutByte(pointer + 34, (byte) (normal >> 16));
			}
		}
	}
}
