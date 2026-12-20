package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.model.AlertHistoryItem
import com.example.model.EmergencyContact

@Entity(tableName = "emergency_contacts")
data class EmergencyContactEntity(
    @PrimaryKey val id: String,
    val name: String,
    val phone: String,
    val createdAtMillis: Long
) {
    fun toDomain(): EmergencyContact = EmergencyContact(
        id = id,
        name = name,
        phone = phone,
        createdAtMillis = createdAtMillis
    )

    companion object {
        fun fromDomain(contact: EmergencyContact): EmergencyContactEntity = EmergencyContactEntity(
            id = contact.id,
            name = contact.name,
            phone = contact.phone,
            createdAtMillis = contact.createdAtMillis
        )
    }
}

@Entity(tableName = "alert_history")
data class AlertHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestampMillis: Long,
    val isDryRun: Boolean,
    val simLabel: String,
    val totalRecipients: Int,
    val phase1SentCount: Int,
    val phase2SentCount: Int,
    val latitude: Double?,
    val longitude: Double?,
    val accuracyMeters: Float?,
    val summaryNote: String
) {
    fun toDomain(): AlertHistoryItem = AlertHistoryItem(
        id = id,
        timestampMillis = timestampMillis,
        isDryRun = isDryRun,
        simLabel = simLabel,
        totalRecipients = totalRecipients,
        phase1SentCount = phase1SentCount,
        phase2SentCount = phase2SentCount,
        latitude = latitude,
        longitude = longitude,
        accuracyMeters = accuracyMeters,
        summaryNote = summaryNote
    )
}
