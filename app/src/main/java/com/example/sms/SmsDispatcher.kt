package com.example.sms

import android.Manifest
import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import com.example.model.SmsFailureReason
import java.util.concurrent.atomic.AtomicInteger

interface EmergencySmsGateway {
    fun sendSms(
        sessionId: String,
        phase: Int,
        phoneNumber: String,
        message: String,
        subscriptionId: Int,
        onImmediateFailure: (errorCode: Int, reason: SmsFailureReason) -> Unit
    )
}

class RealCarrierSmsDispatcher(
    private val context: Context
) : EmergencySmsGateway {

    override fun sendSms(
        sessionId: String,
        phase: Int,
        phoneNumber: String,
        message: String,
        subscriptionId: Int,
        onImmediateFailure: (errorCode: Int, reason: SmsFailureReason) -> Unit
    ) {
        val hasSmsPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.SEND_SMS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasSmsPermission) {
            onImmediateFailure(-100, SmsFailureReason.PERMISSION_DENIED)
            return
        }

        runCatching {
            val smsManager = resolveSmsManager(subscriptionId)
            val parts = smsManager.divideMessage(message)
            if (parts.isNullOrEmpty()) {
                onImmediateFailure(-101, SmsFailureReason.UNKNOWN)
                return
            }

            val sentIntents = ArrayList<PendingIntent>(parts.size)
            for (index in parts.indices) {
                val intent = Intent(context, SmsSentReceiver::class.java).apply {
                    action = ACTION_SMS_SENT
                    putExtra(EXTRA_SESSION_ID, sessionId)
                    putExtra(EXTRA_PHASE, phase)
                    putExtra(EXTRA_PHONE, phoneNumber)
                    putExtra(EXTRA_PART_INDEX, index)
                    putExtra(EXTRA_TOTAL_PARTS, parts.size)
                    putExtra(EXTRA_SUB_ID, subscriptionId)
                }
                val requestCode = requestCodeCounter.incrementAndGet()
                val pendingIntent = PendingIntent.getBroadcast(
                    context,
                    requestCode,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                sentIntents.add(pendingIntent)
            }

            smsManager.sendMultipartTextMessage(
                phoneNumber,
                null,
                parts,
                sentIntents,
                null
            )
        }.onFailure { err ->
            val reason = if (err is SecurityException) {
                SmsFailureReason.PERMISSION_DENIED
            } else {
                SmsFailureReason.UNKNOWN
            }
            onImmediateFailure(-102, reason)
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveSmsManager(subscriptionId: Int): SmsManager {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val defaultManager = context.getSystemService(SmsManager::class.java)
            if (subscriptionId > 0) {
                defaultManager.createForSubscriptionId(subscriptionId)
            } else {
                defaultManager
            }
        } else {
            if (subscriptionId > 0) {
                SmsManager.getSmsManagerForSubscriptionId(subscriptionId)
            } else {
                SmsManager.getDefault()
            }
        }
    }

    companion object {
        const val ACTION_SMS_SENT = "com.example.ACTION_DHARURA_SMS_SENT"
        const val EXTRA_SESSION_ID = "extra_session_id"
        const val EXTRA_PHASE = "extra_phase"
        const val EXTRA_PHONE = "extra_phone"
        const val EXTRA_PART_INDEX = "extra_part_index"
        const val EXTRA_TOTAL_PARTS = "extra_total_parts"
        const val EXTRA_SUB_ID = "extra_sub_id"

        private val requestCodeCounter = AtomicInteger(1000)

        fun mapCarrierResultToFailure(resultCode: Int): SmsFailureReason? {
            return when (resultCode) {
                Activity.RESULT_OK -> null
                SmsManager.RESULT_ERROR_NO_SERVICE -> SmsFailureReason.NO_SERVICE
                SmsManager.RESULT_ERROR_RADIO_OFF -> SmsFailureReason.RADIO_OFF
                SmsManager.RESULT_ERROR_GENERIC_FAILURE,
                SmsManager.RESULT_ERROR_NULL_PDU,
                SmsManager.RESULT_ERROR_LIMIT_EXCEEDED,
                SmsManager.RESULT_ERROR_SHORT_CODE_NOT_ALLOWED -> SmsFailureReason.CARRIER_OR_BALANCE
                else -> SmsFailureReason.CARRIER_OR_BALANCE
            }
        }
    }
}
