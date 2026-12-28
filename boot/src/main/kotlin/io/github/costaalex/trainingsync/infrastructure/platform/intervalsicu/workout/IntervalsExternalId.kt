package io.github.costaalex.trainingsync.infrastructure.platform.intervalsicu.workout

import io.github.costaalex.trainingsync.domain.ExternalData

object IntervalsExternalId {
    const val PREFIX = "training-sync:"

    fun encode(externalData: ExternalData): String? {
        val parts = buildList {
            externalData.trainerRoadId?.takeIf { it.isNotBlank() }?.let { add("trainerRoadId=$it") }
            externalData.trainingPeaksId?.takeIf { it.isNotBlank() }?.let { add("trainingPeaksId=$it") }
        }
        return parts.takeIf { it.isNotEmpty() }?.joinToString(separator = ";", prefix = PREFIX)
    }

    fun applyTo(externalData: ExternalData, rawExternalId: String?): ExternalData {
        if (rawExternalId.isNullOrBlank() || !rawExternalId.startsWith(PREFIX)) {
            return externalData
        }

        var result = externalData
        rawExternalId.removePrefix(PREFIX)
            .split(";")
            .forEach { entry ->
                val key = entry.substringBefore("=", "").trim()
                val value = entry.substringAfter("=", "").trim()
                if (value.isNotBlank()) {
                    when (key) {
                        "trainerRoadId" -> if (result.trainerRoadId == null) {
                            result = result.withTrainerRoad(value)
                        }
                        "trainingPeaksId" -> if (result.trainingPeaksId == null) {
                            result = result.withTrainingPeaks(value)
                        }
                    }
                }
            }
        return result
    }
}
