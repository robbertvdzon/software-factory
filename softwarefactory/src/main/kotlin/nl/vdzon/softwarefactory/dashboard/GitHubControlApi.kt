package nl.vdzon.softwarefactory.dashboard

import com.fasterxml.jackson.databind.JsonNode
import nl.vdzon.softwarefactory.dashboard.models.GitHubControlMutation

/** Gerichte GitHub-acties onder bestaande dashboardauth. Geen tokenexport of algemene URL-proxy. */
interface GitHubControlApi {
    fun read(project: String, kind: String, id: Long?): JsonNode
    fun mutate(project: String, action: GitHubControlMutation): JsonNode
}
