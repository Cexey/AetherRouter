package com.example.data.model

import kotlin.math.ceil

/**
 * Companion reference Markdown document bundled inside a `.zip` skill pack
 * (for example, `references/guidelines.md` alongside a `SKILL.md`).
 */
data class SkillReferenceDoc(
    val path: String,
    val content: String,
)

/**
 * Reusable portable agent skill persisted in AetherRouter's encrypted Room vault
 * and importable/exportable as standard `SKILL.md` (YAML frontmatter + Markdown) or `.zip` packs.
 */
data class SkillDocument(
    val id: String,
    val name: String,
    val slug: String,
    val description: String = "",
    val instructionsMarkdown: String = "",
    val tags: List<String> = emptyList(),
    val extraFrontmatterYaml: String = "",
    val bundledReferences: List<SkillReferenceDoc> = emptyList(),
    val isGlobalDefault: Boolean = false,
    val sourceFileName: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
) {
    fun estimatedTokens(): Int {
        val totalChars = name.length +
            description.length +
            instructionsMarkdown.length +
            bundledReferences.sumOf { it.path.length + it.content.length }
        return if (totalChars == 0) 0 else ceil(totalChars / 4.0).toInt().coerceAtLeast(1)
    }

    fun suggestedFileName(): String {
        val cleanSlug = slug.ifBlank { "skill" }.take(40)
        return "${cleanSlug}-SKILL.md"
    }
}

/**
 * Curated starter template shown in Skills Studio for one-tap skill creation.
 */
data class SkillStarterTemplate(
    val id: String,
    val name: String,
    val slug: String,
    val description: String,
    val tags: List<String>,
    val instructionsMarkdown: String,
)

/**
 * Summary returned after importing one or more skills from a `.md`, `SKILL.md`, or `.zip` archive.
 */
data class SkillImportResult(
    val importedSkills: List<SkillDocument>,
    val sourceLabel: String,
    val warnings: List<String> = emptyList(),
)
