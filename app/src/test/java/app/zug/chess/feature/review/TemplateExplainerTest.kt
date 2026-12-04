package app.zug.chess.feature.review

import app.zug.chess.core.chess.PieceType
import app.zug.chess.core.engine.Score
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TemplateExplainerTest {
    private fun input(
        played: Score? = Score.Cp(-300),
        best: Score? = Score.Cp(50),
        reply: ReplyFacts? = null,
        bestSan: String? = "Bd3",
    ) = ExplainInput("Nxe5", bestSan, best, played, reply)

    @Test
    fun hangsThePiece() {
        val text = TemplateExplainer.explain(input(reply = ReplyFacts(HungPiece(PieceType.Knight, "e5"), 3)))
        assertEquals("Nxe5 hangs the knight on e5. Better was Bd3.", text)
    }

    @Test
    fun missedMate() {
        val text = TemplateExplainer.explain(input(best = Score.Mate(2), bestSan = "Qh7#"))
        assertEquals("Missed mate in 2. Qh7# would have won.", text)
    }

    @Test
    fun missedMateIsNotReportedWhenMateIsStillThere() {
        val text = TemplateExplainer.explain(input(best = Score.Mate(2), played = Score.Mate(3)))
        assertEquals("Better was Bd3 (#2).", text)
    }

    @Test
    fun allowsMate() {
        val text = TemplateExplainer.explain(input(played = Score.Mate(-3)))
        assertEquals("Nxe5 allows mate in 3. Better was Bd3.", text)
    }

    @Test
    fun losesMaterial() {
        assertEquals(
            "Nxe5 loses 2 points of material. Better was Bd3.",
            TemplateExplainer.explain(input(reply = ReplyFacts(null, 2))),
        )
        assertEquals(
            "Nxe5 loses 1 point of material. Better was Bd3.",
            TemplateExplainer.explain(input(reply = ReplyFacts(null, 1))),
        )
    }

    @Test
    fun genericFallback() {
        assertEquals("Better was Bd3 (+0.5).", TemplateExplainer.explain(input()))
        assertEquals("Nxe5 was not the best move.", TemplateExplainer.explain(input(bestSan = null)))
    }

    @Test
    fun mateOutranksMaterial() {
        val text = TemplateExplainer.explain(
            input(played = Score.Mate(-1), reply = ReplyFacts(HungPiece(PieceType.Queen, "d1"), 9)),
        )
        assertEquals("Nxe5 allows mate in 1. Better was Bd3.", text)
    }

    @Test
    fun scoreFormatting() {
        assertEquals("+0.8", TemplateExplainer.formatScore(Score.Cp(80)))
        assertEquals("-1.5", TemplateExplainer.formatScore(Score.Cp(-150)))
        assertEquals("#3", TemplateExplainer.formatScore(Score.Mate(3)))
        assertEquals("#-2", TemplateExplainer.formatScore(Score.Mate(-2)))
    }

    // Facts from real positions.

    @Test
    fun replyFactsReportKnightLostToPawn() {
        // White knight lands on c4 where the d5 pawn takes it.
        val facts = ReplyFactsCalculator.compute(
            "4k3/8/8/3p4/8/2N5/8/4K3 w - - 0 1",
            "c3e4",
            listOf("d5e4"),
        )!!
        assertEquals(HungPiece(PieceType.Knight, "e4"), facts.hung)
        assertEquals(3, facts.materialLoss)
    }

    @Test
    fun fairTradeIsNotHanging() {
        // Rxa8+ Kxa8: rook for rook.
        val facts = ReplyFactsCalculator.compute(
            "rk6/8/8/8/8/8/8/R3K3 w - - 0 1",
            "a1a8",
            listOf("b8a8"),
        )!!
        assertNull(facts.hung)
        assertEquals(0, facts.materialLoss)
    }
}
