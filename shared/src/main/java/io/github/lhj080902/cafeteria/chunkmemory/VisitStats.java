package io.github.lhj080902.cafeteria.chunkmemory;

/**
 * 월드 하나에 들어가 있는 동안의 숫자들.
 *
 * @param world     저장소가 알아본 월드 (w1 …). 모르면 null
 * @param received  서버가 보낸 청크
 * @param late      그 가운데 늦게 온 것
 * @param filled    저장본으로 채운 것
 * @param filledNow 지금 저장본으로 채워져 있는 것
 * @param dropped   서버가 보냈는데 게임이 시야 밖이라며 버린 것
 * @param revived   그 가운데 되살린 것
 */
public record VisitStats(String world, int received, int late, int filled, int filledNow, int dropped, int revived) {
}
