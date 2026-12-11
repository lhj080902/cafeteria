package io.github.lhj080902.cafeteria;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;

/**
 * 게임이 켜져 있는 동안 설정 폴더에 표지 파일을 두고 그 수정 시각을 계속 지금으로 바꾼다.
 * Cafeteria 런처는 이 파일의 수정 시각이 20초 안이면 게임이 켜져 있다고 보고, 그동안에는 게임이 쓰는 파일(설정, 모드)을 바꾸지 않는다.
 * 런처가 직접 띄우지 않은 게임은 이것으로만 알 수 있다. 파일 이름, 폴더, 갱신 주기는 런처와의 약속이라 바꾸려면 런처도 같이 바꿔야 한다.
 *
 * <p>게임이 정상으로 꺼질 때는 파일을 지운다. 게임이 죽으면 파일이 남지만 갱신이 끊기므로 런처는 20초 뒤에 꺼진 것으로 본다.
 * 파일을 쓰거나 지우지 못해도 게임에는 영향을 주지 않는다 (경고를 한 번 남길 뿐이다).
 */
public final class RunningMarker {
	public static final String FILE_NAME = "cafeteria.running";
	public static final long INTERVAL_MS = 5000;

	/** 지금 표지를 갱신하는 스레드. 돌고 있지 않으면 null. 아래 두 값과 함께 이 클래스의 잠금 안에서만 읽고 쓴다. */
	private static Thread thread;
	private static Path file;
	/** 표지 파일을 다루지 못했다는 경고를 이미 남겼는지. */
	private static boolean warned;

	private RunningMarker() {
	}

	/** 표지 파일을 쓰고, 그 수정 시각을 INTERVAL_MS 마다 지금으로 바꾸는 데몬 스레드를 띄운다. 이미 돌고 있으면 아무것도 하지 않는다. */
	public static synchronized void start(Path configDir) {
		if (thread != null) {
			return;
		}

		file = configDir.resolve(FILE_NAME);
		write();
		// 게임 틱이 멈추는 동안(로딩 화면, 리소스 다시 읽기)에도 갱신돼야 하므로 틱이 아니라 따로 도는 스레드에서 한다. 데몬이라 게임이 꺼지는 것을 붙잡지 않는다.
		thread = new Thread(RunningMarker::run, "Cafeteria-RunningMarker");
		thread.setDaemon(true);
		thread.start();
	}

	/** 갱신을 멈추고 표지 파일을 지운다. 돌고 있지 않으면 아무것도 하지 않는다. */
	public static synchronized void stop() {
		if (thread == null) {
			return;
		}

		// 갱신 스레드는 잠금 안에서 자기가 아직 맡고 있는지를 본 다음에만 파일을 건드리므로, 여기서 지운 파일을 다시 만들지 못한다.
		thread = null;
		RunningMarker.class.notifyAll();

		try {
			Files.deleteIfExists(file);
		} catch (IOException | RuntimeException e) {
			warn(e);
		}
	}

	/** 갱신 스레드가 하는 일: stop 이 깨우거나 다른 스레드가 맡을 때까지 INTERVAL_MS 마다 갱신한다. 기다리는 동안에는 잠금을 놓는다. */
	private static synchronized void run() {
		Thread self = Thread.currentThread();

		while (thread == self) {
			try {
				RunningMarker.class.wait(INTERVAL_MS);
			} catch (InterruptedException e) {
				// 멈추라는 신호는 stop 만 보낸다. 그대로 계속 돈다.
			}

			if (thread == self) {
				refresh();
			}
		}
	}

	/** 수정 시각을 지금으로 바꾼다. 파일이 없어졌으면(밖에서 지웠으면) 다시 쓴다. */
	private static void refresh() {
		try {
			Files.setLastModifiedTime(file, FileTime.fromMillis(System.currentTimeMillis()));
		} catch (NoSuchFileException e) {
			write();
		} catch (IOException | RuntimeException e) {
			warn(e);
		}
	}

	/** 표지 파일을 쓴다. 내용은 프로세스 id 숫자 한 줄이다 (참고용. 런처는 수정 시각만 본다). */
	private static void write() {
		try {
			Files.createDirectories(file.getParent());
			Files.writeString(file, ProcessHandle.current().pid() + "\n", StandardCharsets.UTF_8);
		} catch (IOException | RuntimeException e) {
			warn(e);
		}
	}

	/** 표지 파일을 쓰거나 지우지 못했다는 경고를 로그에 남긴다. 게임이 켜져 있는 동안 한 번만 남긴다. */
	private static void warn(Exception e) {
		if (!warned) {
			warned = true;
			CafeteriaClient.LOGGER.warn("게임 실행 표지 파일({})을 쓰거나 지우지 못했습니다. 게임에는 영향이 없지만 Cafeteria 런처가 게임이 켜져 있는지 알지 못할 수 있습니다: {}", file, e.toString());
		}
	}
}
