package io.github.costaalex.trainingsync.infrastructure.platform.intervalsicu.workout

class CreateEventRequestDTO(
    val start_date_local: String,
    val name: String,
    val type: String,
    val category: String,
    val description: String,
    val external_id: String? = null,
)
