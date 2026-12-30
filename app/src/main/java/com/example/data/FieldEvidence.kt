package com.example.data

import org.json.JSONObject

/** Small, optional attachments live with an account's existing private transaction. */
object FieldEvidence {
    const val MAX_PHOTO_CHARS = 160_000
    data class Position(val lat: Double, val lng: Double, val accuracy: Float, val capturedAt: Long) {
        fun valid() = lat.isFinite() && lat in -90.0..90.0 && lng.isFinite() &&
            lng in -180.0..180.0 && accuracy.isFinite() && accuracy >= 0 && capturedAt > 0
        fun encode(): String = JSONObject().put("lat",lat).put("lng",lng).put("accuracy",accuracy.toDouble()).put("capturedAt",capturedAt).toString()
        companion object {
            fun parse(raw: String): Position? = runCatching {
                val o = JSONObject(raw)
                Position(o.getDouble("lat"),o.getDouble("lng"),o.getDouble("accuracy").toFloat(),o.getLong("capturedAt")).takeIf { it.valid() }
            }.getOrNull()
        }
    }
    fun valid(photo: String, location: String): Boolean =
        photo.length <= MAX_PHOTO_CHARS && location.length <= 512 && (location.isEmpty() || Position.parse(location) != null)
}
