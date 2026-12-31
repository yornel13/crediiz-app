package com.project.vortex.callsagent.data.error

import com.project.vortex.callsagent.common.telemetry.TelemetryLogger
import com.project.vortex.callsagent.domain.error.AppointmentError
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class AppointmentErrorMapperTest {

    private val mapper = ErrorMapper(
        Moshi.Builder().add(KotlinJsonAdapterFactory()).build(),
        TelemetryLogger(),
    )

    private fun problem(status: Int, code: String, reason: String? = null): HttpException {
        val reasonField = reason?.let { ""","reason":"$it"""" } ?: ""
        val body = """{"code":"$code","title":"x","status":$status,"detail":"x","instance":"/api/appointments"$reasonField}"""
        return HttpException(Response.error<Any>(status, body.toResponseBody("application/problem+json".toMediaType())))
    }

    @Test
    fun `a rule the schedule broke keeps its reason`() {
        assertEquals(
            AppointmentError.Rejected("TOO_FAR_AHEAD"),
            mapper.toAppointmentError(problem(400, "APPOINTMENT_OUTSIDE_HOURS", "TOO_FAR_AHEAD")),
        )
    }

    @Test
    fun `a shape the server refused shows the generic rejection`() {
        assertEquals(AppointmentError.Rejected(null), mapper.toAppointmentError(problem(400, "VALIDATION_FAILED")))
    }

    @Test
    fun `a bank that is gone asks for a catalog refresh`() {
        assertEquals(AppointmentError.BankUnavailable, mapper.toAppointmentError(problem(404, "BANK_NOT_FOUND")))
    }
}
