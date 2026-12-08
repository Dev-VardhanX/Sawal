package com.devvardhan.sawal

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ColorUsageTest {

    private val rawColorPattern = Regex("""Color\(\s*0x[0-9A-Fa-f]+\s*\)""")

    @Test
    fun `no raw Color hex literals appear outside core designsystem`() {
        val mainRoot = locateMainSourceRoot()
        val violations = mutableListOf<String>()

        mainRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filterNot { file ->
                file.absolutePath.replace('\\', '/').contains("/core/designsystem/")
            }
            .forEach { file ->
                file.readLines().forEachIndexed { idx, line ->
                    val trimmed = line.trim()
                    if (trimmed.startsWith("//") || trimmed.startsWith("*")) return@forEachIndexed
                    if (rawColorPattern.containsMatchIn(line)) {
                        violations.add("${file.relativeTo(mainRoot)}:${idx + 1}: $trimmed")
                    }
                }
            }

        assertTrue(
            "Found raw Color(0x...) literals outside core/designsystem:\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    private fun locateMainSourceRoot(): File {
        val candidates = listOf(
            File("src/main/java/com/devvardhan/sawal"),
            File("app/src/main/java/com/devvardhan/sawal"),
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: error("Could not locate main source root from ${File(".").absolutePath}")
    }
}
