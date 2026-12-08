package com.devvardhan.sawal

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class UiInventoryTest {

    private val composableRoutePattern = Regex("""composable<([A-Za-z0-9_]+)>""")

    @Test
    fun `every route registered in SawalNavHost is listed in docs ui-inventory md`() {
        val navHostFile = locateFile(
            "src/main/java/com/devvardhan/sawal/navigation/SawalNavHost.kt",
            "app/src/main/java/com/devvardhan/sawal/navigation/SawalNavHost.kt",
        )
        val inventoryFile = locateFile(
            "../docs/ui-inventory.md",
            "docs/ui-inventory.md",
        )

        val navHostContent = navHostFile.readText()
        val inventoryContent = inventoryFile.readText()

        val registeredRoutes = composableRoutePattern.findAll(navHostContent)
            .map { it.groupValues[1] }
            .toSet()

        assertTrue("Expected routes in SawalNavHost.kt", registeredRoutes.isNotEmpty())

        val missing = registeredRoutes.filterNot { route ->
            inventoryContent.contains("`$route`")
        }

        assertTrue(
            "Routes registered in SawalNavHost.kt missing from docs/ui-inventory.md:\n${missing.joinToString("\n")}",
            missing.isEmpty(),
        )
    }

    private fun locateFile(vararg candidates: String): File =
        candidates.map(::File).firstOrNull { it.isFile }
            ?: error("Could not locate file from ${File(".").absolutePath}: ${candidates.joinToString()}")
}
