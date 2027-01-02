package io.github.lhj080902.cafeteria.itemlooks;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * 리소스팩의 아이템 파일(items/….json) 하나: 번호를 주면 어느 모습인지 이름으로 말해 준다. 이름은 그 모습이 쓰는 첫 모델의 경로다.
 *
 * <p>파일은 나무 모양이다. 번호로 갈리는 곳은 바닐라와 똑같이 고르고, 쓰는 중이거나 화면의 종류로 갈리는 곳은 가만히 들고 있을 때의 것을 이름으로 쓴다.
 */
public final class LookTree {
	/** 번호의 자리로 받는 가장 큰 값. 팩이 터무니없이 큰 자리를 적어도 그만큼 채우지 않는다. */
	private static final int MAX_INDEX = 63;
	private static final Node NOTHING = new Leaf(null);

	private interface Node {
		/** 이 번호일 때의 이름. 없으면 null. */
		String name(LookNumbers numbers);

		/** 이 아래에서 갈리는 번호를 모두 꼽는다. sofar 는 여기까지 오는 데 쓴 번호다. */
		void numbers(LookNumbers sofar, Consumer<LookNumbers> out);
	}

	private record Leaf(String model) implements Node {
		@Override
		public String name(LookNumbers numbers) {
			return model;
		}

		@Override
		public void numbers(LookNumbers sofar, Consumer<LookNumbers> out) {
			out.accept(sofar);
		}
	}

	/** 번호가 아닌 것으로 갈리는 곳. 가만히 들고 있을 때의 것을 앞에 둔다. */
	private record Either(List<Node> children) implements Node {
		@Override
		public String name(LookNumbers numbers) {
			for (Node child : children) {
				String name = child.name(numbers);

				if (name != null) {
					return name;
				}
			}

			return null;
		}

		@Override
		public void numbers(LookNumbers sofar, Consumer<LookNumbers> out) {
			children.forEach(child -> child.numbers(sofar, out));
		}
	}

	private record ByFloat(int index, float scale, float[] thresholds, List<Node> models, Node fallback) implements Node {
		@Override
		public String name(LookNumbers numbers) {
			float value = (index < numbers.floats().size() ? numbers.floats().get(index) : 0.0F) * scale;
			int entry = Float.isNaN(value) ? -1 : lastNotAbove(value);
			return (entry < 0 ? fallback : models.get(entry)).name(numbers);
		}

		/** 바닐라(RangeSelectItemModel)와 같은 찾기. 같은 문턱값이 여럿일 때 고르는 것까지 같아야 한다. */
		private int lastNotAbove(float value) {
			if (thresholds.length < 16) {
				for (int i = 0; i < thresholds.length; i++) {
					if (thresholds[i] > value) {
						return i - 1;
					}
				}

				return thresholds.length - 1;
			}

			int found = Arrays.binarySearch(thresholds, value);
			return found < 0 ? ~found - 1 : found;
		}

		@Override
		public void numbers(LookNumbers sofar, Consumer<LookNumbers> out) {
			fallback.numbers(sofar, out);

			for (int i = 0; i < thresholds.length; i++) {
				models.get(i).numbers(sofar.withFloat(index, thresholds[i] / scale), out);
			}
		}
	}

	private record ByFlag(int index, Node on, Node off) implements Node {
		@Override
		public String name(LookNumbers numbers) {
			return (index < numbers.flags().size() && numbers.flags().get(index) ? on : off).name(numbers);
		}

		@Override
		public void numbers(LookNumbers sofar, Consumer<LookNumbers> out) {
			off.numbers(sofar, out);
			on.numbers(sofar.withFlag(index, true), out);
		}
	}

	private record ByString(int index, Map<String, Node> cases, Node fallback) implements Node {
		@Override
		public String name(LookNumbers numbers) {
			return (index < numbers.strings().size() ? cases.getOrDefault(numbers.strings().get(index), fallback) : fallback).name(numbers);
		}

		@Override
		public void numbers(LookNumbers sofar, Consumer<LookNumbers> out) {
			fallback.numbers(sofar, out);
			cases.forEach((value, model) -> model.numbers(sofar.withString(index, value), out));
		}
	}

	private final Node root;

	private LookTree(Node root) {
		this.root = root;
	}

	/** 모르는 꼴이 섞여 있으면 그 자리만 이름이 없다. */
	static LookTree parse(JsonObject itemFile) {
		return new LookTree(node(itemFile.get("model")));
	}

