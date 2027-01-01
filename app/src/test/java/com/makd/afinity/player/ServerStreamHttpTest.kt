package com.makd.afinity.player

import android.app.Application
import androidx.core.net.toUri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import com.makd.afinity.BuildConfig
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@UnstableApi
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class ServerStreamHttpTest {

    @Test
    fun userAgentUsesJellyfinBranding() {
        assertEquals(
            "Jellyfin/${BuildConfig.VERSION_NAME} (Android; ExoPlayer)",
            ServerStreamHttp.USER_AGENT,
        )
    }

    @Test
    fun coversMatchesHostAndDisallowsHttpsDowngrade() {
        val httpAuth =
            ServerStreamAuth(
                authorization = "MediaBrowser Token=\"abc\"",
                serverUrls = listOf("http://lan.local:8096"),
            )
        assertTrue(httpAuth.covers("http://lan.local:8096/Videos/1/stream".toHttpUrl()))
        assertTrue(httpAuth.covers("https://lan.local/Videos/1/stream".toHttpUrl()))
        assertFalse(httpAuth.covers("http://sub.lan.local:8096/Videos/1/stream".toHttpUrl()))
        assertFalse(httpAuth.covers("http://lan.local.evil.test/Videos/1/stream".toHttpUrl()))

        val httpsAuth =
            ServerStreamAuth(
                authorization = "MediaBrowser Token=\"abc\"",
                serverUrls = listOf("https://media.example.com"),
            )
        assertTrue(httpsAuth.covers("https://media.example.com/Audio/1/stream".toHttpUrl()))
        assertFalse(httpsAuth.covers("http://media.example.com/Audio/1/stream".toHttpUrl()))
    }

    @Test
    fun coversMatchesAnyConfiguredServerAndIgnoresInvalidUrls() {
        val auth =
            ServerStreamAuth(
                authorization = "MediaBrowser Token=\"abc\"",
                serverUrls =
                    listOf(
                        "",
                        "not a url",
                        "http://lan.local:8096",
                        "https://remote.example.com",
                    ),
            )
        assertTrue(auth.covers("http://lan.local:8096/stream".toHttpUrl()))
        assertTrue(auth.covers("https://remote.example.com/stream".toHttpUrl()))
        assertFalse(auth.covers("https://other.example.com/stream".toHttpUrl()))
    }

    @Test
    fun dataSourceScopesAuthorizationAndDropsItAcrossHostRedirect() {
        val primaryAuths = CopyOnWriteArrayList<String?>()
        val primaryUserAgents = CopyOnWriteArrayList<String?>()
        val otherAuths = CopyOnWriteArrayList<String?>()

        val primaryServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val otherServer = HttpServer.create(InetSocketAddress(0), 0)
        try {
            val primaryPort = primaryServer.address.port
            val otherPort = otherServer.address.port
            val otherUrl = "http://localhost:$otherPort/target"

            primaryServer.createContext("/ok") { exchange ->
                primaryAuths.add(exchange.requestHeaders.getFirst("Authorization"))
                primaryUserAgents.add(exchange.requestHeaders.getFirst("User-Agent"))
                val body = "ok".toByteArray()
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
            primaryServer.createContext("/redirect") { exchange ->
                primaryAuths.add(exchange.requestHeaders.getFirst("Authorization"))
                primaryUserAgents.add(exchange.requestHeaders.getFirst("User-Agent"))
                exchange.responseHeaders.add("Location", otherUrl)
                exchange.sendResponseHeaders(302, -1)
                exchange.close()
            }
            otherServer.createContext("/target") { exchange ->
                otherAuths.add(exchange.requestHeaders.getFirst("Authorization"))
                val body = "redirected".toByteArray()
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }

            primaryServer.start()
            otherServer.start()

            val expectedAuth = "MediaBrowser Token=\"secret\""
            val auth =
                ServerStreamAuth(
                    authorization = expectedAuth,
                    serverUrls = listOf("http://127.0.0.1:$primaryPort"),
                )
            val dataSource =
                ServerStreamHttp.dataSourceFactory(timeoutMs = 5_000L) { auth }.createDataSource()

            readAll(dataSource, "http://127.0.0.1:$primaryPort/ok")
            readAll(dataSource, otherUrl)
            readAll(dataSource, "http://127.0.0.1:$primaryPort/redirect")

            assertEquals(listOf(expectedAuth, expectedAuth), primaryAuths)
            assertEquals(
                listOf(ServerStreamHttp.USER_AGENT, ServerStreamHttp.USER_AGENT),
                primaryUserAgents,
            )
            assertEquals(2, otherAuths.size)
            otherAuths.forEach { assertNull(it) }
        } finally {
            primaryServer.stop(0)
            otherServer.stop(0)
        }
    }

    private fun readAll(dataSource: androidx.media3.datasource.DataSource, url: String) {
        dataSource.open(DataSpec(url.toUri()))
        try {
            val buffer = ByteArray(64)
            while (dataSource.read(buffer, 0, buffer.size) != -1) {
                // Drain response body so connections close cleanly.
            }
        } finally {
            dataSource.close()
        }
    }
}
