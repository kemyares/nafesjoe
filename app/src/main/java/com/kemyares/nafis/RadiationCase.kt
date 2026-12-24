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

    val isContrast: Boolean
        get() {
            val noContrast = examName.contains("بدون صبغ") ||
                    examName.contains("بغير صبغ") ||
                    examName.contains("دون صبغ")
            if (noContrast) return false
            return examName.contains("صبغ") ||
                    examName.contains("contrast", ignoreCase = true)
        }

    val isContrastAmpoule: Boolean
        get() {
            val hasAmpouleWord = examName.contains("امبول") ||
                    examName.contains("أمبول") ||
                    examName.contains("فيال") ||
                    examName.contains("ampoule", ignoreCase = true) ||
                    examName.contains("vial", ignoreCase = true)
            return hasAmpouleWord && (examName.contains("صبغ") || examName.contains("contrast", ignoreCase = true))
        }

    val is3D: Boolean
        get() = examName.contains("ثلاثي") || examName.contains("3D", ignoreCase = true)

    val isEmergency: Boolean
        get() = examName.contains("طوارئ") || examName.contains("عاجل") || examName.contains("استقبال")
}
