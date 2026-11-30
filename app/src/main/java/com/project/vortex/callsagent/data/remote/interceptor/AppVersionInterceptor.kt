package com.project.vortex.callsagent.data.remote.interceptor

import okhttp3.Interceptor
import okhttp3.Response

/**
 * Stamps every outgoing request — `/auth/login` included — with the installed
 * app version, so the backend can tell which tablets run which build
 * (`Agent.lastAppVersionCode/Name`, read on `GET /clients/assigned`) and gate
 * features that need a minimum app version.
 *
 * The version is injected (not read from `BuildConfig` here) so the class
 * stays a plain, unit-testable OkHttp interceptor; `NetworkModule` supplies
 * the `BuildConfig` values.
 */
class AppVersionInterceptor(
    private val versionCode: Int,
    private val versionName: String,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response =
        chain.proceed(
            chain.request().newBuilder()
                // `header` (not `addHeader`): exactly one value per request,
                // even if the request is re-issued through the chain.
                .header(HEADER_VERSION_CODE, versionCode.toString())
                .header(HEADER_VERSION_NAME, versionName)
                .build(),
        )

    companion object {
        const val HEADER_VERSION_CODE = "X-App-Version-Code"
        const val HEADER_VERSION_NAME = "X-App-Version-Name"
    }
}
