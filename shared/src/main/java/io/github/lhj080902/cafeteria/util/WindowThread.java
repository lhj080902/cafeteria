package io.github.lhj080902.cafeteria.util;

import io.github.lhj080902.cafeteria.CafeteriaClient;
import java.lang.reflect.Method;

/**
 * 게임 창을 만든 스레드에서 해야 하는 일(윈도우 입력기 떼고 붙이기, 한/영 맞추기)을 그 스레드에서 한다.
 * 바닐라는 게임 창의 스레드가 곧 렌더 스레드라 바로 한다.
 * Ixeris 는 창과 이벤트를 메인 스레드에 두고 게임을 다른 스레드("Render thread")에서 돌려서, 그대로 부르면 창의 입력기가 따라오지 않아
 * 한/영 키가 윈도우 입력기로 가고(Cafeteria 가 받지 못해 한/A 표시가 바뀌지 않는다) 한/영 맞추기(ImmSetConversionStatus)는 거절된다.
 * 그래서 Ixeris 가 켜져 있으면 그 공개 API(me.decce.ixeris.api.IxerisApi, 4.7.1 에서 확인)로 메인 스레드에 맡긴다.
 * 맡긴 일은 맡긴 차례대로 나중에 돈다. API 를 찾지 못하면 예전처럼 지금 스레드에서 한다.
 */
public final class WindowThread {
	private static boolean checked;
	private static Object ixeris;
	private static Method onMainThread;
	private static Method runLater;

	private WindowThread() {
	}

	/** task 를 게임 창의 스레드에서 한다. 지금 그 스레드면 바로 한다. */
	public static void run(Runnable task) {
		Object api = ixeris();

		if (api != null) {
			try {
				if (!Boolean.TRUE.equals(onMainThread.invoke(api))) {
					runLater.invoke(api, task);
					return;
				}
			} catch (ReflectiveOperationException | RuntimeException e) {
				ixeris = null;
				CafeteriaClient.LOGGER.warn("[한글 채팅] Ixeris 의 메인 스레드에 맡기지 못해 지금 스레드에서 합니다: {}", e.toString());
			}
		}

		task.run();
	}

	private static Object ixeris() {
		if (!checked) {
			checked = true;

			try {
				Class<?> type = Class.forName("me.decce.ixeris.api.IxerisApi");
				Object api = type.getMethod("getInstance").invoke(null);

				if (Boolean.TRUE.equals(type.getMethod("isEnabled").invoke(api))) {
					onMainThread = type.getMethod("isOnMainThread");
					runLater = type.getMethod("runLaterOnMainThread", Runnable.class);
					ixeris = api;
					CafeteriaClient.LOGGER.info("[한글 채팅] Ixeris 와 함께라서 윈도우 입력기는 게임 창의 스레드(Ixeris 메인 스레드)에서 다룹니다");
				}
			} catch (ClassNotFoundException e) {
				// Ixeris 가 없다.
			} catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
				CafeteriaClient.LOGGER.warn("[한글 채팅] Ixeris 를 알아보지 못해 윈도우 입력기는 지금 스레드에서 다룹니다: {}", e.toString());
			}
		}

		return ixeris;
	}
}
