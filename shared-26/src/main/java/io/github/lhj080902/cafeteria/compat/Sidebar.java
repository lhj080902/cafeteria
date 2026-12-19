package io.github.lhj080902.cafeteria.compat;

import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.numbers.NumberFormat;
import net.minecraft.network.chat.numbers.StyledFormat;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

import java.util.Comparator;
import java.util.List;

/** 스코어보드 사이드바의 내용 (26.3, 26.4). 판마다 점수 목록을 읽고 거르는 방법이 다르다. */
public final class Sidebar {
	/** 바닐라가 한 번에 보여 주는 줄 수. */
	private static final int MAX_LINES = 15;
	/** 바닐라(Hud.SCORE_DISPLAY_ORDER)와 같은 순서: 점수가 높은 것부터, 같으면 이름순. */
	private static final Comparator<PlayerScoreEntry> ORDER = Comparator.comparing(PlayerScoreEntry::value).reversed()
		.thenComparing(PlayerScoreEntry::owner, String.CASE_INSENSITIVE_ORDER);

	private Sidebar() {
	}

	/**
	 * 바닐라(Hud.displayScoreboardSidebar)가 사이드바에 그리는 내용의 {너비, 줄 수}.
	 * 숨기지 않은 점수 중 15개까지를 보여 주고, 너비는 제목과 "이름: 점수" 중 가장 긴 것을 따른다.
	 */
	public static int[] content(Font font, Objective objective) {
		Scoreboard scoreboard = objective.getScoreboard();
		NumberFormat format = objective.numberFormatOrDefault(StyledFormat.SIDEBAR_DEFAULT);
		List<PlayerScoreEntry> entries = scoreboard.listPlayerScores(objective).stream()
			.filter(entry -> !entry.isHidden()).sorted(ORDER).limit(MAX_LINES).toList();
		int width = font.width(objective.getDisplayName());
		int separator = font.width(": ");

		for (PlayerScoreEntry entry : entries) {
			Component name = PlayerTeam.formatNameForTeam(scoreboard.getPlayersTeam(entry.owner()), entry.ownerName());
			int scoreWidth = font.width(entry.formatValue(format));
			width = Math.max(width, font.width(name) + (scoreWidth > 0 ? separator + scoreWidth : 0));
		}

		return new int[] {width, entries.size()};
	}
}
