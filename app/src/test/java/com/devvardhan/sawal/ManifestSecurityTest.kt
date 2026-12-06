package com.devvardhan.sawal

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class ManifestSecurityTest {

    private fun resolveAppFile(relativePath: String): File {
        val fromModule = File(relativePath)
        if (fromModule.exists()) return fromModule
        return File("app", relativePath)
    }

    @Test
    fun `release manifest does not allow cleartext traffic`() {
        val mainManifest = resolveAppFile("src/main/AndroidManifest.xml")
        assertTrue("Expected main AndroidManifest.xml to exist", mainManifest.exists())
        val mainText = mainManifest.readText()
        assertFalse(
            "Main manifest must not enable usesCleartextTraffic",
            mainText.contains("usesCleartextTraffic=\"true\""),
        )
        assertFalse(
            "Main manifest must not attach debug networkSecurityConfig",
            mainText.contains("networkSecurityConfig"),
        )

        val releaseManifest = resolveAppFile("src/release/AndroidManifest.xml")
        if (releaseManifest.exists()) {
            val releaseText = releaseManifest.readText()
            assertFalse(
                "Release manifest must not enable usesCleartextTraffic",
                releaseText.contains("usesCleartextTraffic=\"true\""),
            )
        }
    }

    @Test
    fun `debug network security config restricts cleartext only to emulator loopback hosts`() {
        val debugConfig = resolveAppFile("src/debug/res/xml/network_security_config.xml")
        assertTrue("Expected debug network_security_config.xml to exist", debugConfig.exists())

        val doc = DocumentBuilderFactory.newInstance()
            .newDocumentBuilder()
            .parse(debugConfig)

        val baseConfigs = doc.getElementsByTagName("base-config")
        assertTrue(baseConfigs.length == 1)
        val baseCleartext = baseConfigs.item(0).attributes
            .getNamedItem("cleartextTrafficPermitted")
            ?.nodeValue
        assertTrue("Base config must disallow cleartext", baseCleartext == "false")

        val domains = (0 until doc.getElementsByTagName("domain").length)
            .map { idx -> doc.getElementsByTagName("domain").item(idx).textContent.trim() }
            .toSet()
        assertTrue(domains == setOf("10.0.2.2", "localhost"))
    }
}
