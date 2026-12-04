package app.zug.chess.core.learn

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** Validates every lesson file shipped in `src/main/assets/lessons` against the content contract. */
class LessonContentTest {
    private val root = File("src/main/assets/lessons")
    private val json = CurriculumRepository.json

    @Test
    fun allShippedLessonsAreValid() {
        if (!root.isDirectory) {
            println("WARNING: ${root.path} not found; nothing to validate yet")
            return
        }
        val errors = ArrayList<String>()
        val seenLessons = HashSet<String>()
        val seenUnits = HashSet<String>()

        val unitFiles = root.listFiles { f -> f.isDirectory && f.name.matches(Regex("s\\d+")) }.orEmpty()
            .sortedBy { it.name }
            .flatMap { dir -> dir.listFiles { f -> f.extension == "json" }.orEmpty().sortedBy { it.name } }
        for (file in unitFiles) {
            val unit = try {
                json.decodeFromString<LearnUnit>(file.readText())
            } catch (e: Exception) {
                errors += "${file.path}: unreadable: ${e.message}"
                continue
            }
            if (unit.id != file.nameWithoutExtension) errors += "${file.path}: unit id '${unit.id}' does not match file name"
            if ("s${unit.stage}" != file.parentFile.name) errors += "${file.path}: stage ${unit.stage} does not match folder"
            if (!seenUnits.add(unit.id)) errors += "${file.path}: duplicate unit id '${unit.id}'"
            errors += LessonValidator.validateUnit(unit, seenLessons)
        }

        val checkin = File(root, "checkin.json")
        if (checkin.isFile) {
            try {
                val file = json.decodeFromString<CheckinFile>(checkin.readText())
                file.questions.forEachIndexed { i, q ->
                    if (q.step !is MoveStep && q.step !is QuizStep) errors += "checkin question ${i + 1}: must be a move or quiz step"
                    errors += LessonValidator.validateStep(q.step, "checkin question ${i + 1} (${q.unit})")
                }
            } catch (e: Exception) {
                errors += "checkin.json: unreadable: ${e.message}"
            }
        }

        // Warning only, so the test passes before all content lands.
        val curriculum = File(root, "curriculum.json")
        if (curriculum.isFile) {
            val listed = json.decodeFromString<CurriculumFile>(curriculum.readText())
                .stages.flatMap { s -> s.units.map { s.stage to it } }
            listed.filter { (_, id) -> id !in seenUnits }
                .forEach { (stage, id) -> println("WARNING: unit '$id' (stage $stage) is in curriculum.json but has no file yet") }
            unitFiles.map { it.nameWithoutExtension }.filter { id -> listed.none { it.second == id } }
                .forEach { println("WARNING: unit file '$it' is not listed in curriculum.json") }
        } else {
            println("WARNING: curriculum.json not found")
        }

        assertTrue("Lesson content problems:\n" + errors.joinToString("\n"), errors.isEmpty())
    }
}
