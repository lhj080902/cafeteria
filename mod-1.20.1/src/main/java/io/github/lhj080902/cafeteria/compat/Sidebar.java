package io.github.lhj080902.cafeteria.compat;

import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Score;
import net.minecraft.world.scores.Scoreboard;

import java.util.Collection;
import java.util.List;

/** 스코어보드 사이드바의 내용 (1.20.1). 판마다 점수 목록을 읽고 거르는 방법이 다르다. */
public final class Sidebar {
	/** 바닐라가 한 번에 보여 주는 줄 수. */
	private static final int MAX_LINES = 15;

	private Sidebar() {
	}

	/**
	 * 바닐라(Gui.displayScoreboardSidebar)가 사이드바에 그리는 내용의 {너비, 줄 수}.
	 * 숨기지 않은 점수 중 15개까지를 보여 주고, 너비는 제목과 "이름: 점수" 중 가장 긴 것을 따른다.
	 * 1.20.1 은 점수가 낮은 것부터 정렬된 목록에서 이름이 #으로 시작하는 것을 숨기고, 15개를 넘으면 걸러 내기 전의 개수로 앞(낮은 점수)에서 건너뛴다
	 * (그래서 숨긴 것이 있으면 15개보다 적게 보인다). 점수는 언제나 숫자 그대로 적는다. 바닐라가 그리는 그대로 따른다.
	 */
	public static int[] content(Font font, Objective objective) {
		Scoreboard scoreboard = objective.getScoreboard();
		Collection<Score> all = scoreboard.getPlayerScores(objective);
		List<Score> entries = all.stream().filter(score -> score.getOwner() != null && !score.getOwner().startsWith("#")).toList();

		if (entries.size() > MAX_LINES) {
			entries = entries.subList(Math.min(entries.size(), all.size() - MAX_LINES), entries.size());
		}

		int width = font.width(objective.getDisplayName());
		int separator = font.width(": ");

		for (Score score : entries) {
			Component name = PlayerTeam.formatNameForTeam(scoreboard.getPlayersTeam(score.getOwner()), Component.literal(score.getOwner()));
			width = Math.max(width, font.width(name) + separator + font.width(Integer.toString(score.getScore())));
		}

		return new int[] {width, entries.size()};
	}
}
