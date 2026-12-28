package io.github.costaalex.trainingsync.infrastructure.platform.intervalsicu.workout

import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path

@Component
class IntervalsDescriptionTemplateProvider(
    @Value("\${app.intervals.description-template-path:/data/intervals-description.txt}")
    private val templatePath: String = DEFAULT_TEMPLATE_PATH,
) {
    private val log = LoggerFactory.getLogger(this.javaClass)

    fun getTemplate(): String {
        if (templatePath.isBlank()) {
            return DEFAULT_TEMPLATE
        }
        val path = Path.of(templatePath)
        if (!Files.isRegularFile(path)) {
            return DEFAULT_TEMPLATE
        }
        return try {
            Files.readString(path, StandardCharsets.UTF_8)
        } catch (e: Exception) {
            log.warn("Failed to read Intervals.icu description template from '{}', falling back to default", templatePath, e)
            DEFAULT_TEMPLATE
        }
    }

    companion object {
        const val DEFAULT_TEMPLATE_PATH = "/data/intervals-description.txt"

        val DEFAULT_TEMPLATE = """
            {{#steps}}{{steps}}

            {{/steps}}{{#description}}---
            {{description}}{{/description}}
        """.trimIndent()

        fun default() = IntervalsDescriptionTemplateProvider("")
    }
}
