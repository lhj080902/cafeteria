package io.github.lhj080902.cafeteria.itemmodel;

import net.minecraft.client.resources.model.geometry.BakedQuad;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * 풀어 둔 모델들. 열쇠는 면 목록 객체 그 자체다 (내용으로 견주면 면을 모두 훑게 된다).
 * <ul>
 *   <li>바뀔 수 없는 목록(List.copyOf, List.of)만 받는다. 다른 모드가 목록 하나를 고쳐 가며 다시 쓰면 옛 그림이 남기 때문이다.</li>
 *   <li>두 번째로 본 목록부터 푼다. 프레임마다 새 목록을 만드는 모드가 있으면 푸는 일이 헛일이 된다.</li>
 *   <li>처음 보는 모델이 한꺼번에 많이 나오면 (사람이 몰린 곳에 들어갈 때) 여러 프레임에 나눠 푼다. 차례가 오지 않은 것은 바닐라가 그린다.</li>
 *   <li>한동안 쓰지 않은 것은 버린다. 리소스를 다시 읽으면 목록이 새것으로 바뀌므로 그때는 모두 버린다 ({@link #clearAll}).</li>
 *   <li>풀지 않기로 한 목록({@link #reject})은 버려질 때까지 다시 풀지 않는다.</li>
 * </ul>
 */
public final class ModelCache {
	/** 이만큼(나노초) 쓰지 않은 모델은 버린다 (길어도 두 배). */
	private static final long LIFETIME = 5_000_000_000L;
	/** 풀어 둘 면의 수 한도. 면 하나가 80바이트쯤이라 40 MB 안팎이다. 넘으면 새 모델은 바닐라대로 그린다. */
	public static final int MAX_QUADS = 500_000;
	/** 한 모델의 면 수 한도 (법선의 차례를 short 로 적는다). */
	private static final int MAX_MODEL_QUADS = Short.MAX_VALUE;
	/** 풀지 않고 봤다고만 적어 둔 목록의 면 수 한도. 적어 두는 동안 그 목록이 메모리에 남는다. */
	private static final int MAX_SEEN_QUADS = 500_000;
	/** 이 시간(나노초)마다 아래 수만큼의 면만 새로 푼다. 풀 때마다 원래 방식과 맞춰 보므로(ItemModelWriter.verify) 그냥 그리는 것보다 몇 배 비싸다. */
	private static final long UNPACK_INTERVAL = 5_000_000L;
	/** 이보다 큰 모델은 하나씩 통째로 푼다. */
	private static final int UNPACK_QUADS = 2_000;
	private static final Set<Class<?>> IMMUTABLE = Set.of(List.of().getClass(), List.of(0).getClass());
	private static final Object SEEN = new Object();
	private static final Object REJECTED = new Object();
	/** 쓰고 있는 캐시들 (게임에는 하나뿐이다). */
	private static final Set<ModelCache> ALL = Collections.newSetFromMap(new WeakHashMap<>());

	private Map<List<BakedQuad>, Object> recent = new IdentityHashMap<>();
	private Map<List<BakedQuad>, Object> older = new IdentityHashMap<>();
	private int recentQuads;
	private int olderQuads;
	private int seenQuads;
	private long turned = System.nanoTime();
	private int unpackedQuads;
	private long unpackedSince = turned;

	public ModelCache() {
		ALL.add(this);
	}

	/** 리소스를 다시 읽었다. 옛 모델은 다시 나오지 않으므로 바로 버린다. 렌더 스레드에서 부른다. */
	public static void clearAll() {
		ALL.forEach(ModelCache::clear);
	}

	/** 오래된 것을 버릴 때와 새 모델을 더 풀어도 될 때가 됐는지 본다. 그리기를 시작할 때마다 부른다. */
	public void age(long now) {
		if (now - unpackedSince > UNPACK_INTERVAL) {
			unpackedSince = now;
			unpackedQuads = 0;
		}

		if (now - turned > LIFETIME) {
			turned = now;
			older = recent;
			olderQuads = recentQuads;
			recent = new IdentityHashMap<>();
			recentQuads = 0;
			seenQuads = 0;
		}
	}

	/** 풀어 둔 모델. 아직 풀지 않았거나 받을 수 없는 목록이면 null 이고, 그때는 바닐라대로 그린다. */
	public UnpackedModel get(List<BakedQuad> quads) {
		Object found = recent.get(quads);

		if (found instanceof UnpackedModel model) {
			return model;
		}

		if (found == null) {
			if (quads.isEmpty() || !IMMUTABLE.contains(quads.getClass()) || quads.size() > MAX_MODEL_QUADS) {
				return null;
			}

			found = older.remove(quads);

			if (found instanceof UnpackedModel model) {
				olderQuads -= model.quads;
				recentQuads += model.quads;
				recent.put(quads, model);
				return model;
			}

			if (seenQuads + quads.size() > MAX_SEEN_QUADS) {
				return null;
			}

			seenQuads += quads.size();
			recent.put(quads, found == null ? SEEN : found);

			if (found == null) {
				return null;
			}
		}

		if (found == REJECTED || recentQuads + olderQuads + quads.size() > MAX_QUADS) {
			return null;
		}

		if (unpackedQuads > 0 && unpackedQuads + quads.size() > UNPACK_QUADS) {
			return null;
		}

		unpackedQuads += quads.size();
		UnpackedModel model = new UnpackedModel(quads);
		recentQuads += model.quads;
		recent.put(quads, model);
		return model;
	}

	/** 이 목록은 바닐라대로 그린다. */
	void reject(List<BakedQuad> quads) {
		if (recent.put(quads, REJECTED) instanceof UnpackedModel model) {
			recentQuads -= model.quads;
		}
	}

	/** 모두 버린다. 빈 채로 불러도 되고, 그때는 하는 일이 없다. */
	public void clear() {
		if (!recent.isEmpty() || !older.isEmpty()) {
			recent = new IdentityHashMap<>();
			older = new IdentityHashMap<>();
			recentQuads = 0;
			olderQuads = 0;
			seenQuads = 0;
		}
	}

	/** 풀어 둔 면의 수. */
	public int quads() {
		return recentQuads + olderQuads;
	}
}
