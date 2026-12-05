package nl.vdzon.softwarefactory.dashboard.models

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import nl.vdzon.softwarefactory.core.contracts.TrackerIssue
import nl.vdzon.softwarefactory.core.contracts.TrackerIssueFields
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class AssistantStoriesPageTest {
    private fun issue(index: Int) = TrackerIssue(key = "hkh-autopilot-$index", summary = "s".repeat(900),
        description = "SECRET_DESCRIPTION".repeat(10000), status = "open",
        fields = TrackerIssueFields(targetRepo = null, aiPhase = null, aiTokenBudget = null,
            aiTokensUsed = null, agentStartedAt = null, paused = false, error = null), comments = emptyList())

    @Test
    fun `grote beschrijvingen ontbreken en elke key staat op precies een vervolgpagina`() {
        val data = StoriesPageData((1..61).map(::issue), emptyMap(), emptyList(), mergedStoryKeys = setOf("hkh-autopilot-1", "hkh-autopilot-61"))
        val first = AssistantStoriesPage.from(data, null)
        assertEquals(50, first.issues.size)
        val second = AssistantStoriesPage.from(data.copy(issues = data.issues.reversed()), first.nextCursor)
        assertEquals(11, second.issues.size)
        assertNull(second.nextCursor)
        assertEquals(data.issues.map { it.key }.toSet(), (first.issues + second.issues).map { it.key }.toSet())
        assertTrue(first.issues.all { it.summary.length == 500 })
        val json = jacksonObjectMapper().writeValueAsString(first)
        assertFalse(json.contains("SECRET_DESCRIPTION"))
        assertTrue(json.length < 50000)
        assertTrue(first.mergedStoryKeys.all { key -> first.issues.any { it.key == key } })
    }

    @Test
    fun `ongeldige cursor en gedeeltelijk mislukte bron worden niet als volledig overzicht getoond`() {
        val data = StoriesPageData(emptyList(), emptyMap(), emptyList())
        assertThrows(IllegalArgumentException::class.java) { AssistantStoriesPage.from(data, "../etc") }
        assertThrows(IllegalStateException::class.java) { AssistantStoriesPage.from(data.copy(errors = listOf("bron onbereikbaar")), null) }
    }
}
