package nl.vdzon.softwarefactory.dashboard.models

data class GitHubControlMutation(
    val requestId: String,
    val action: String,
    val runId: Long? = null,
    val expectedAttempt: Int? = null,
    val prNumber: Int? = null,
    val expectedHeadSha: String? = null,
)
