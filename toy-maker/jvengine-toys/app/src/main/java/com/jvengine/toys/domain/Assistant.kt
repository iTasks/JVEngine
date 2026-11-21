package com.jvengine.toys.domain

/** Optional on-device language model. No model is bundled, so the default is [NoLanguageModel]. */
interface LanguageModel {
    val available: Boolean
    fun draftTemplateJson(request: String, baseTemplateJson: String): String?
}

object NoLanguageModel : LanguageModel {
    override val available = false
    override fun draftTemplateJson(request: String, baseTemplateJson: String): String? = null
}

object DesignAssistant {
    private val splitter = Regex("[^a-z0-9]+")

    fun tokens(text: String): Set<String> =
        text.lowercase().replace("-", "").split(splitter).filter { it.length > 2 }.toSet()

    /** Returns the template whose name, category, and summary share the most words with the request. */
    fun bestMatch(request: String, templates: List<Template>): Template? {
        val wanted = tokens(request)
        if (wanted.isEmpty()) return null
        return templates
            .map { t -> t to (tokens("${t.name} ${t.category} ${t.summary} ${t.id}") intersect wanted).size }
            .filter { it.second > 0 }
            .maxByOrNull { it.second }?.first
    }

    /** Builds an unvalidated draft from the best match. The user must review it before it is saved. */
    fun draft(request: String, base: Template): Template = base.copy(
        id = "custom_" + base.id,
        name = "Custom " + base.name,
        summary = "Draft from request: $request",
    )
}
