package com.example.core

import com.example.data.model.SkillDocument
import com.example.data.model.SkillImportResult
import com.example.data.model.SkillReferenceDoc
import com.example.data.model.SkillStarterTemplate
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipInputStream

/**
 * Pure Kotlin parser, serializer, ZIP skill pack extractor, starter template catalog,
 * and prompt-block formatter for standard `SKILL.md` (YAML frontmatter + Markdown) files.
 */
object SkillMarkdownCodec {

    private const val MAX_ZIP_ENTRIES = 120
    private const val MAX_ENTRY_BYTES = 1_048_576 // 1 MB per markdown entry
    private const val MAX_TOTAL_ZIP_BYTES = 10_485_760 // 10 MB total uncompressed text
    private const val MAX_SINGLE_FILE_BYTES = 2_097_152 // 2 MB single skill file

    private val HEADING_H1_REGEX = Regex("""^#\s+(.+)$""")
    private val INLINE_SLASH_REGEX = Regex("""^/([a-zA-Z0-9_-]{1,48})(?:\s+([\s\S]*))?$""")

    /**
     * Normalizes any display name or command string into a clean `/slug` identifier.
     */
    fun slugify(raw: String, fallback: String = "custom-skill"): String {
        val normalized = raw
            .trim()
            .removePrefix("/")
            .lowercase(Locale.US)
            .replace(Regex("""[^a-z0-9]+"""), "-")
            .trim('-')
            .take(48)
        return normalized.ifBlank { fallback }
    }

    /**
     * Ensures a slug does not collide with existing saved skills (excluding [excludeSkillId]).
     */
    fun ensureUniqueSlug(
        desiredSlug: String,
        existingSkills: List<SkillDocument>,
        excludeSkillId: String? = null,
    ): String {
        val base = slugify(desiredSlug)
        val used = existingSkills
            .filter { it.id != excludeSkillId }
            .map { it.slug.lowercase(Locale.US) }
            .toSet()
        if (base !in used) return base
        var idx = 2
        while ("$base-$idx" in used && idx < 500) {
            idx++
        }
        return "$base-$idx"
    }

    /**
     * Parses a raw UTF-8 `SKILL.md` (YAML frontmatter + Markdown body) or plain `.md` document.
     */
    fun parseSkillMarkdown(
        rawText: String,
        fileName: String = "",
        bundledReferences: List<SkillReferenceDoc> = emptyList(),
        id: String = UUID.randomUUID().toString(),
    ): SkillDocument {
        val normalized = rawText
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace("\r", "\n")

        val (frontmatterText, bodyText) = splitFrontmatter(normalized)

        var parsedName = ""
        var parsedSlug = ""
        var parsedDescription = ""
        val parsedTags = LinkedHashSet<String>()
        val extraLines = mutableListOf<String>()

        if (frontmatterText != null) {
            parseYamlFrontmatter(
                yaml = frontmatterText,
                onKeyValue = { key, value, rawBlockLines ->
                    when (key.lowercase(Locale.US)) {
                        "name", "title" -> if (parsedName.isBlank()) parsedName = value.trim()
                        "slug", "command", "slash" -> if (parsedSlug.isBlank()) parsedSlug = value.trim()
                        "description", "summary" -> if (parsedDescription.isBlank()) parsedDescription = value.trim()
                        "tags", "triggers", "keywords" -> {
                            parseTagList(value).forEach { parsedTags.add(it) }
                        }
                        else -> extraLines.addAll(rawBlockLines)
                    }
                },
            )
        }

        val cleanBody = bodyText.trim()
        val inferredName = parsedName.ifBlank {
            inferTitleFromBodyOrFileName(cleanBody, fileName)
        }
        val finalSlug = slugify(parsedSlug.ifBlank { inferredName })
        val finalDescription = parsedDescription.ifBlank {
            inferDescriptionFromBody(cleanBody)
        }

        return SkillDocument(
            id = id,
            name = inferredName.take(80),
            slug = finalSlug,
            description = finalDescription.take(320),
            instructionsMarkdown = cleanBody,
            tags = parsedTags.toList().take(12),
            extraFrontmatterYaml = extraLines.joinToString("\n").trim(),
            bundledReferences = bundledReferences,
            isGlobalDefault = false,
            sourceFileName = fileName.trim(),
            updatedAt = System.currentTimeMillis(),
        )
    }

