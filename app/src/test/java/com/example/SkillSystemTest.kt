package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.CryptoManager
import com.example.core.ExportManager
import com.example.core.SkillMarkdownCodec
import com.example.data.local.AetherDatabase
import com.example.data.model.Conversation
import com.example.data.model.SkillDocument
import com.example.data.model.SkillReferenceDoc
import com.example.data.repository.VaultRepository
import com.example.network.OpenRouterApiService
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Retrofit
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.crypto.spec.SecretKeySpec

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SkillSystemTest {

    private lateinit var context: Context
    private lateinit var db: AetherDatabase
    private lateinit var cryptoA: CryptoManager
    private lateinit var cryptoB: CryptoManager
    private lateinit var dummyApi: OpenRouterApiService

    private fun randomAesKey(): SecretKeySpec {
        val bytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
        return SecretKeySpec(bytes, "AES")
    }

    private fun buildZipBytes(entries: Map<String, String>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            entries.forEach { (path, content) ->
                zos.putNextEntry(ZipEntry(path))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AetherDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        cryptoA = CryptoManager(secretKeyOverride = randomAesKey())
        cryptoB = CryptoManager(secretKeyOverride = randomAesKey())
        dummyApi = Retrofit.Builder()
            .baseUrl("https://openrouter.ai/api/v1/")
            .build()
            .create(OpenRouterApiService::class.java)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `SKILL md YAML frontmatter parses and round-trips preserving custom keys and tags`() {
        val raw = """
            ---
            name: Kotlin Architect
            slug: kotlin-arch
            description: >
              Designs idiomatic Jetpack Compose and Room
              modules with strict null safety.
            tags: [kotlin, compose, android]
            license: MIT
            compatibility: Claude / OpenRouter / AetherRouter
            ---

            # Kotlin Architecture Rules

            - Prefer immutable state flows.
            - Keep composables modular.
        """.trimIndent()

        val parsed = SkillMarkdownCodec.parseSkillMarkdown(raw, fileName = "SKILL.md")
        assertEquals("Kotlin Architect", parsed.name)
        assertEquals("kotlin-arch", parsed.slug)
        assertTrue(parsed.description.contains("Jetpack Compose"))
        assertEquals(listOf("kotlin", "compose", "android"), parsed.tags)
        assertTrue(parsed.extraFrontmatterYaml.contains("license: MIT"))
        assertTrue(parsed.instructionsMarkdown.contains("Prefer immutable state flows."))

        val serialized = SkillMarkdownCodec.toSkillMarkdown(parsed)
        val reparsed = SkillMarkdownCodec.parseSkillMarkdown(serialized, fileName = "kotlin-arch.skill.md")
        assertEquals(parsed.name, reparsed.name)
        assertEquals(parsed.slug, reparsed.slug)
        assertEquals(parsed.tags, reparsed.tags)
        assertTrue(reparsed.extraFrontmatterYaml.contains("license: MIT"))
        assertEquals(parsed.instructionsMarkdown, reparsed.instructionsMarkdown)
    }

    @Test
    fun `plain markdown fallback extracts H1 title or filename when frontmatter is absent`() {
        val withHeading = """
            # SQL Query Optimizer

            Analyze execution plans and suggest covering indexes.
        """.trimIndent()

        val parsedH1 = SkillMarkdownCodec.parseSkillMarkdown(withHeading, fileName = "notes.md")
        assertEquals("SQL Query Optimizer", parsedH1.name)
        assertEquals("sql-query-optimizer", parsedH1.slug)
        assertTrue(parsedH1.description.contains("execution plans"))

        val noHeading = "Always write concise executive bullet points with clear action items."
        val parsedFile = SkillMarkdownCodec.parseSkillMarkdown(noHeading, fileName = "exec_brief.md")
        assertEquals("Exec Brief", parsedFile.name)
        assertEquals("exec-brief", parsedFile.slug)
    }

    @Test
    fun `ZIP skill pack imports SKILL md with sibling references, multi-skill packs, and rejects zip-slip`() {
        val zipBytes = buildZipBytes(
            mapOf(
                "__MACOSX/code-review/._SKILL.md" to "junk",
                "../../evil.md" to "# Malicious",
                "code-review/SKILL.md" to """
                    ---
                    name: Security Reviewer
                    slug: sec-review
                    description: Audits code for vulnerabilities.
                    tags: [security, audit]
                    ---

                    Review diffs for injection and auth bugs.
                """.trimIndent(),
                "code-review/references/owasp.md" to "## OWASP Top 10\nValidate every boundary.",
                "writer/SKILL.md" to """
                    ---
                    name: Sharp Copywriter
                    description: Tightens marketing drafts.
                    ---

                    Cut fluff and lead with benefits.
                """.trimIndent(),
            ),
        )

        val result = SkillMarkdownCodec.importFromBytes(
            bytes = zipBytes,
            fileName = "team-skills.zip",
            mimeType = "application/zip",
        ).getOrThrow()

        assertEquals(2, result.importedSkills.size)
        val secSkill = result.importedSkills.first { it.slug == "sec-review" }
        assertEquals(1, secSkill.bundledReferences.size)
        assertEquals("references/owasp.md", secSkill.bundledReferences.first().path)
        assertTrue(secSkill.bundledReferences.first().content.contains("OWASP Top 10"))
        assertTrue(result.importedSkills.any { it.slug == "sharp-copywriter" })
        assertTrue(result.warnings.any { it.contains("unsafe", ignoreCase = true) && it.contains("evil.md") })
    }

    @Test
    fun `inline slash resolution and active skills prompt block format cleanly`() {
        val skill = SkillDocument(
            id = "s-1",
            name = "Code Review",
            slug = "review",
            description = "Finds correctness bugs",
            instructionsMarkdown = "Inspect edge cases first.",
            bundledReferences = listOf(SkillReferenceDoc("references/check.md", "Check nullability.")),
        )

        val matched = SkillMarkdownCodec.resolveInlineSlashSkill("/review check this coroutine", listOf(skill))
        assertNotNull(matched)
        assertEquals("review", matched!!.first.slug)
        assertEquals("check this coroutine", matched.second)

        val unmatched = SkillMarkdownCodec.resolveInlineSlashSkill("/unknown hello", listOf(skill))
        assertNull(unmatched)

        val block = SkillMarkdownCodec.buildActiveSkillsSystemBlock(listOf(skill))
        assertTrue(block.contains("<active_skills>"))
        assertTrue(block.contains("slug=\"review\""))
        assertTrue(block.contains("Inspect edge cases first."))
        assertTrue(block.contains("Check nullability."))
    }

    @Test
    fun `skills encrypt in Room, clean up on delete, and round-trip through passphrase orvault backup`() = runTest {
        val repoA = VaultRepository(db, cryptoA, dummyApi)
        val exportA = ExportManager(context, cryptoA)
        val importB = ExportManager(context, cryptoB)

        val skill = SkillDocument(
            id = "skill-1",
            name = "Deep Debugger",
            slug = "deep-debug",
            description = "Root-cause failure analysis",
            instructionsMarkdown = "Reproduce before patching.",
            tags = listOf("debug", "reliability"),
            bundledReferences = listOf(SkillReferenceDoc("references/triage.md", "Capture stack traces.")),
            isGlobalDefault = true,
            sourceFileName = "deep-debug.skill.md",
        )
        repoA.upsertSkill(skill)

        val conv = Conversation(
            id = "conv-skills",
            title = "Skillful Chat",
            modelId = "anthropic/claude-sonnet-4",
            enabledSkillIds = listOf(skill.id),
            disabledGlobalSkillIds = emptyList(),
        )
        repoA.updateConversation(conv)

        val savedSkills = repoA.getSkillsOnce()
        assertEquals(1, savedSkills.size)
        assertEquals("Deep Debugger", savedSkills.first().name)
        assertEquals(1, savedSkills.first().bundledReferences.size)

        val payload = exportA.buildEncryptedVaultPayload(
            folders = emptyList(),
            conversations = listOf(conv),
            messages = emptyList(),
            skills = savedSkills,
            passphrase = "portable-skills-passphrase",
        )

        // Restore on a brand-new install with a different Keystore key
        val parsedBundle = importB.parseBackupContent(
            rawText = payload,
            fileName = "aether_v3_skills.orvault",
            mimeType = "application/octet-stream",
            passphrase = "portable-skills-passphrase",
        ).getOrThrow()

        assertEquals(1, parsedBundle.skills.size)
        assertEquals("deep-debug", parsedBundle.skills.first().slug)
        assertTrue(parsedBundle.skills.first().isGlobalDefault)
        assertEquals(listOf("skill-1"), parsedBundle.conversations.first().enabledSkillIds)

        val dbB = Room.inMemoryDatabaseBuilder(context, AetherDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repoB = VaultRepository(dbB, cryptoB, dummyApi)
            val summary = repoB.importVaultBundleWithSummary(parsedBundle)
            assertEquals(1, summary.skillsImported)
            assertEquals(1, repoB.getSkillsOnce().size)

            // Deleting a skill cleans up conversation skill ID overrides
            repoB.deleteSkill("skill-1")
            assertTrue(repoB.getSkillsOnce().isEmpty())
            val updatedConv = repoB.getConversation("conv-skills")
            assertNotNull(updatedConv)
            assertFalse(updatedConv!!.enabledSkillIds.contains("skill-1"))
        } finally {
            dbB.close()
        }
    }
}
