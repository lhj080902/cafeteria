package io.github.lhj080902.cafeteria.test;

import io.github.lhj080902.cafeteria.fastpack.FastPack;
import io.github.lhj080902.cafeteria.fastpack.ServerPackOrder;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static io.github.lhj080902.cafeteria.test.Checks.*;

/**
 * 네 판이 함께 쓰는 게임 테스트: FastPack 과 리소스팩 목록.
 * 판마다 있는 CafeteriaClientGameTest.runTest 가 그 판의 차례대로 부른다.
 */
final class FastPackTests {
	private FastPackTests() {
	}

	/** 리소스를 다시 읽을 때마다 올라가는 수를 단다 (ServerResourcePackTest 와 같은 방식). 단 뒤에 일어난 것만 센다. */
	static AtomicInteger countReloads(ClientGameTestContext context) {
		AtomicInteger reloads = new AtomicInteger();
		context.runOnClient(minecraft -> ((ReloadableResourceManager) minecraft.getResourceManager())
			.registerReloadListener((ResourceManagerReloadListener) manager -> reloads.incrementAndGet()));
		return reloads;
	}

	/**
	 * 로그에 남기는 팩 주소와 오류 글에는 호스트만 남아야 한다. 경로와 쿼리에는 플레이어마다 다른 서명이 들어 있을 수 있고,
	 * 로그는 도움을 구할 때 그대로 붙여 넣는 파일이다. 자바의 오류 글에는 받으려던 주소가 통째로 들어가곤 하므로 그것도 본다.
	 */
	static void checkFastPackLogText() {
		String address = "https://player:secret@packs.example.org:8443/signed/pack.zip?token=abc123#part";
		String host;

		try {
			host = FastPack.host(java.net.URI.create(address).toURL());
		} catch (java.net.MalformedURLException e) {
			throw new AssertionError(e);
		}

		check("packs.example.org".equals(host), "로그에 남길 팩 주소가 호스트가 아닙니다: " + host);

		List<Throwable> errors = List.of(
			new java.io.FileNotFoundException(address),
			new java.io.IOException("Server returned HTTP response code: 403 for URL: " + address),
			new java.io.IOException("redirected from " + address + " to http://[::1]:8080/other/pack.zip?token=abc123"));

		for (Throwable error : errors) {
			String text = FastPack.safeText(error);
			check(text.contains("packs.example.org") && text.startsWith(error.getClass().getName()), "로그에 남길 오류 글에 오류의 종류나 호스트가 없습니다: " + text);

			for (String secret : List.of("player", "secret", "8443", "signed", "pack.zip", "token", "abc123", "part", "8080", "other")) {
				check(!text.contains(secret), "로그에 남길 오류 글에 팩 주소의 호스트가 아닌 부분(" + secret + ")이 남아 있습니다: " + text);
			}
		}

		check(FastPack.safeText(errors.get(2)).contains("[::1]"), "IPv6 주소로 된 호스트가 오류 글에 남지 않았습니다: " + FastPack.safeText(errors.get(2)));
		Throwable plain = new java.io.IOException("받은 크기가 맞지 않음 1/2");
		check(FastPack.safeText(plain).equals(plain.toString()), "주소가 없는 오류 글이 바뀌었습니다: " + FastPack.safeText(plain));
	}

	static void checkArranged(List<Pack> selected, Set<String> above, List<Pack> expected) {
		List<Pack> arranged = ServerPackOrder.arrange(selected, above);
		check(arranged.equals(expected), "서버 팩을 옮긴 결과가 다릅니다: " + packIds(selected) + " 에서 " + above + " 아래로 → " + packIds(arranged) + " (기대 " + packIds(expected) + ")");
	}

	static List<String> packIds(List<Pack> packs) {
		return packs.stream().map(Pack::getId).toList();
	}
}
