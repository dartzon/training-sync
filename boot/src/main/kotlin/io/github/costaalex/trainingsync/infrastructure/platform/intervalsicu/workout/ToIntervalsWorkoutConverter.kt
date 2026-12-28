package io.github.costaalex.trainingsync.infrastructure.platform.intervalsicu.workout

import io.github.costaalex.trainingsync.domain.Platform
import io.github.costaalex.trainingsync.domain.TrainingType
import io.github.costaalex.trainingsync.domain.librarycontainer.LibraryContainer
import io.github.costaalex.trainingsync.domain.workout.Workout
import io.github.costaalex.trainingsync.domain.workout.WorkoutDetails
import io.github.costaalex.trainingsync.infrastructure.Signature
import io.github.costaalex.trainingsync.infrastructure.utils.Date
import java.time.Duration
import java.time.LocalDate

class ToIntervalsWorkoutConverter(
    private val descriptionTemplateProvider: IntervalsDescriptionTemplateProvider = IntervalsDescriptionTemplateProvider.default(),
) {
    private val unwantedStepRegex = "^[-*]".toRegex(RegexOption.MULTILINE)
    private val sectionRegex = Regex("""\{\{#(\w+)}}(.*?)\{\{/\1}}""", setOf(RegexOption.DOT_MATCHES_ALL))
    private val placeholderRegex = Regex("""\{\{(\w+)}}""")
    private val multipleBlankLinesRegex = Regex("""\n{3,}""")

    fun createWorkoutRequestDTO(libraryContainer: LibraryContainer, workout: Workout): CreateWorkoutRequestDTO {
        val workoutString = getWorkoutString(workout)
        var description = getDescription(workout, workoutString)
        val name: String
        if (workout.details.name.length > 80) {
            name = workout.details.name.substring(0, 76).trim() + "..."
            description = "Name: ${workout.details.name}\n" + description
        } else {
            name = workout.details.name
        }
        val request = CreateWorkoutRequestDTO(
            libraryContainer.externalData.intervalsId.toString(),
            Date.daysDiff(libraryContainer.startDate, workout.date ?: LocalDate.now()),
            IntervalsTrainingTypeMapper.getByTrainingType(resolveIntervalsType(workout.details)),
            name,
            workout.details.duration?.seconds,
            workout.details.load,
            description,
            null,
        )
        return request
    }

    fun createEventRequestDTO(workout: Workout): CreateEventRequestDTO {
        val workoutString = getWorkoutString(workout)
        val description = getDescription(workout, workoutString)
        return CreateEventRequestDTO(
            (workout.date ?: LocalDate.now()).atStartOfDay().toString(),
            workout.details.name,
            IntervalsTrainingTypeMapper.getByTrainingType(resolveIntervalsType(workout.details)),
            "WORKOUT",
            description,
            IntervalsExternalId.encode(workout.details.externalData),
        )
    }


    private fun getDescription(workout: Workout, workoutString: String?): String {
        val rawDescription = workout.details.description?.trim().orEmpty()
        val safeDescription = rawDescription.replace(unwantedStepRegex, "`-")
        val steps = workoutString?.trim().orEmpty()
        val externalData = workout.details.externalData
        val hasExternalData = listOf(
            externalData.trainingPeaksId,
            externalData.intervalsId,
            externalData.trainerRoadId,
        ).any { !it.isNullOrBlank() }

        val values = mapOf(
            "name" to workout.details.name.trim(),
            "description" to safeDescription,
            "rawDescription" to rawDescription,
            "steps" to steps,
            "duration" to formatDuration(workout.details.duration),
            "load" to (workout.details.load?.toString() ?: ""),
            "signature" to Signature.description(Platform.INTERVALS),
            "trainerRoadId" to externalData.trainerRoadId.orEmpty(),
            "externalData" to if (hasExternalData) externalData.toSimpleString() else "",
        )

        val template = descriptionTemplateProvider.getTemplate().replace("\r\n", "\n")
        val withSections = sectionRegex.replace(template) { match ->
            val key = match.groupValues[1]
            val content = match.groupValues[2]
            if (values[key].isNullOrBlank()) "" else content
        }
        val rendered = placeholderRegex.replace(withSections) { match ->
            val key = match.groupValues[1]
            values[key] ?: match.value
        }

        return rendered
            .replace(multipleBlankLinesRegex, "\n\n")
            .trim()
    }

    private fun formatDuration(duration: Duration?): String {
        if (duration == null || duration.isZero || duration.isNegative) {
            return ""
        }
        val hours = duration.toHours()
        val minutes = duration.toMinutesPart()
        val seconds = duration.toSecondsPart()
        return buildList {
            if (hours > 0) add("${hours}h")
            if (minutes > 0) add("${minutes}m")
            if (seconds > 0 && hours == 0L) add("${seconds}s")
        }.joinToString(" ")
    }

    private fun getWorkoutString(workout: Workout) =
        if (workout.structure != null) {
            ToIntervalsStructureConverter(workout.structure).toIntervalsStructureStr()
        } else {
            null
        }

    private fun resolveIntervalsType(details: WorkoutDetails): TrainingType =
        if (details.subType == TrainingType.VIRTUAL_BIKE) {
            TrainingType.VIRTUAL_BIKE
        } else {
            details.type
        }
}
