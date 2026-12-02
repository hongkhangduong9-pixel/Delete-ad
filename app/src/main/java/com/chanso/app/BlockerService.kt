package com.chanso.app

import android.content.Context
import android.telecom.Call
import android.telecom.CallScreeningService

class BlockerService : CallScreeningService() {

    override fun onScreenCall(callDetails: Call.Details) {
        var number: String? = null
        var hit: String? = null
        var response = CallResponse.Builder().build() // mặc định: cho đổ chuông

        try {
            if (callDetails.callDirection == Call.Details.DIRECTION_INCOMING) {
                number = callDetails.handle?.schemeSpecificPart
                val on = getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ON, true)
                if (on && !number.isNullOrBlank()) {
                    hit = Db.get(this).match(number)
                }
            }
            if (hit != null) {
                response = CallResponse.Builder()
                    .setDisallowCall(true)
                    .setRejectCall(true)
                    .setSkipNotification(true)
                    .build()
            }
        } catch (e: Exception) {
            hit = null // lỗi thì cho qua, không chặn nhầm
        }

        respondToCall(callDetails, response)

        if (hit != null && number != null) {
            try { Db.get(this).addLog(number, hit) } catch (_: Exception) {}
        }
    }
}
