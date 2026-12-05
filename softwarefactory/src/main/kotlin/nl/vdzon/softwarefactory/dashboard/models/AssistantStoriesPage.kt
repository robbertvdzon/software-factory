package nl.vdzon.softwarefactory.dashboard.models

/** Kleine storypagina: geen beschrijvingen, comments, prompts of volledige dashboarddata. */
data class AssistantStoriesPage(val issues: List<AssistantStory>, val mergedStoryKeys: Set<String>, val nextCursor: String?) {
    companion object {
        fun from(data: StoriesPageData, after: String?): AssistantStoriesPage {
            require(after == null || after.matches(Regex("[A-Za-z][A-Za-z0-9_-]{0,80}-[0-9]{1,12}")))
            check(data.errors.isEmpty()) { "Storyoverzicht tijdelijk niet volledig beschikbaar" }
            val selected = data.issues.asSequence().filter { it.issueType.name == "STORY" && (after == null || it.key > after) }
                .sortedBy { it.key }.take(51).toList()
            val page = selected.take(50)
            val keys = page.map { it.key }.toSet()
            return AssistantStoriesPage(page.map { issue -> AssistantStory(issue.key, issue.summary.take(500), issue.status.take(100),
                AssistantStoryFields(issue.fields.storyPhase?.take(100), issue.fields.paused, issue.fields.error?.take(1000), issue.fields.repo?.take(500))) },
                data.mergedStoryKeys.intersect(keys), page.lastOrNull()?.key?.takeIf { selected.size > 50 })
        }
    }
}
data class AssistantStory(val key: String, val summary: String, val status: String, val fields: AssistantStoryFields, val issueType: String = "STORY")
data class AssistantStoryFields(val storyPhase: String?, val paused: Boolean, val error: String?, val repo: String?)
