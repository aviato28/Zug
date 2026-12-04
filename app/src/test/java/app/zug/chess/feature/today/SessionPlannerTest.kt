package app.zug.chess.feature.today

import app.zug.chess.feature.today.session.PlannedLesson
import app.zug.chess.feature.today.session.SessionBlock
import app.zug.chess.feature.today.session.SessionPlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionPlannerTest {
    private val forks = PlannedLesson("forks-knight", "The knight fork", "Forks", listOf("fork"))
    private val opening = PlannedLesson("open-1", "Centre", "Opening principles", emptyList())

    @Test fun fullSessionHasThreeBlocks() {
        val plan = SessionPlanner.build(quick = false, dueCount = 25, next = forks)
        assertEquals(
            listOf(
                SessionBlock.Review(10),
                SessionBlock.Lesson("forks-knight", "The knight fork", "Forks"),
                SessionBlock.Drill(12, listOf("fork")),
            ),
            plan.blocks,
        )
    }

    @Test fun quickCapsReviewAtFourSkipsLessonAndDrillsSix() {
        val plan = SessionPlanner.build(quick = true, dueCount = 25, next = forks)
        assertEquals(listOf(SessionBlock.Review(4), SessionBlock.Drill(6, listOf("fork"))), plan.blocks)
    }

    @Test fun emptyReviewIsSkipped() {
        val plan = SessionPlanner.build(quick = false, dueCount = 0, next = forks)
        assertTrue(plan.blocks.none { it is SessionBlock.Review })
        assertEquals(2, plan.blocks.size)
    }

    @Test fun smallDueCountIsKept() {
        assertEquals(SessionBlock.Review(3), SessionPlanner.build(false, 3, forks).blocks.first())
    }

    @Test fun unitWithoutThemesDrillsRatedPuzzles() {
        val drill = SessionPlanner.build(false, 0, opening).blocks.last() as SessionBlock.Drill
        assertTrue(drill.themes.isEmpty())
    }

    @Test fun finishedCurriculumHasNoLessonButStillDrills() {
        val plan = SessionPlanner.build(false, 2, next = null)
        assertEquals(listOf(SessionBlock.Review(2), SessionBlock.Drill(12, emptyList())), plan.blocks)
    }

    @Test fun noPuzzlePackDropsDrill() {
        val plan = SessionPlanner.build(false, 0, forks, puzzlesAvailable = false)
        assertEquals(1, plan.blocks.size)
        assertTrue(plan.blocks.single() is SessionBlock.Lesson)
    }
}
