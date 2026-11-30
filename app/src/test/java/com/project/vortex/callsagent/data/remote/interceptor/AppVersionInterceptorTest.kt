package com.project.vortex.callsagent.data.remote.interceptor

import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [AppVersionInterceptor] must stamp the version headers on every request.
 * A terminal interceptor answers locally, so no socket is ever opened.
 */
class AppVersionInterceptorTest {

    /** Captures the request as the network would see it and short-circuits. */
    private class CapturingTerminal : Interceptor {
        val seen = mutableListOf<Request>()

        override fun intercept(chain: Interceptor.Chain): Response {
            seen += chain.request()
            return Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body("".toResponseBody())
                .build()
        }
    }

    private val terminal = CapturingTerminal()
    private val client = OkHttpClient.Builder()
        .addInterceptor(AppVersionInterceptor(versionCode = 12, versionName = "1.1.0"))
        .addInterceptor(terminal)
        .build()

    private fun execute(request: Request): Request {
        client.newCall(request).execute().close()
        return terminal.seen.last()
    }

    @Test
    fun `adds both version headers`() {
        val sent = execute(Request.Builder().url("http://localhost/api/clients/assigned").build())

        assertEquals("12", sent.header(AppVersionInterceptor.HEADER_VERSION_CODE))
        assertEquals("1.1.0", sent.header(AppVersionInterceptor.HEADER_VERSION_NAME))
    }

    @Test
    fun `header names match the backend contract`() {
        assertEquals("X-App-Version-Code", AppVersionInterceptor.HEADER_VERSION_CODE)
        assertEquals("X-App-Version-Name", AppVersionInterceptor.HEADER_VERSION_NAME)
    }

    @Test
    fun `login requests are stamped too`() {
        val sent = execute(Request.Builder().url("http://localhost/api/auth/login").build())

        assertEquals("12", sent.header(AppVersionInterceptor.HEADER_VERSION_CODE))
    }

    @Test
    fun `keeps the other headers and the url untouched`() {
        val sent = execute(
            Request.Builder()
                .url("http://localhost/api/sync/interactions?x=1")
                .header("Authorization", "Bearer token")
                .build(),
        )

        assertEquals("Bearer token", sent.header("Authorization"))
        assertEquals("http://localhost/api/sync/interactions?x=1", sent.url.toString())
    }

    @Test
    fun `never sends a duplicated header value`() {
        val sent = execute(
            Request.Builder()
                .url("http://localhost/api/clients/assigned")
                .header(AppVersionInterceptor.HEADER_VERSION_CODE, "stale")
                .build(),
        )

        assertEquals(listOf("12"), sent.headers(AppVersionInterceptor.HEADER_VERSION_CODE))
    }
}
