package com.example.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.DharuraApplication

class SmsSentReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != RealCarrierSmsDispatcher.ACTION_SMS_SENT) return

        val sessionId = intent.getStringExtra(RealCarrierSmsDispatcher.EXTRA_SESSION_ID) ?: return
        val phase = intent.getIntExtra(RealCarrierSmsDispatcher.EXTRA_PHASE, 1)
        val phone = intent.getStringExtra(RealCarrierSmsDispatcher.EXTRA_PHONE) ?: return
        val partIndex = intent.getIntExtra(RealCarrierSmsDispatcher.EXTRA_PART_INDEX, 0)
        val totalParts = intent.getIntExtra(RealCarrierSmsDispatcher.EXTRA_TOTAL_PARTS, 1)

        val app = context.applicationContext as? DharuraApplication ?: return
        app.dispatchCoordinator.onCarrierSmsPartResult(
            sessionId = sessionId,
            phase = phase,
            phone = phone,
            partIndex = partIndex,
            totalParts = totalParts,
            resultCode = resultCode
        )
    }
}
