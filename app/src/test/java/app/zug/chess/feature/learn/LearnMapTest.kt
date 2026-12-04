package app.zug.chess.feature.learn

import app.zug.chess.core.learn.Curriculum
import app.zug.chess.core.learn.LearnUnit
import app.zug.chess.core.learn.Lesson
import app.zug.chess.core.learn.LessonState
import app.zug.chess.core.learn.Stage
import app.zug.chess.core.learn.TextStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LearnMapTest {
    private fun unit(id: String, stage: Int, lessons: Int) = LearnUnit(
        id = id,
        stage = stage,
        title = id.uppercase(),
        lessons = List(lessons) { Lesson("$id-$it", "L$it", 3, listOf(TextStep("x"))) },
    )

    private val curriculum = Curriculum(
        listOf(
            Stage(0, "Zero", listOf(unit("a", 0, 2), unit("b", 0, 1))),
            Stage(1, "One", listOf(unit("c", 1, 2))),
            Stage(2, "Two", listOf(unit("d", 2, 1))),
        ),
    )

    private fun done(vararg ids: String) = ids.associateWith { LessonState.Done }

    @Test
    fun freshUserStartsAtFirstUnit() {
        val map = buildLearnMap(curriculum, emptyMap())
        assertEquals(listOf(NodeState.Current, NodeState.Locked, NodeState.Locked), map.map { it.state })
        val units = map.flatMap { it.units }
        assertEquals(listOf(NodeState.Current, NodeState.Locked, NodeState.Locked, NodeState.Locked), units.map { it.state })
        assertEquals("a-0", units[0].nextLessonId)
        assertEquals("A", units[1].finishFirst)
        assertNull(units[0].finishFirst)
        assertEquals(0, map[1].previousStage)
        assertEquals(1, map[2].previousStage)
    }

    @Test
    fun progressAdvancesCurrentUnitAndStage() {
        val map = buildLearnMap(curriculum, done("a-0", "a-1", "b-0", "c-0"))
        assertEquals(listOf(NodeState.Done, NodeState.Current, NodeState.Locked), map.map { it.state })
        val c = map[1].units[0]
        assertEquals(NodeState.Current, c.state)
        assertEquals(1, c.doneLessons)
        assertEquals("c-1", c.nextLessonId)
        assertEquals(0.5f, map[1].progress, 0.001f)
        assertEquals(1f, map[0].progress, 0.001f)
    }

    @Test
    fun unitsFinishedOutOfOrderStayDone() {
        val map = buildLearnMap(curriculum, done("b-0"))
        val units = map.flatMap { it.units }
        assertEquals(NodeState.Current, units[0].state)
        assertEquals(NodeState.Done, units[1].state)
    }

    @Test
    fun everythingDone() {
        val map = buildLearnMap(curriculum, done("a-0", "a-1", "b-0", "c-0", "c-1", "d-0"))
        assertEquals(listOf(NodeState.Done, NodeState.Done, NodeState.Done), map.map { it.state })
    }
}
