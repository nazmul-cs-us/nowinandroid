package com.starception.submission.core.model.deenly

data class GroundedReadingChoice(val sourceId: String, val reference: String, val topic: String, val sourceText: String)

/** The model returns only an alias; canonical IDs and destinations never come from generation. */
object GroundedReadingChoices {
    fun alias(index: Int) = "reading_choice_${index + 1}"
    fun selected(selection: String?, choices: List<GroundedReadingChoice>): String? =
        choices.take(3).withIndex().firstOrNull { selection == alias(it.index) }?.value?.sourceId
    fun prompt(situation: String, choices: List<GroundedReadingChoice>): String = buildString {
        appendLine("App situation: ${situation.take(320)}")
        appendLine("Choose the most useful reading for this situation. Prefer timely, practical teaching; not merely matching words.")
        choices.take(3).forEachIndexed { index, choice ->
            appendLine("${alias(index)} | ${choice.reference.take(80)} | ${choice.topic.take(80)}")
            appendLine(groundedPromptWindow(choice.sourceText, null, situation, 180))
        }
    }
}
