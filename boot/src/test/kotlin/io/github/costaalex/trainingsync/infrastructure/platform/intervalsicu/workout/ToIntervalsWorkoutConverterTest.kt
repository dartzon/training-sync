package io.github.costaalex.trainingsync.infrastructure.platform.intervalsicu.workout

import io.github.costaalex.trainingsync.domain.ExternalData
import io.github.costaalex.trainingsync.domain.TrainingType
import io.github.costaalex.trainingsync.domain.librarycontainer.LibraryContainer
import io.github.costaalex.trainingsync.domain.workout.Workout
import io.github.costaalex.trainingsync.domain.workout.WorkoutDetails
import io.github.costaalex.trainingsync.domain.workout.structure.SingleStep
import io.github.costaalex.trainingsync.domain.workout.structure.StepLength
import io.github.costaalex.trainingsync.domain.workout.structure.StepTarget
import io.github.costaalex.trainingsync.domain.workout.structure.WorkoutStructure
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

class ToIntervalsWorkoutConverterTest {
    private val converter = ToIntervalsWorkoutConverter()

    @Test
    fun `maps an indoor virtual bike workout to VirtualRide`() {
        val workout = workout(type = TrainingType.BIKE, subType = TrainingType.VIRTUAL_BIKE)

        val request = converter.createEventRequestDTO(workout)

        assertThat(request.type).isEqualTo("VirtualRide")
    }

    @Test
    fun `maps an outdoor bike workout to Ride`() {
        val workout = workout(type = TrainingType.BIKE, subType = TrainingType.BIKE)

        val request = converter.createEventRequestDTO(workout)

        assertThat(request.type).isEqualTo("Ride")
    }

    @Test
    fun `maps a mountain bike workout to MountainBikeRide`() {
        val workout = workout(type = TrainingType.MTB, subType = TrainingType.MTB)

        val request = converter.createEventRequestDTO(workout)

        assertThat(request.type).isEqualTo("MountainBikeRide")
    }

    @Test
    fun `maps a run workout to Run regardless of subtype`() {
        val workout = workout(type = TrainingType.RUN, subType = TrainingType.RUN)

        val request = converter.createEventRequestDTO(workout)

        assertThat(request.type).isEqualTo("Run")
    }

    @Test
    fun `maps an indoor virtual bike workout to VirtualRide when saving to a library`() {
        val workout = workout(type = TrainingType.BIKE, subType = TrainingType.VIRTUAL_BIKE)
        val libraryContainer = LibraryContainer(
            name = "My Library",
            startDate = LocalDate.of(2026, 9, 10),
            isPlan = false,
            workoutsAmount = 0,
            externalData = ExternalData.empty().withIntervals("42"),
        )

        val request = converter.createWorkoutRequestDTO(libraryContainer, workout)

        assertThat(request.type).isEqualTo("VirtualRide")
    }

    @Test
    fun `writes trainerRoadId to external_id and omits sync footer from default description`() {
        val workout = workout(
            type = TrainingType.BIKE,
            subType = TrainingType.VIRTUAL_BIKE,
            description = "Sweet spot session.\n- Keep cadence steady",
            externalData = ExternalData.empty().withTrainerRoad("12345"),
            structure = WorkoutStructure(
                target = WorkoutStructure.TargetUnit.FTP_PERCENTAGE,
                steps = listOf(
                    SingleStep(
                        name = "Warmup",
                        length = StepLength.seconds(600),
                        target = StepTarget(60, 60),
                        cadence = null,
                        ramp = false,
                    )
                ),
            ),
        )

        val request = converter.createEventRequestDTO(workout)

        assertThat(request.external_id).isEqualTo("training-sync:trainerRoadId=12345")
        assertThat(request.description).doesNotContain(ExternalData.DESCRIPTION_SEPARATOR)
        assertThat(request.description).doesNotContain("TrainingSync")
        assertThat(request.description).contains("Warmup")
        assertThat(request.description).contains("---\nSweet spot session.\n`- Keep cadence steady")
        assertThat(request.description.indexOf("Warmup"))
            .isLessThan(request.description.indexOf("Sweet spot session."))
    }

