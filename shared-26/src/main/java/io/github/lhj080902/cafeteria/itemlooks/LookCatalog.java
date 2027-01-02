package io.github.lhj080902.cafeteria.itemlooks;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** 지금 리소스에 있는 아이템의 모습들: 이름으로 찾으면 어느 아이템 파일을 어느 번호로 그리면 되는지 알려 준다. */
public final class LookCatalog {
	/** 모습 하나. file 은 아이템 파일의 id(아이템의 item_model 값)다. */
	public record Look(String name, String file, LookNumbers numbers) {
	}

	private final Map<String, LookTree> files;
	private final Map<String, List<Look>> looks = new TreeMap<>();

	private LookCatalog(Map<String, LookTree> files) {
		this.files = files;
	}

	/**
	 * @param files       모든 아이템 파일. 서버 팩에 없는 아이템도 지금 모습의 이름은 알아야 해서 바닐라의 것까지 받는다
	 * @param serverFiles 그 가운데 서버 팩의 것. 이 파일들의 모습만 고를 수 있다
	 */
	static LookCatalog of(Map<String, LookTree> files, Set<String> serverFiles) {
		LookCatalog catalog = new LookCatalog(files);
		files.forEach((file, tree) -> {
			if (serverFiles.contains(file)) {
				tree.looks().forEach((name, numbers) -> {
					if (!skipped(name.substring(0, Math.max(name.indexOf(':'), 0)))) {
						catalog.looks.computeIfAbsent(name, each -> new ArrayList<>(1)).add(new Look(name, file, numbers));
					}
				});
			}
		});
		return catalog;
	}

	/** 고를 수 있는 이름들 (차례대로). */
	public List<String> names() {
		return List.copyOf(looks.keySet());
	}

	/** 이름의 모습. 여러 파일에 있으면 preferredFile 의 것이 먼저다. 없으면 null. */
	Look find(String name, String preferredFile) {
		List<Look> found = looks.getOrDefault(name, List.of());
		return found.stream().filter(look -> look.file.equals(preferredFile)).findFirst().orElse(found.isEmpty() ? null : found.get(0));
	}

	/** 이 파일과 번호를 가진 아이템의 지금 모습 이름. 모르면 null. */
	String nameOf(String file, LookNumbers numbers) {
		LookTree tree = files.get(file);
		return tree == null ? null : tree.nameFor(numbers);
	}

	/** 사람이 친 이름을 목록의 이름과 같은 꼴로 고친다. */
	static String typed(String text) {
		String name = text.strip().toLowerCase(Locale.ROOT);
		return name.startsWith("minecraft:") ? name.substring("minecraft:".length()) : name;
	}

	/** 아이템으로 들 것이 아닌 것들: 몬스터의 몸 조각(modelengine)과, 메뉴에만 쓰려고 이름을 _ 로 시작하게 지은 것. */
	static boolean skipped(String namespace) {
		return namespace.equals("modelengine") || namespace.startsWith("_");
	}
}
