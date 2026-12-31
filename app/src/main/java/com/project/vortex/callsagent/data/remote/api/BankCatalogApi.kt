package com.project.vortex.callsagent.data.remote.api

import com.project.vortex.callsagent.data.remote.dto.ApiEnvelope
import com.project.vortex.callsagent.data.remote.dto.BankCatalogResponse
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Header

interface BankCatalogApi {

    /**
     * The whole catalog. With the last `ETag` in [ifNoneMatch], an unchanged
     * catalog answers 304 with no body.
     */
    @GET("banks/catalog")
    suspend fun get(
        @Header("If-None-Match") ifNoneMatch: String?,
    ): Response<ApiEnvelope<BankCatalogResponse>>
}
