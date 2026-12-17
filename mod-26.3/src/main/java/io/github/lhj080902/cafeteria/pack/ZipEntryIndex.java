package io.github.lhj080902.cafeteria.pack;

import java.util.Arrays;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.WeakHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * zip 의 항목을 이름순으로 둔 색인.
 *
 * <p>바닐라는 폴더 하나의 목록을 물을 때마다 zip 의 항목을 처음부터 끝까지 훑는다. 게임은 네임스페이스마다, 오버레이마다, 폴더 종류마다 묻기 때문에
 * 파일이 수만 개인 서버 팩에서는 이 훑기가 적용 시간의 대부분이 된다. 이름순으로 한 번만 늘어놓으면 묻는 폴더의 항목만 바로 꺼낼 수 있다.
 */
public final class ZipEntryIndex {
	/** 열려 있는 zip 마다 하나. 팩을 닫아 zip 을 아무도 쓰지 않게 되면, 그다음에 색인을 찾을 때 지워진다. */
	private static final Map<ZipFile, ZipEntry[]> INDEXES = new WeakHashMap<>();

	private ZipEntryIndex() {
	}

	/** 이름이 prefix 로 시작하는 항목들. 이름이 같은 항목끼리는 zip 안의 차례를 지킨다. */
	public static Enumeration<ZipEntry> startingWith(ZipFile zip, String prefix) {
		ZipEntry[] entries = entries(zip);
		int first = firstAtLeast(entries, prefix);

		return new Enumeration<>() {
			private int next = first;

			@Override
			public boolean hasMoreElements() {
				return next < entries.length && entries[next].getName().startsWith(prefix);
			}

			@Override
			public ZipEntry nextElement() {
				if (!hasMoreElements()) {
					throw new NoSuchElementException();
				}

				return entries[next++];
			}
		};
	}

	/** 여러 스레드가 한꺼번에 물으므로 한 스레드가 만드는 동안 나머지는 기다린다. */
	private static synchronized ZipEntry[] entries(ZipFile zip) {
		return INDEXES.computeIfAbsent(zip, file -> {
			PackLoading.countZipIndex();
			ZipEntry[] entries = file.stream().toArray(ZipEntry[]::new);
			Arrays.sort(entries, Comparator.comparing(ZipEntry::getName));
			return entries;
		});
	}

	private static int firstAtLeast(ZipEntry[] entries, String name) {
		int low = 0;
		int high = entries.length;

		while (low < high) {
			int middle = (low + high) >>> 1;

			if (entries[middle].getName().compareTo(name) < 0) {
				low = middle + 1;
			} else {
				high = middle;
			}
		}

		return low;
	}
}
