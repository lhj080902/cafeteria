package io.github.lhj080902.cafeteria.itemmodel;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicIntegerArray;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// 깨우는 신호를 놓치면 끼어들기(interrupt)로는 멈추지 않는다. 다른 스레드에서 돌려야 시간 제한이 듣는다.
@Timeout(value = 30, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class SplitWorkTest {
	/** 렌더 스레드가 프레임마다 여러 번 하는 일이라 되풀이해서 본다. */
	@Test
	void everyPieceOnce() {
		for (int round = 0; round < 20_000; round++) {
			AtomicIntegerArray seen = new AtomicIntegerArray(7);
			new SplitWork(7, seen::incrementAndGet).run(ForkJoinPool.commonPool(), 4);
			assertEquals("[1, 1, 1, 1, 1, 1, 1]", seen.toString());
		}
	}

	/** 잠들었다가 깨는 길을 되풀이한다. 깨우는 신호를 놓치면 여기서 멈춘다. */
	@Test
	void wakesUpEveryTime() {
		Thread owner = Thread.currentThread();

		for (int round = 0; round < 3_000; round++) {
			CountDownLatch taken = new CountDownLatch(1);
			AtomicInteger finished = new AtomicInteger();
			new SplitWork(2, i -> {
				if (Thread.currentThread() == owner) {
					await(taken);
				} else {
					taken.countDown();
					long end = System.nanoTime() + 100_000L;

					while (System.nanoTime() < end) {
						Thread.onSpinWait();
					}
				}

				finished.incrementAndGet();
			}).run(ForkJoinPool.commonPool(), 2);
			assertEquals(2, finished.get());
		}
	}

	@Test
	void finishesAloneWhenNobodyHelps() {
		AtomicInteger seen = new AtomicInteger();
		new SplitWork(50, i -> seen.incrementAndGet()).run(task -> { }, 4);
		assertEquals(50, seen.get());
	}

	/** 조각을 집어 간 스레드가 늦어도 (운영체제가 멈춰 세웠을 때) 기다리는 스레드가 코어 하나를 다 쓰지 않는다. */
	@Test
	void waitsWithoutBurningTheCpu() {
		ThreadMXBean threads = ManagementFactory.getThreadMXBean();
		Thread owner = Thread.currentThread();
		CountDownLatch taken = new CountDownLatch(1);
		AtomicInteger finished = new AtomicInteger();
		long before = threads.getCurrentThreadCpuTime();
		new SplitWork(2, i -> {
			if (Thread.currentThread() == owner) {
				await(taken);
			} else {
				taken.countDown();
				sleep(600);
			}

			finished.incrementAndGet();
		}).run(newThread(), 2);
		long used = (threads.getCurrentThreadCpuTime() - before) / 1_000_000;
		assertEquals(2, finished.get(), "집어 간 조각이 끝나기 전에 돌아왔습니다");
		assertTrue(used < 200, "기다리는 동안 CPU 를 " + used + " ms 썼습니다");
	}

	@Test
	void throwsAfterEveryPieceIsDone() {
		RuntimeException broken = new RuntimeException("조각 0");
		CountDownLatch taken = new CountDownLatch(1);
		AtomicInteger finished = new AtomicInteger();
		Thread owner = Thread.currentThread();
		IllegalStateException thrown = assertThrows(IllegalStateException.class, () -> new SplitWork(2, i -> {
			if (Thread.currentThread() == owner) {
				await(taken);
				throw broken;
			}

			taken.countDown();
			sleep(100);
			finished.incrementAndGet();
		}).run(newThread(), 2));
		assertSame(broken, thrown.getCause());
		assertEquals(1, finished.get(), "다른 스레드가 아직 쓰는데 돌아왔습니다");
	}

	/** 도울 스레드를 더 만들지 못해도 (메모리 부족), 이미 돕고 있는 스레드가 버퍼에서 손을 뗀 뒤에 돌아온다. */
	@Test
	void waitsEvenIfAHelperCannotStart() {
		CountDownLatch taken = new CountDownLatch(1);
		AtomicInteger finished = new AtomicInteger();
		AtomicInteger started = new AtomicInteger();
		OutOfMemoryError full = new OutOfMemoryError("스레드를 더 만들 수 없음");
		Executor helpers = task -> {
			if (started.getAndIncrement() > 0) {
				await(taken);
				throw full;
			}

			newThread().execute(task);
		};
		assertSame(full, assertThrows(OutOfMemoryError.class, () -> new SplitWork(3, i -> {
			taken.countDown();
			sleep(100);
			finished.incrementAndGet();
		}).run(helpers, 3)));
		assertEquals(3, finished.get(), "다른 스레드가 아직 쓰는데 돌아왔습니다");
	}

	private static Executor newThread() {
		return task -> {
			Thread thread = new Thread(task, "split-work-test");
			thread.setDaemon(true);
			thread.start();
		};
	}

	private static void await(CountDownLatch latch) {
		try {
			latch.await();
		} catch (InterruptedException e) {
			throw new AssertionError(e);
		}
	}

	private static void sleep(long millis) {
		try {
			Thread.sleep(millis);
		} catch (InterruptedException e) {
			throw new AssertionError(e);
		}
	}
}
