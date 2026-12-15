package com.thirai.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class Slot(val hour: Int, val minute: Int) { MORNING(8, 0), AFTERNOON(13, 30), NIGHT(20, 30) }
enum class Meal { BEFORE_FOOD, AFTER_FOOD }
enum class Freq { DAILY, WEEKLY }

/** Sticker stamped beside every tablet. Colour AND shape differ, so it survives colour blindness. */
enum class Badge(val argb: Int, val en: String, val ta: String) {
    BLUE_CIRCLE(0xFF1D5FD1.toInt(), "Blue circle", "நீல வட்டம்"),
    YELLOW_TRIANGLE(0xFFF5B800.toInt(), "Yellow triangle", "மஞ்சள் முக்கோணம்"),
    RED_SQUARE(0xFFD92B1E.toInt(), "Red square", "சிவப்பு சதுரம்"),
    EMERALD_DIAMOND(0xFF0E9F5B.toInt(), "Green diamond", "பச்சை வைரம்"),
    VIOLET_HEXAGON(0xFF7B2FBE.toInt(), "Violet hexagon", "ஊதா அறுகோணம்")
}

enum class TeachBack { NOT_DONE, PASSED, VOICE_LED }
enum class LogStatus { PENDING, TAKEN, MISSED }
enum class Issue { MISSED_TWICE, TEACH_BACK, SOS, REFILL_GUARD, ATE_FIRST, REFILL_DUE, FEELING_UNWELL }
enum class Actor { AI, PHARMACIST, PATIENT, SYSTEM, GUARDIAN }
enum class Role { PHARMACIST, GUARDIAN }

/** A person who signs in. The patient never does. Only the salted PBKDF2 hash of the PIN is kept. */
@Entity(tableName = "account", indices = [Index("patientId"), Index(value = ["username"], unique = true)])
data class Account(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val role: Role,
    val name: String,
    val phone: String = "",
    val pinHash: String,
    val pinSalt: String,
    /** Set for guardians: the one patient they look after. */
    val patientId: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    /** What the person types to sign in: lowercase, unique on this phone. */
    @ColumnInfo(defaultValue = "") val username: String = "",
    /** Pharmacists only: the pharmacy and its area, shown on every plan they issue. */
    @ColumnInfo(defaultValue = "") val pharmacy: String = "",
    @ColumnInfo(defaultValue = "") val area: String = ""
)

@Entity(tableName = "patient")
data class Patient(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val totem: Int,
    val familyPhone: String = "",
    val isDemo: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    /** Language code from assets/lang for every sentence this patient hears. */
    @ColumnInfo(defaultValue = "ta") val language: String = "ta"
)

@Entity(tableName = "dose", indices = [Index("patientId")])
data class Dose(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val patientId: Long,
    val rxText: String,
    val drugId: String,
    val drugName: String,
    /** Salts joined by "+", already normalised by the catalogue. */
    val genericSalt: String,
    val doseCount: Float,
    val slot: Slot,
    val meal: Meal,
    val freq: Freq,
    /** java.time.DayOfWeek value, 1 = Monday … 7 = Sunday. Used only when WEEKLY. */
    val weekday: Int,
    val durationDays: Int,
    val badge: Badge,
    val pillPhoto: String,
    val strip: String,
    val voiceClip: String,
    val lookSignature: String,
    val teachBack: TeachBack,
    val mirrorEngine: String,
    val mirrorReport: String,
    val startAt: Long,
    val active: Boolean = true,
    /** Optional short recording by the pharmacist, played after the fixed sentence. Empty when there is none. */
    @ColumnInfo(defaultValue = "") val voiceNote: String = "",
    /** Account id of the pharmacist who sent this plan; 0 for plans sent before accounts had usernames. */
    @ColumnInfo(defaultValue = "0") val issuedBy: Long = 0
)

@Entity(tableName = "dose_log", indices = [Index(value = ["doseId", "scheduledAt"], unique = true), Index("patientId")])
data class DoseLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val doseId: Long,
    val patientId: Long,
    val scheduledAt: Long,
    val status: LogStatus,
    val updatedAt: Long = System.currentTimeMillis(),
    val simulated: Boolean = false
)

@Entity(tableName = "attention", indices = [Index("patientId")])
data class Attention(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val patientId: Long,
    val patientName: String,
    val issue: Issue,
    val detail: String,
    val createdAt: Long = System.currentTimeMillis(),
    val resolvedAt: Long? = null,
    val simulated: Boolean = false
)

@Entity(tableName = "audit")
data class Audit(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val at: Long = System.currentTimeMillis(),
    val actor: Actor,
    val action: String,
    val json: String
)