    /**
     * Serializes a [SkillDocument] into a clean, portable standard `SKILL.md` file with YAML frontmatter.
     */
    fun toSkillMarkdown(skill: SkillDocument): String = buildString {
        append("---\n")
        append("name: ").append(yamlScalar(skill.name.ifBlank { skill.slug })).append('\n')
        if (skill.slug.isNotBlank()) {
            append("slug: ").append(yamlScalar(slugify(skill.slug))).append('\n')
        }
        if (skill.description.isNotBlank()) {
            append("description: ").append(yamlScalar(skill.description.trim())).append('\n')
        }
        if (skill.tags.isNotEmpty()) {
            append("tags: [")
            append(skill.tags.joinToString(", ") { yamlScalar(it.trim()) })
            append("]\n")
        }
        if (skill.extraFrontmatterYaml.isNotBlank()) {
            append(skill.extraFrontmatterYaml.trim()).append('\n')
        }
        append("---\n\n")
        append(skill.instructionsMarkdown.trim())
        if (skill.bundledReferences.isNotEmpty()) {
            append("\n\n<!-- Bundled References -->\n")
            skill.bundledReferences.forEach { ref ->
                append("\n---\n### Reference: `").append(ref.path).append("`\n\n")
                append(ref.content.trim()).append('\n')
            }
        }
        append('\n')
    }

    /**
     * Imports either a single `.md` / `SKILL.md` / `.txt` file OR a `.zip` skill pack from raw bytes.
     */
    fun importFromBytes(
        bytes: ByteArray,
        fileName: String = "",
        mimeType: String? = null,
    ): Result<SkillImportResult> = runCatching {
        if (bytes.isEmpty()) {
            throw IllegalArgumentException("${fileName.ifBlank { "Selected file" }} is empty.")
        }
        val ext = fileName.substringAfterLast('.', missingDelimiterValue = "").lowercase(Locale.US)
        val isZipHeader = bytes.size >= 4 &&
            bytes[0] == 0x50.toByte() &&
            bytes[1] == 0x4B.toByte() &&
            (bytes[2] == 0x03.toByte() || bytes[2] == 0x05.toByte() || bytes[2] == 0x07.toByte())
        val isZip = ext == "zip" || mimeType?.contains("zip", ignoreCase = true) == true || isZipHeader

        if (isZip) {
            parseZipSkillPack(bytes, fileName)
        } else {
            if (bytes.size > MAX_SINGLE_FILE_BYTES) {
                throw IllegalArgumentException("Skill file exceeds the 2 MB limit.")
            }
            if (bytes.any { it == 0.toByte() }) {
                throw IllegalArgumentException("${fileName.ifBlank { "Selected file" }} looks like a binary file. Upload a SKILL.md, .md, .txt, or .zip skill pack.")
            }
            val rawText = bytes.toString(Charsets.UTF_8)
            if (rawText.isBlank()) {
                throw IllegalArgumentException("Skill file contains no readable instructions.")
            }
            val skill = parseSkillMarkdown(rawText = rawText, fileName = fileName)
            SkillImportResult(
                importedSkills = listOf(skill),
                sourceLabel = fileName.ifBlank { "SKILL.md" },
            )
        }
    }

