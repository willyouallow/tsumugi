package org.tsumugi.core.sync

import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebDavSyncClientTest {

    private val cfg = WebDavSyncClient.WebDavConfig(
        endpointUrl = "https://dav.example.com/Tsumugi/",
        username = "alice",
        password = "secret",
    )

    private fun clientWith(handler: (okhttp3.Request) -> Response): WebDavSyncClient {
        val ok = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain -> handler(chain.request()) })
            .build()
        return WebDavSyncClient(ok)
    }

    private fun response(
        req: okhttp3.Request,
        code: Int,
        body: String = "",
        etag: String? = null,
    ): Response = Response.Builder()
        .request(req)
        .protocol(Protocol.HTTP_1_1)
        .code(code)
        .message("HTTP $code")
        .apply { if (etag != null) header("ETag", etag) }
        .body(body.toResponseBody("application/json".toMediaType()))
        .build()

    @Test
    fun `buildFileUrl normalizes folder and direct json paths`() {
        val c = WebDavSyncClient()
        assertEquals("https://dav.example.com/Tsumugi/tsumugi_sync_v2.json", c.buildFileUrl("https://dav.example.com/Tsumugi/"))
        assertEquals("https://dav.example.com/Tsumugi/custom.json", c.buildFileUrl("https://dav.example.com/Tsumugi/custom.json"))
    }

    @Test
    fun `downloadRemoteSnapshotWithEtag returns json and ETag on 200 and null on 404`() = runTest {
        val client200 = clientWith { req ->
            assertEquals("GET", req.method)
            assertTrue(req.header("Authorization")!!.startsWith("Basic "))
            response(req, 200, """{"formatVersion":8}""", etag = "\"abc-123\"")
        }
        val snap = client200.downloadRemoteSnapshotWithEtag(cfg).getOrThrow()
        assertEquals("""{"formatVersion":8}""", snap.json)
        assertEquals("\"abc-123\"", snap.etag)

        val client404 = clientWith { req -> response(req, 404) }
        val missing = client404.downloadRemoteSnapshotWithEtag(cfg).getOrThrow()
        assertNull(missing.json)
        assertNull(missing.etag)
    }

    @Test
    fun `uploadSnapshotChecked sends If-Match on updates and If-None-Match wildcard on initial upload`() = runTest {
        var capturedIfMatch: String? = null
        val conflictClient = clientWith { req ->
            capturedIfMatch = req.header("If-Match")
            response(req, 412)
        }
        val outcome = conflictClient.uploadSnapshotChecked(cfg, """{}""", expectedEtag = "\"etag-v1\"")
        assertEquals("\"etag-v1\"", capturedIfMatch)
        assertTrue(outcome is WebDavSyncClient.UploadOutcome.PreconditionFailed)

        var capturedIfNoneMatch: String? = null
        val initialClient = clientWith { req ->
            capturedIfNoneMatch = req.header("If-None-Match")
            assertNull(req.header("If-Match"))
            response(req, 201, etag = "\"etag-initial\"")
        }
        val initOutcome = initialClient.uploadSnapshotChecked(cfg, """{}""", expectedEtag = null)
        assertEquals("*", capturedIfNoneMatch)
        assertTrue(initOutcome is WebDavSyncClient.UploadOutcome.Success)
    }

    @Test
    fun `builtInOfflineNews ships 6 valid unique offline Easy Japanese articles`() {
        val articles = NhkEasyNewsClient().builtInOfflineNews()
        assertEquals(6, articles.size)
        assertEquals(6, articles.map { it.id }.toSet().size)
        assertTrue(articles.all { it.titleJp.isNotBlank() && it.content.length >= 120 })
    }

    @Test
    fun `downloadRemoteSnapshotWithEtag rejects payloads exceeding MAX_SNAPSHOT_BYTES`() = runTest {
        val hugeBody = object : okhttp3.ResponseBody() {
            override fun contentType() = "application/json".toMediaType()
            override fun contentLength() = WebDavSyncClient.MAX_SNAPSHOT_BYTES + 1L
            override fun source() = okio.Buffer()
        }
        val client = clientWith { req ->
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(hugeBody)
                .build()
        }
        val res = client.downloadRemoteSnapshotWithEtag(cfg)
        assertTrue(res.isFailure)
    }

    @Test
    fun `WebDavConfig toString masks password secret`() {
        val rendered = cfg.toString()
        assertTrue(rendered.contains("password=***"))
        assertTrue(!rendered.contains("secret"))
    }
}
