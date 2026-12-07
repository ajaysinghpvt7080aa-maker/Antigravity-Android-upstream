package dev.agentic.core.network.hub

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudEngineConfigTest {

    @Test
    fun `fromCloudUrl parses HTTPS Codespace URL without explicit port`() {
        val cfg = DesktopHubConfig.fromCloudUrl(
            rawUrl = "https://cloud-studio-5vr6974x-57734.app.github.dev/",
            csrfToken = "secret-token"
        )
        assertEquals("cloud-studio-5vr6974x-57734.app.github.dev", cfg.host)
        assertEquals(443, cfg.port)
        assertTrue(cfg.useTls)
        assertEquals("https://cloud-studio-5vr6974x-57734.app.github.dev", cfg.baseUrl)
    }

    @Test
    fun `fromCloudUrl parses HTTP URL with explicit port`() {
        val cfg = DesktopHubConfig.fromCloudUrl(
            rawUrl = "http://10.0.2.2:57734",
            csrfToken = "secret-token"
        )
        assertEquals("10.0.2.2", cfg.host)
        assertEquals(57734, cfg.port)
        assertFalse(cfg.useTls)
        assertEquals("http://10.0.2.2:57734", cfg.baseUrl)
    }

    @Test
    fun `BackendMode includes CLOUD_ENGINE`() {
        val modes = BackendMode.entries
        assertTrue(modes.contains(BackendMode.CLOUD_ENGINE))
    }
}
