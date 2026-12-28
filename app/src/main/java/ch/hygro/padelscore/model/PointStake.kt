package ch.hygro.padelscore.model

/**
 * What the next point can decide for either team.
 *
 * Ordered from least to most important so the highest stake wins when both teams have one.
 */
enum class PointStake {
    NONE,
    GAME_POINT,
    SET_POINT,
    MATCH_POINT
}