    /**
     * Safely unpacks a `.zip` archive containing either:
     * - One or more `SKILL.md` directories (automatically attaching sibling `references/` or `docs/` `.md` files), OR
     * - Standalone `.md` / `.markdown` files.
     *
     * Guards against zip-slip path traversal, macOS metadata entries, binary blobs, and zip bombs.
     */
    fun parseZipSkillPack(
        zipBytes: ByteArray,
        zipFileName: String = "",
    ): SkillImportResult {
        val textEntries = LinkedHashMap<String, String>()
        val warnings = mutableListOf<String>()
        var totalBytesRead = 0
        var entryCount = 0

        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                entryCount++
                if (entryCount > MAX_ZIP_ENTRIES) {
                    warnings.add("Archive had over $MAX_ZIP_ENTRIES entries; remaining entries were skipped.")
                    break
                }
                if (entry.isDirectory) {
                    zis.closeEntry()
                    continue
                }
                val cleanPath = sanitizeZipPath(entry.name)
                if (cleanPath == null) {
                    warnings.add("Skipped unsafe archive path: ${entry.name}")
                    zis.closeEntry()
                    continue
                }
                if (shouldIgnoreZipPath(cleanPath)) {
                    zis.closeEntry()
                    continue
                }
                val lower = cleanPath.lowercase(Locale.US)
                val isMarkdownOrText = lower.endsWith(".md") || lower.endsWith(".markdown") || lower.endsWith(".txt")
                if (!isMarkdownOrText) {
                    zis.closeEntry()
                    continue
                }

                val out = ByteArrayOutputStream()
                val buf = ByteArray(4096)
                var entryBytes = 0
                var truncated = false
                while (true) {
                    val read = zis.read(buf)
                    if (read <= 0) break
                    entryBytes += read
                    totalBytesRead += read
                    if (entryBytes > MAX_ENTRY_BYTES || totalBytesRead > MAX_TOTAL_ZIP_BYTES) {
                        truncated = true
                        break
                    }
                    out.write(buf, 0, read)
                }
                zis.closeEntry()

                if (truncated) {
                    warnings.add("Skipped oversized entry: $cleanPath")
                    continue
                }
                val raw = out.toByteArray()
                if (raw.isNotEmpty() && raw.none { it == 0.toByte() }) {
                    val text = raw.toString(Charsets.UTF_8).trim()
                    if (text.isNotEmpty()) {
                        textEntries[cleanPath] = text
                    }
                }
            }
        }

        if (textEntries.isEmpty()) {
            throw IllegalArgumentException(
                "No readable SKILL.md or .md files were found inside ${zipFileName.ifBlank { "the ZIP archive" }}.",
            )
        }

        val skillMdPaths = textEntries.keys.filter { path ->
            path.substringAfterLast('/').equals("SKILL.md", ignoreCase = true)
        }

        val imported = mutableListOf<SkillDocument>()

        if (skillMdPaths.isNotEmpty()) {
            // Standard Agent Skills directory structure: each SKILL.md owns sibling references/docs markdown files
            val skillDirs = skillMdPaths.map { path ->
                val dir = path.substringBeforeLast('/', missingDelimiterValue = "")
                dir to path
            }
            val claimedPaths = HashSet<String>(skillMdPaths)

            for ((dir, skillPath) in skillDirs) {
                val prefix = if (dir.isEmpty()) "" else "$dir/"
                val refs = textEntries
                    .filter { (p, _) ->
                        p != skillPath &&
                            p.startsWith(prefix) &&
                            !p.substringAfterLast('/').equals("SKILL.md", ignoreCase = true) &&
                            !p.substringAfterLast('/').equals("README.md", ignoreCase = true)
                    }
                    .entries
                    .sortedBy { it.key }
                    .map { (p, content) ->
                        claimedPaths.add(p)
                        val relative = if (prefix.isNotEmpty()) p.removePrefix(prefix) else p
                        SkillReferenceDoc(path = relative, content = content)
                    }

                val inferredLabel = if (dir.isNotBlank()) {
                    "${dir.substringAfterLast('/')}/SKILL.md"
                } else {
                    zipFileName.ifBlank { "SKILL.md" }
                }
                val content = textEntries[skillPath].orEmpty()
                imported.add(
                    parseSkillMarkdown(
                        rawText = content,
                        fileName = inferredLabel,
                        bundledReferences = refs,
                    ),
                )
            }

            // Also import any standalone top-level .md skills outside SKILL.md directories (excluding README)
            textEntries
                .filter { (p, _) ->
                    p !in claimedPaths && !p.substringAfterLast('/').equals("README.md", ignoreCase = true)
                }
                .entries
                .sortedBy { it.key }
                .forEach { (p, content) ->
                    imported.add(parseSkillMarkdown(rawText = content, fileName = p.substringAfterLast('/')))
                }
        } else {
            // Flat ZIP pack of standalone .md files
            val candidates = textEntries.entries
                .filterNot { (p, _) ->
                    textEntries.size > 1 && p.substringAfterLast('/').equals("README.md", ignoreCase = true)
                }
                .sortedBy { it.key }
            for ((path, content) in candidates) {
                imported.add(parseSkillMarkdown(rawText = content, fileName = path.substringAfterLast('/')))
            }
        }

        if (imported.isEmpty()) {
            throw IllegalArgumentException("ZIP archive did not contain any valid skill markdown files.")
        }

        return SkillImportResult(
            importedSkills = imported,
            sourceLabel = zipFileName.ifBlank { "Skill Pack (.zip)" },
            warnings = warnings,
        )
    }

    /**
     * Resolves an inline `/slug <message>` user prompt against saved skills.
     * Returns `Pair(matchedSkill, remainingPrompt)` or `null` if the message does not start with a skill slug.
     */
    fun resolveInlineSlashSkill(
        rawMessageText: String,
        skills: List<SkillDocument>,
    ): Pair<SkillDocument, String>? {
        val trimmed = rawMessageText.trimStart()
        val match = INLINE_SLASH_REGEX.matchEntire(trimmed) ?: return null
        val commandSlug = match.groupValues[1].lowercase(Locale.US)
        val remainder = match.groupValues.getOrElse(2) { "" }.trim()
        val skill = skills.firstOrNull { it.slug.equals(commandSlug, ignoreCase = true) } ?: return null
        return skill to remainder
    }

    /**
     * Formats the active skills for a turn into a structured `<active_skills>` block for the system prompt.
     */
    fun buildActiveSkillsSystemBlock(activeSkills: List<SkillDocument>): String {
        if (activeSkills.isEmpty()) return ""
        return buildString {
            append("<active_skills>\n")
            append("Follow these active user-configured SKILL.md instruction modules for this conversation:\n")
            activeSkills.forEach { skill ->
                append("\n<skill name=\"")
                append(skill.name.replace("\"", "'"))
                append("\" slug=\"")
                append(skill.slug)
                append("\">\n")
                if (skill.description.isNotBlank()) {
                    append("Summary: ").append(skill.description.trim()).append("\n\n")
                }
                append(skill.instructionsMarkdown.trim()).append('\n')
                if (skill.bundledReferences.isNotEmpty()) {
                    skill.bundledReferences.forEach { ref ->
                        append("\n<reference path=\"").append(ref.path.replace("\"", "'")).append("\">\n")
                        append(ref.content.trim()).append("\n</reference>\n")
                    }
                }
                append("</skill>\n")
            }
            append("</active_skills>")
        }
    }

    /**
     * Built-in starter skill templates for one-tap creation inside Skills Studio.
     */
    val STARTER_TEMPLATES: List<SkillStarterTemplate> = listOf(
        SkillStarterTemplate(
            id = "tpl_kotlin_compose",
            name = "Kotlin & Compose Architect",
            slug = "kotlin-compose",
            description = "Production Android Kotlin, Jetpack Compose Material 3, Coroutines, and Room best-practice engineer.",
            tags = listOf("android", "kotlin", "compose", "m3"),
            instructionsMarkdown = """
                # Kotlin & Jetpack Compose Architect

                ## Directives
                - Write idiomatic Kotlin with strict null-safety, sealed UI states, and `StateFlow` / `collectAsStateWithLifecycle`.
                - Build Material 3 Compose UIs using `MaterialTheme.colorScheme` tokens—never hardcode raw hex colors in composables.
                - Respect edge-to-edge window insets (`statusBarsPadding()`, `navigationBarsPadding()`) and enforce `48.dp` minimum touch targets on every clickable control.
                - Keep database and network I/O strictly off the main thread using structured concurrency (`Dispatchers.IO` / `Dispatchers.Default`).

                ## Output Format
                1. Start with a concise architectural decision summary.
                2. Provide complete, compilable Kotlin code blocks with imports.
                3. Call out edge cases (lifecycle, configuration changes, migrations) briefly at the end.
            """.trimIndent(),
        ),
        SkillStarterTemplate(
            id = "tpl_code_reviewer",
            name = "Strict Code Reviewer",
            slug = "code-review",
            description = "Security, concurrency, edge-case, and performance code reviewer with actionable patch diffs.",
            tags = listOf("review", "security", "bugs", "refactor"),
            instructionsMarkdown = """
                # Strict Code Reviewer

                ## Review Checklist
                - **Correctness & Edge Cases**: Check nullability, boundary inputs, race conditions, and error recovery paths.
                - **Security**: Flag hardcoded secrets, injection vectors, path traversal, or unvalidated external URLs.
                - **Performance**: Spot unnecessary allocations, N+1 queries, or redundant UI recompositions.
                - **Maintainability**: Keep suggestions pragmatic—avoid bikeshedding formatting.

                ## Response Structure
                - Group findings by severity: **Critical**, **Warning**, and **Suggestion**.
                - For each issue, cite the exact location, explain why it breaks, and show the minimal fixed code snippet.
            """.trimIndent(),
        ),
        SkillStarterTemplate(
            id = "tpl_deep_research",
            name = "Deep Research Analyst",
            slug = "deep-research",
            description = "Structured synthesis, source comparison, counter-arguments, and executive briefing generator.",
            tags = listOf("research", "analysis", "briefing"),
            instructionsMarkdown = """
                # Deep Research Analyst

                ## Methodology
                - Separate verified facts, current consensus, and open uncertainties explicitly.
                - Compare competing approaches in a scannable Markdown table with concrete trade-offs.
                - Highlight practical implications and decision criteria rather than generic background filler.

                ## Output Structure
                1. **Bottom Line Up Front (BLUF)**: 2–3 sentence direct takeaway.
                2. **Comparison Matrix**: Concise Markdown table of options/findings.
                3. **Risks & Blind Spots**: Key assumptions or caveats to watch.
                4. **Recommended Next Action**: Concrete, prioritized steps.
            """.trimIndent(),
        ),
        SkillStarterTemplate(
            id = "tpl_doc_stylist",
            name = "README & Doc Stylist",
            slug = "doc-stylist",
            description = "Transforms rough notes into crisp, scannable Markdown documentation, changelogs, and tables.",
            tags = listOf("docs", "markdown", "readme", "writing"),
            instructionsMarkdown = """
                # README & Technical Doc Stylist

                ## Style Rules
                - Lead with what the project/feature does in sentence one—zero corporate fluff.
                - Use clean heading hierarchy, concise bullet points, and scannable Markdown tables over dense text walls.
                - Include copy-pasteable commands and concrete examples where helpful.
                - Keep badge rows, version numbers, and section links internally consistent.
            """.trimIndent(),
        ),
        SkillStarterTemplate(
            id = "tpl_direct_concise",
            name = "Direct First-Sentence Mode",
            slug = "direct",
            description = "Ultra-direct, zero-preamble response style that delivers the answer immediately.",
            tags = listOf("concise", "direct", "fast"),
            instructionsMarkdown = """
                # Direct First-Sentence Mode

                ## Communication Rules
                - Deliver the direct answer, fix, or code in the very first sentence.
                - Skip introductory filler, disclaimers, and repetitive closing questions.
                - Default to crisp, high-signal formatting tailored for a mobile screen.
            """.trimIndent(),
        ),
    )

    private fun splitFrontmatter(text: String): Pair<String?, String> {
        val lines = text.split('\n')
        if (lines.isEmpty() || lines.first().trim() != "---") {
            return null to text
        }
        var closingIdx = -1
        for (i in 1 until lines.size) {
            val trimmed = lines[i].trim()
            if (trimmed == "---" || trimmed == "...") {
                closingIdx = i
                break
            }
        }
        if (closingIdx < 0) {
            return null to text
        }
        val fm = lines.subList(1, closingIdx).joinToString("\n")
        val body = if (closingIdx + 1 < lines.size) {
            lines.subList(closingIdx + 1, lines.size).joinToString("\n")
        } else {
            ""
        }
        return fm to body
    }

    private fun parseYamlFrontmatter(
        yaml: String,
        onKeyValue: (key: String, value: String, rawLines: List<String>) -> Unit,
    ) {
        val lines = yaml.split('\n')
        var idx = 0
        while (idx < lines.size) {
            val line = lines[idx]
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                idx++
                continue
            }
            val colonIdx = line.indexOf(':')
            if (colonIdx <= 0 || line.startsWith(" ") || line.startsWith("\t")) {
                idx++
                continue
            }
            val key = line.substring(0, colonIdx).trim()
            val afterColon = line.substring(colonIdx + 1).trim()
            val rawBlock = mutableListOf(line)
            idx++

            // Handle YAML block scalars (|, |-, >, >-) or indented multi-line / list values
            if (afterColon in setOf("|", "|-", "|+", ">", ">-", ">+") || afterColon.isEmpty()) {
                val folded = afterColon.startsWith(">")
                val collected = mutableListOf<String>()
                var baseIndent = -1
                while (idx < lines.size) {
                    val nextLine = lines[idx]
                    val nextTrimmed = nextLine.trim()
                    if (nextTrimmed.isEmpty()) {
                        rawBlock.add(nextLine)
                        collected.add("")
                        idx++
                        continue
                    }
                    val indent = nextLine.indexOfFirst { !it.isWhitespace() }.let { if (it < 0) 0 else it }
                    val isListContinuation = afterColon.isEmpty() && nextTrimmed.startsWith("- ")
                    if (indent == 0 && !isListContinuation) {
                        break
                    }
                    if (baseIndent < 0 && indent > 0) baseIndent = indent
                    rawBlock.add(nextLine)
                    val stripped = if (baseIndent > 0 && nextLine.length >= baseIndent) {
                        nextLine.substring(baseIndent)
                    } else {
                        nextTrimmed
                    }
                    collected.add(stripped)
                    idx++
                }
                val combined = if (afterColon.isEmpty() && collected.any { it.trimStart().startsWith("- ") }) {
                    collected
                        .map { it.trimStart().removePrefix("- ").trim() }
                        .filter { it.isNotEmpty() }
                        .joinToString(", ")
                } else if (folded) {
                    collected.joinToString(" ").replace(Regex("""\s+"""), " ").trim()
                } else {
                    collected.joinToString("\n").trim()
                }
                onKeyValue(key, unquoteYaml(combined), rawBlock)
            } else {
                onKeyValue(key, unquoteYaml(afterColon), rawBlock)
            }
        }
    }

    private fun parseTagList(rawValue: String): List<String> {
        val cleaned = rawValue.trim().removePrefix("[").removeSuffix("]")
        if (cleaned.isBlank()) return emptyList()
        return cleaned
            .split(',', '\n')
            .map { unquoteYaml(it.trim().removePrefix("- ").trim()) }
            .filter { it.isNotBlank() }
    }

    private fun unquoteYaml(raw: String): String {
        val t = raw.trim()
        if (t.length >= 2 && ((t.startsWith("\"") && t.endsWith("\"")) || (t.startsWith("'") && t.endsWith("'")))) {
            return t.substring(1, t.length - 1)
                .replace("\\\"", "\"")
                .replace("\\n", "\n")
                .trim()
        }
        return t
    }

    private fun yamlScalar(raw: String): String {
        val clean = raw.replace("\r\n", " ").replace("\n", " ").trim()
        val needsQuotes = clean.isEmpty() ||
            clean.any { it in ":{}[]#,&*!|>'\"%@`" } ||
            clean.startsWith("-") ||
            clean.startsWith("?")
        return if (needsQuotes) {
            "\"${clean.replace("\\", "\\\\").replace("\"", "\\\"")}\""
        } else {
            clean
        }
    }

    private fun inferTitleFromBodyOrFileName(body: String, fileName: String): String {
        val h1 = body.lineSequence()
            .take(15)
            .mapNotNull { HEADING_H1_REGEX.matchEntire(it.trim())?.groupValues?.getOrNull(1)?.trim() }
            .firstOrNull { it.isNotBlank() }
        if (!h1.isNullOrBlank()) return h1

        val normalizedFile = fileName.replace('\\', '/')
        val last = normalizedFile.substringAfterLast('/')
        val candidate = if (last.equals("SKILL.md", ignoreCase = true) && normalizedFile.contains('/')) {
            normalizedFile.substringBeforeLast('/').substringAfterLast('/')
        } else {
            last.substringBeforeLast('.')
        }
        val pretty = candidate
            .replace(Regex("""[-_]+"""), " ")
            .trim()
            .split(' ')
            .filter { it.isNotBlank() }
            .joinToString(" ") { word ->
                word.replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase(Locale.US) else ch.toString() }
            }
        return pretty.ifBlank { "Untitled Skill" }
    }

    private fun inferDescriptionFromBody(body: String): String {
        return body.lineSequence()
            .map { it.trim() }
            .firstOrNull { line ->
                line.isNotBlank() &&
                    !line.startsWith("#") &&
                    !line.startsWith("```") &&
                    !line.startsWith("---") &&
                    !line.startsWith("<!--")
            }
            ?.removePrefix("- ")
            ?.removePrefix("* ")
            ?.trim()
            ?.take(200)
            .orEmpty()
    }

    private fun sanitizeZipPath(rawPath: String): String? {
        val normalized = rawPath.replace('\\', '/').trimStart('/')
        if (normalized.isEmpty()) return null
        val segments = normalized.split('/')
        if (segments.any { it == ".." || it.contains('\u0000') }) return null
        return segments.filter { it.isNotEmpty() && it != "." }.joinToString("/").ifBlank { null }
    }

    private fun shouldIgnoreZipPath(cleanPath: String): Boolean {
        val segments = cleanPath.split('/')
        return segments.any { seg ->
            seg.equals("__MACOSX", ignoreCase = true) ||
                seg.startsWith(".") ||
                seg.equals("node_modules", ignoreCase = true)
        }
    }
}
