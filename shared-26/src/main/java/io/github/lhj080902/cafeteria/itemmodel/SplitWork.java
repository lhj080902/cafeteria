package io.github.lhj080902.cafeteria.itemmodel;

import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;
import java.util.function.IntConsumer;

/**
 * 조각으로 나눈 일을 여러 스레드가 나눠 한다. 맡긴 스레드(만든 스레드)도 함께 하고, 다른 스레드가 이미 집어 간 조각만 기다린다.
 * 다른 스레드가 모두 바쁘면 맡긴 스레드가 혼자 끝까지 한다. 늦게 온 스레드는 남은 조각이 없으므로 아무것도 하지 않는다.
 */
final class SplitWork {
	/** 이만큼(나노초)은 돌면서 기다린다. 조각 하나는 보통 이보다 빨리 끝나고, 잠들었다 깨는 데도 이만큼 걸린다. */
	private static final long SPIN = 50_000L;

	private final int pieces;
	private final IntConsumer piece;
	private final Thread owner = Thread.currentThread();
	private final AtomicInteger next = new AtomicInteger();
	private final AtomicInteger done = new AtomicInteger();
	private volatile Throwable failure;

	SplitWork(int pieces, IntConsumer piece) {
		this.pieces = pieces;
		this.piece = piece;
	}

	/** 만든 스레드가 부른다. 모든 조각이 끝난 뒤에 돌아온다. 조각에서 난 오류는 모든 스레드가 손을 뗀 뒤에 던진다. */
	void run(Executor helpers, int threads) {
		try {
			for (int i = 1; i < threads; i++) {
				helpers.execute(this::work);
			}
		} finally {
			// 스레드를 더 만들지 못해 오류가 나도(메모리 부족), 이미 시작한 스레드가 손을 뗀 뒤에 돌아간다.
			finish();
		}

		if (failure != null) {
			throw new IllegalStateException("나눠 한 일이 실패했습니다", failure);
		}
	}

	private void finish() {
		work();
		long asleep = System.nanoTime() + SPIN;

		// 집어 간 스레드를 운영체제가 멈춰 세웠으면 오래 걸린다. 그때는 코어를 비켜 줘야 그 스레드가 빨리 돌아온다.
		while (done.get() < pieces) {
			if (System.nanoTime() < asleep) {
				Thread.onSpinWait();
			} else {
				LockSupport.park(this);
			}
		}
	}

	/** 오류가 나도 조각을 끝난 것으로 센다. 그래야 모든 스레드가 버퍼에서 손을 뗀 뒤에 돌아간다. */
	private void work() {
		for (int i = next.getAndIncrement(); i < pieces; i = next.getAndIncrement()) {
			try {
				piece.accept(i);
			} catch (Throwable e) {
				failure = e;
			} finally {
				if (done.incrementAndGet() == pieces) {
					LockSupport.unpark(owner);
				}
			}
		}
	}
}
