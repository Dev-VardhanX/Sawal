package com.devvardhan.sawal

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DesignSystemUsageTest {

    private val forbiddenComponents = listOf(
        "Button",
        "OutlinedButton",
        "TextButton",
        "FloatingActionButton",
        "ExtendedFloatingActionButton",
        "TopAppBar",
        "AlertDialog",
        "OutlinedTextField",
        "Card",
        "ElevatedCard",
        "FilterChip",
        "NavigationBar",
        "TabRow",
        "PrimaryTabRow",
        "ModalBottomSheet",
        "Scaffold",
        "Switch",
        "Checkbox",
        "RadioButton",
        "DropdownMenu",
        "Slider",
    )

    private val forbiddenImportPattern = Regex(
        """^\s*import\s+androidx\.compose\.material3\.(${forbiddenComponents.joinToString("|")})\b""",
    )
    private val forbiddenCallPattern = Regex(
        """(?<![A-Za-z0-9_.])(${forbiddenComponents.joinToString("|")})\s*\(""",
    )

    @Test
    fun `no screen outside core designsystem uses raw Material3 components`() {
        val mainRoot = locateMainSourceRoot()
        val violations = mutableListOf<String>()

        mainRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filterNot { file ->
                val normalized = file.absolutePath.replace('\\', '/')
                normalized.contains("/core/designsystem/")
            }
            .forEach { file ->
                file.readLines().forEachIndexed { idx, line ->
                    val trimmed = line.trim()
                    if (trimmed.startsWith("//") || trimmed.startsWith("*")) return@forEachIndexed
                    if (forbiddenImportPattern.containsMatchIn(line) ||
                        forbiddenCallPattern.containsMatchIn(line)
                    ) {
                        violations.add("${file.relativeTo(mainRoot)}:${idx + 1}: $trimmed")
                    }
                }
            }

        assertTrue(
            "Found raw Material3 component usages outside core/designsystem:\n${violations.joinToString("\n")}",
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
