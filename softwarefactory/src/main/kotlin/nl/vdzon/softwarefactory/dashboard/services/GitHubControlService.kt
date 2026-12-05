package nl.vdzon.softwarefactory.dashboard.services

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import nl.vdzon.softwarefactory.config.FactorySecrets
import nl.vdzon.softwarefactory.config.ProjectMergePolicy
import nl.vdzon.softwarefactory.dashboard.GitHubControlApi
import nl.vdzon.softwarefactory.dashboard.models.GitHubControlMutation
import nl.vdzon.softwarefactory.github.GitHubApi
import nl.vdzon.softwarefactory.github.PullRequestChecksResult
import org.springframework.stereotype.Service
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

@Service
class GitHubControlService(private val secrets: FactorySecrets, private val mergePolicy: ProjectMergePolicy,
    private val github: GitHubApi, private val http: HttpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).followRedirects(HttpClient.Redirect.NEVER).build()) : GitHubControlApi {
    private val mapper = jacksonObjectMapper()
    private val projects = javaClass.getResourceAsStream("/assistant-github-projects.json")!!.use { mapper.readTree(it).path("projects") }
    fun repository(project: String): String {
        require(project.matches(Regex("[a-zA-Z0-9_-]{1,120}")))
        return projects.path(project).asText().also { require(it.matches(Regex("robbertvdzon/[A-Za-z0-9_.-]+"))) { "Project niet vrijgegeven voor GitHub-bediening" } }
    }
    private fun call(method: String, slug: String, path: String): JsonNode {
        check(secrets.githubToken.isNotBlank()) { "GitHub niet aangesloten" }
        val request = HttpRequest.newBuilder(URI("https://api.github.com/repos/$slug/$path")).timeout(Duration.ofSeconds(20))
            .header("Accept", "application/vnd.github+json").header("Authorization", "Bearer ${secrets.githubToken}")
            .header("X-GitHub-Api-Version", "2022-11-28").method(method, HttpRequest.BodyPublishers.noBody()).build()
        val response = http.send(request, HttpResponse.BodyHandlers.ofInputStream())
        val bytes = response.body().use { it.readNBytes(2_000_001) }
        check(response.statusCode() in 200..299 && bytes.size <= 2_000_000) { "GitHub-actie niet bevestigd (HTTP ${response.statusCode()}); lees eerst de toestand" }
        return if(bytes.isEmpty()) mapper.createObjectNode() else mapper.readTree(bytes)
    }
    private fun selected(root: JsonNode, vararg fields: String): JsonNode = mapper.createObjectNode().also { out -> fields.forEach { field -> if(root.has(field)) out.set<JsonNode>(field, root.path(field)) } }
    fun runView(root: JsonNode): JsonNode = selected(root, "id", "name", "status", "conclusion", "head_branch", "head_sha", "run_attempt", "event", "html_url", "created_at", "updated_at")
    private fun prView(root: JsonNode): JsonNode = selected(root, "number", "title", "state", "draft", "merged", "mergeable", "mergeable_state", "html_url", "updated_at").also {
        (it as com.fasterxml.jackson.databind.node.ObjectNode).put("headSha", root.path("head").path("sha").asText()).put("baseBranch", root.path("base").path("ref").asText())
    }
    override fun read(project: String, kind: String, id: Long?): JsonNode {
        val repo = repository(project)
        require(id == null || id > 0)
        return when(kind) {
            "workflows" -> mapper.valueToTree(call("GET", repo, "actions/workflows?per_page=100").path("workflows").map { selected(it,"id","name","path","state","html_url") })
            "runs" -> if(id == null) mapper.valueToTree(call("GET", repo, "actions/runs?per_page=25").path("workflow_runs").map(::runView)) else runView(call("GET",repo,"actions/runs/$id"))
            "jobs" -> { require(id != null); mapper.valueToTree(call("GET",repo,"actions/runs/$id/jobs?per_page=100").path("jobs").map { selected(it,"id","name","status","conclusion","started_at","completed_at","html_url","steps") }) }
            "pulls" -> if(id == null) mapper.valueToTree(call("GET",repo,"pulls?state=open&per_page=50").map(::prView)) else prView(call("GET",repo,"pulls/$id"))
            else -> error("Onbekende GitHub-leesactie")
        }
    }
    override fun mutate(project: String, action: GitHubControlMutation): JsonNode {
        val repo = repository(project)
        require(action.requestId.matches(Regex("[A-Za-z0-9_-]{1,120}")))
        when(action.action) {
            "rerun", "rerun_failed", "cancel" -> {
                val id = action.runId?.also { require(it > 0) } ?: error("runId vereist")
                val current = call("GET",repo,"actions/runs/$id")
                require(action.expectedAttempt != null && action.expectedAttempt > 0 && current.path("run_attempt").asInt() == action.expectedAttempt) { "Runpoging gewijzigd; lees opnieuw" }
                if(action.action == "cancel") require(current.path("status").asText() != "completed") { "Run al afgerond" }
                else require(current.path("status").asText() == "completed") { "Run nog niet afgerond" }
                val operation = when(action.action) { "rerun_failed" -> "rerun-failed-jobs"; else -> action.action }
                call("POST",repo,"actions/runs/$id/$operation")
            }
            "merge" -> {
                val number = action.prNumber?.also { require(it > 0) } ?: error("PR-nummer vereist")
                val expected = action.expectedHeadSha?.also { require(it.matches(Regex("[a-f0-9]{40}"))) } ?: error("Volledige verwachte HEAD-SHA vereist")
                val required = mergePolicy.requiredChecksForRepo("https://github.com/$repo.git")
                require(required.isNotEmpty()) { "Geen expliciete mergechecks ingericht voor dit project" }
                val current = call("GET",repo,"pulls/$number")
                require(current.path("state").asText() == "open" && !current.path("draft").asBoolean() && current.path("head").path("sha").asText() == expected) { "PR niet actueel of niet gereed" }
                val checks = github.requiredChecks("https://github.com/$repo.git", number, required)
                check(checks is PullRequestChecksResult.Ready && checks.verifiedHeadSha == expected) { "Verplichte checks niet groen op exact de getoonde HEAD" }
                github.mergePullRequest("https://github.com/$repo.git",number,expected)
            }
            else -> error("GitHub-mutatie niet ondersteund")
        }
        return mapper.valueToTree(mapOf("accepted" to true,"project" to project,"action" to action.action,"requestId" to action.requestId,
            "note" to "Ontvangst; lees daadwerkelijke GitHub-status. Herhaal bij onzekerheid niet met een nieuwe requestId."))
    }
}