    @Test
    fun `renders custom template file from disk and collapses blank sections`(@TempDir tempDir: Path) {
        val templateFile = tempDir.resolve("intervals-description.txt")
        Files.writeString(
            templateFile,
            """
            {{#steps}}{{steps}}

            {{/steps}}{{#duration}}Duration: {{duration}}
            {{/duration}}{{#load}}Load: {{load}}
            {{/load}}{{#description}}Notes:
            {{description}}{{/description}}
            """.trimIndent(),
        )

        val customConverter = ToIntervalsWorkoutConverter(
            IntervalsDescriptionTemplateProvider(templateFile.toString())
        )
        val workout = workout(
            type = TrainingType.BIKE,
            subType = TrainingType.VIRTUAL_BIKE,
            description = null,
            duration = Duration.ofMinutes(75),
            load = 68,
            structure = WorkoutStructure(
                target = WorkoutStructure.TargetUnit.FTP_PERCENTAGE,
                steps = listOf(
                    SingleStep(
                        name = "Endurance",
                        length = StepLength.seconds(3600),
                        target = StepTarget(70, 70),
                        cadence = null,
                        ramp = false,
                    )
                ),
            ),
        )

        val request = customConverter.createEventRequestDTO(workout)

        assertThat(request.description).contains("Duration: 1h 15m")
        assertThat(request.description).contains("Load: 68")
        assertThat(request.description).doesNotContain("Notes:")
    }

    @Test
    fun `reads trainerRoadId from external_id and falls back to legacy description footer`() {
        val fromExternalId = FromIntervalsWorkoutConverter(
            IntervalsEventDTO(
                id = 101L,
                name = "Baxter",
                description = "Clean description without footer",
                start_date_local = LocalDateTime.of(2026, 9, 10, 0, 0),
                category = "WORKOUT",
                type = "VirtualRide",
                moving_time = 3600,
                icu_training_load = 65,
                workout_doc = null,
                external_id = "training-sync:trainerRoadId=98765",
            )
        ).toWorkout()

        assertThat(fromExternalId.details.externalData.intervalsId).isEqualTo("101")
        assertThat(fromExternalId.details.externalData.trainerRoadId).isEqualTo("98765")

        val fromLegacyFooter = FromIntervalsWorkoutConverter(
            IntervalsEventDTO(
                id = 102L,
                name = "Legacy Baxter",
                description = "Old description\n\n//////////\ntrainerRoadId=54321",
                start_date_local = LocalDateTime.of(2026, 9, 10, 0, 0),
                category = "WORKOUT",
                type = "VirtualRide",
                moving_time = 3600,
                icu_training_load = 65,
                workout_doc = null,
                external_id = null,
            )
        ).toWorkout()

        assertThat(fromLegacyFooter.details.externalData.trainerRoadId).isEqualTo("54321")

        val thirdPartyEvent = FromIntervalsWorkoutConverter(
            IntervalsEventDTO(
                id = 103L,
                name = "Manual Ride",
                description = "No footer here",
                start_date_local = LocalDateTime.of(2026, 9, 10, 0, 0),
                category = "WORKOUT",
                type = "Ride",
                moving_time = 3600,
                icu_training_load = 65,
                workout_doc = null,
                external_id = "other-app:123",
            )
        ).toWorkout()

        assertThat(thirdPartyEvent.details.externalData.trainerRoadId).isNull()
    }

    private fun workout(
        type: TrainingType,
        subType: TrainingType,
        description: String? = null,
        duration: Duration? = null,
        load: Int? = null,
        externalData: ExternalData = ExternalData.empty(),
        structure: WorkoutStructure? = null,
    ) = Workout(
        details = WorkoutDetails(
            type = type,
            subType = subType,
            name = "Workout",
            description = description,
            duration = duration,
            load = load,
            externalData = externalData,
        ),
        date = LocalDate.of(2026, 9, 10),
        structure = structure,
    )
}