	/** 이 번호를 가진 아이템의 모습 이름. 없으면 null. */
	String nameFor(LookNumbers numbers) {
		return root.name(numbers);
	}

	/** 이 파일로 낼 수 있는 모습마다, 그것을 고르는 번호. */
	Map<String, LookNumbers> looks() {
		Map<String, LookNumbers> looks = new LinkedHashMap<>();
		root.numbers(LookNumbers.NONE, numbers -> {
			String name = nameFor(numbers);

			if (name != null) {
				looks.putIfAbsent(name, numbers);
			}
		});
		return looks;
	}

	private static Node node(JsonElement json) {
		if (json == null || !json.isJsonObject()) {
			return NOTHING;
		}

		JsonObject model = json.getAsJsonObject();
		int index = model.has("index") ? (int) number(model.get("index"), -1) : 0;
		boolean numbered = "custom_model_data".equals(text(model.get("property"))) && index >= 0 && index <= MAX_INDEX;
		String type = text(model.get("type"));

		return switch (type == null ? "" : type) {
			case "model" -> new Leaf(text(model.get("model")));
			case "special" -> new Leaf(text(model.get("base")));
			case "composite" -> new Either(array(model.get("models")).stream().map(LookTree::node).toList());
			case "condition" -> {
				Node on = node(model.get("on_true"));
				Node off = node(model.get("on_false"));
				yield numbered ? new ByFlag(index, on, off) : new Either(List.of(off, on));
			}
			case "select" -> {
				Node fallback = node(model.get("fallback"));
				List<JsonObject> cases = array(model.get("cases"));

				if (!numbered) {
					yield either(fallback, cases);
				}

				Map<String, Node> models = new LinkedHashMap<>();

				for (JsonObject each : cases) {
					Node chosen = node(each.get("model"));
					texts(each.get("when")).forEach(value -> models.put(value, chosen));
				}

				yield new ByString(index, models, fallback);
			}
			case "range_dispatch" -> {
				Node fallback = node(model.get("fallback"));
				List<JsonObject> entries = array(model.get("entries"));

				if (!numbered) {
					yield either(fallback, entries);
				}

				entries.sort(Comparator.comparingDouble(entry -> number(entry.get("threshold"), 0)));
				float[] thresholds = new float[entries.size()];

				for (int i = 0; i < thresholds.length; i++) {
					thresholds[i] = (float) number(entries.get(i).get("threshold"), 0);
				}

				yield new ByFloat(index, (float) number(model.get("scale"), 1), thresholds, entries.stream().map(entry -> node(entry.get("model"))).toList(), fallback);
			}
			default -> NOTHING;
		};
	}

	private static Node either(Node fallback, List<JsonObject> others) {
		List<Node> children = new ArrayList<>();
		children.add(fallback);
		others.forEach(other -> children.add(node(other.get("model"))));
		return new Either(children);
	}

	/** 배열에 든 것 가운데 { } 모양인 것. 배열이 아니면 비어 있다. */
	private static List<JsonObject> array(JsonElement json) {
		List<JsonObject> objects = new ArrayList<>();

		if (json != null && json.isJsonArray()) {
			for (JsonElement element : json.getAsJsonArray()) {
				if (element.isJsonObject()) {
					objects.add(element.getAsJsonObject());
				}
			}
		}

		return objects;
	}

	/** 글 하나, 또는 배열에 든 글들. */
	private static List<String> texts(JsonElement json) {
		if (json != null && json.isJsonArray()) {
			return json.getAsJsonArray().asList().stream().filter(JsonElement::isJsonPrimitive).map(JsonElement::getAsString).toList();
		}

		return json != null && json.isJsonPrimitive() ? List.of(json.getAsString()) : List.of();
	}

	/** 앞의 "minecraft:" 를 뗀 글. 글이 아니면 null. */
	private static String text(JsonElement json) {
		if (json == null || !json.isJsonPrimitive() || !json.getAsJsonPrimitive().isString()) {
			return null;
		}

		String text = json.getAsString();
		return text.startsWith("minecraft:") ? text.substring("minecraft:".length()) : text;
	}

	private static double number(JsonElement json, double otherwise) {
		return json != null && json.isJsonPrimitive() && json.getAsJsonPrimitive().isNumber() ? json.getAsDouble() : otherwise;
	}
}
