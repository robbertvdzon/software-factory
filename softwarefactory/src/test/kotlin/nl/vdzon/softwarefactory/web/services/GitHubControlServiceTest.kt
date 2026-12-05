package nl.vdzon.softwarefactory.dashboard.services

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import nl.vdzon.softwarefactory.config.FactorySecrets
import nl.vdzon.softwarefactory.config.ProjectMergePolicy
import nl.vdzon.softwarefactory.dashboard.models.GitHubControlMutation
import nl.vdzon.softwarefactory.github.GitHubApi
import nl.vdzon.softwarefactory.github.PullRequestChecksResult
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.*
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse

class GitHubControlServiceTest {
    private val http = mock(HttpClient::class.java)
    private val policy = mock(ProjectMergePolicy::class.java)
    private val github = mock(GitHubApi::class.java)
    private val secrets = FactorySecrets(emptyList(),"test-token","","",null,loadedFrom="test")
    private val service = GitHubControlService(secrets,policy,github,http)
    @Suppress("UNCHECKED_CAST")
    private fun response(json: String) {
        val response = mock(HttpResponse::class.java) as HttpResponse<InputStream>
        `when`(response.statusCode()).thenReturn(200)
        `when`(response.body()).thenAnswer { ByteArrayInputStream(json.toByteArray()) }
        `when`(http.send(any(HttpRequest::class.java), any<HttpResponse.BodyHandler<InputStream>>())).thenAnswer { call ->
            val request = call.getArgument<HttpRequest>(0)
            assertEquals("api.github.com", request.uri().host)
            assertTrue(request.uri().path.startsWith("/repos/robbertvdzon/robberts-assistent/"))
            response
        }
    }
    @Test fun `onbekende projecten en padinjectie krijgen geen toegang tot githubcredential`() {
        for(project in listOf("../other", "someone/other", "unknown-project")) {
            assertThrows(IllegalArgumentException::class.java) { service.read(project,"runs",null) }
        }
        verifyNoInteractions(http)
    }
    @Test fun `pipelineantwoord geeft uitsluitend statusvelden terug`() {
        response("""{"workflow_runs":[{"id":42,"head_sha":"sha","status":"completed","conclusion":"success","run_attempt":2,"repository":{"secret":"never-return"},"head_commit":{"message":"never-return"}}]}""")
        val result = service.read("robberts-assistent","runs",null)
        assertEquals(42,result[0].path("id").asInt())
        assertEquals(2,result[0].path("run_attempt").asInt())
        assertFalse(result.toString().contains("never-return"))
    }
    @Test fun `oude runpoging wordt niet opnieuw gestart`() {
        response("""{"id":42,"status":"completed","run_attempt":2}""")
        assertThrows(IllegalArgumentException::class.java) { service.mutate("robberts-assistent",GitHubControlMutation("once","rerun",runId=42,expectedAttempt=1)) }
        verify(http,times(1)).send(any(HttpRequest::class.java), any<HttpResponse.BodyHandler<InputStream>>())
    }
    @Test fun `merge weigert controles die bij een andere head horen`() {
        val expected = "a".repeat(40)
        response("""{"state":"open","draft":false,"head":{"sha":"$expected"}}""")
        `when`(policy.requiredChecksForRepo("https://github.com/robbertvdzon/robberts-assistent.git")).thenReturn(setOf("verify"))
        `when`(github.requiredChecks("https://github.com/robbertvdzon/robberts-assistent.git",12,setOf("verify"))).thenReturn(PullRequestChecksResult.Ready("b".repeat(40),emptyList()))
        assertThrows(IllegalStateException::class.java) { service.mutate("robberts-assistent",GitHubControlMutation("merge-once","merge",prNumber=12,expectedHeadSha=expected)) }
        verify(github,never()).mergePullRequest(anyString(),anyInt(),anyString())
    }
}
