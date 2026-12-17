package com.onecast.app

import com.onecast.app.core.network.NetworkModule
import com.onecast.app.data.source.music.LrclibClient
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LrclibClientTest {
    private fun client(server: MockWebServer): LrclibClient = LrclibClient(
        OkHttpClient.Builder().addInterceptor { chain ->
            val original = chain.request()
            val url = original.url.newBuilder()
                .scheme("http").host(server.hostName).port(server.port).build()
            chain.proceed(original.newBuilder().url(url).build())
        }.build(),
    )

    @Test
    fun `direct lookup returns lyrics without searching`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""{"plainLyrics":"  words  "}"""))
            val result = client(server).fetchLyrics("Song (Live)", "Artist, Guest", 123)
            assertEquals("words", result?.plainText)
            val request = server.takeRequest()
            assertEquals("/api/get", request.requestUrl?.encodedPath)
            assertEquals("Song", request.requestUrl?.queryParameter("track_name"))
            assertEquals("Artist", request.requestUrl?.queryParameter("artist_name"))
            assertEquals("123", request.requestUrl?.queryParameter("duration"))
            assertEquals(NetworkModule.USER_AGENT, request.getHeader("User-Agent"))
            assertEquals(1, server.requestCount)
        }
    }

    @Test
    fun `search fallback prefers synced lyrics`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(404))
            server.enqueue(MockResponse().setBody("""[{"plainLyrics":"first"},{"syncedLyrics":"[00:01.00]second"}]"""))
            val result = client(server).fetchLyrics("Song", "Artist", 0)
            assertEquals("second", result?.syncedLines?.single()?.text)
            assertEquals("/api/get", server.takeRequest().requestUrl?.encodedPath)
            val search = server.takeRequest()
            assertEquals("/api/search", search.requestUrl?.encodedPath)
            assertEquals("Artist Song", search.requestUrl?.queryParameter("q"))
        }
    }

    @Test
    fun `invalid responses return no lyrics`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("not json"))
            server.enqueue(MockResponse().setBody("[]"))
            assertNull(client(server).fetchLyrics("Song", "Artist", 0))
            assertEquals(2, server.requestCount)
        }
    }
}
