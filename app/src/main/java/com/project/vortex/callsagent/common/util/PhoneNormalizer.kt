package com.project.vortex.callsagent.common.util

/**
 * Port of the backend's `normalizePhone()` (calls-core
 * `common/utils/normalize-phone.ts`): digits only, and Panama's `507` in
 * front of an 8-digit local number. The app only receives `phone`, not
 * `phoneNormalized`, and WhatsApp (`wa.me`) needs the international form.
 *
 *   "+507 6680-1776"  -> "50766801776"
 *   "6680-1776"       -> "50766801776"
 *   "1-415-555-0100"  -> "14155550100"
 */
object PhoneNormalizer {

    private const val PANAMA_COUNTRY_CODE = "507"
    private const val PANAMA_LOCAL_LENGTH = 8

    fun normalize(phone: String): String {
        val digits = phone.filter(Char::isDigit)
        return if (digits.length == PANAMA_LOCAL_LENGTH) "$PANAMA_COUNTRY_CODE$digits" else digits
    }
}
