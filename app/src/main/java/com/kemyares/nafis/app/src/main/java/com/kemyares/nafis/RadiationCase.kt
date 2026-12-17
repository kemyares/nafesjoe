package com.kemyares.nafis

data class RadiationCase(
    val orderId: String,
    val patientId: String,
    val patientName: String,
    val examName: String,
    val editUrl: String
) {
    val modality: String
        get() = when {
            examName.contains("مقطعي") || examName.contains("CT", ignoreCase = true) -> "CT"
            examName.contains("رنين") || examName.contains("MRI", ignoreCase = true) -> "MRI"
            examName.contains("عادي") || examName.contains("سينية") -> "CR"
            else -> "OTHER"
        }
}
