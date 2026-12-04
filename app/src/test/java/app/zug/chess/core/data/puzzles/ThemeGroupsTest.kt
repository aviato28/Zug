package app.zug.chess.core.data.puzzles

import org.junit.Assert.assertEquals
import org.junit.Test

class ThemeGroupsTest {
    private fun t(key: String, n: Int = 5) = ThemeCount(key, ThemeNames.nameOf(key), n)

    @Test
    fun groupsByKindInDisplayOrder() {
        val groups = ThemeGroups.group(
            listOf(t("fork"), t("mateIn2"), t("rookEndgame"), t("opening"), t("backRankMate"), t("crushing"), t("pin"), t("skewer", 0)),
        )
        assertEquals(
            listOf(ThemeGroupKind.Tactics, ThemeGroupKind.Mates, ThemeGroupKind.Endgames, ThemeGroupKind.Phases, ThemeGroupKind.Other),
            groups.map { it.kind },
        )
        assertEquals(listOf("fork", "pin"), groups[0].themes.map { it.key })
        assertEquals(listOf("mateIn2", "backRankMate"), groups[1].themes.map { it.key })
    }

    @Test
    fun emptyGroupsAreDropped() {
        assertEquals(listOf(ThemeGroupKind.Phases), ThemeGroups.group(listOf(t("middlegame"))).map { it.kind })
    }
}
