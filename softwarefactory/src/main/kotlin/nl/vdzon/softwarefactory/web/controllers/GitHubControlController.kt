package nl.vdzon.softwarefactory.web.controllers

import nl.vdzon.softwarefactory.dashboard.GitHubControlApi
import nl.vdzon.softwarefactory.dashboard.models.GitHubControlMutation
import org.springframework.http.CacheControl
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

/** Gewone dashboardauth via bestaande interceptor; geen credentials naar de assistent exporteren. */
@RestController
@RequestMapping("/api/v1/github-control")
class GitHubControlController(private val github: GitHubControlApi) {
    @GetMapping("/{project}/{kind}")
    fun read(@PathVariable project: String, @PathVariable kind: String) = ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(github.read(project,kind,null))
    @GetMapping("/{project}/{kind}/{id}")
    fun detail(@PathVariable project: String, @PathVariable kind: String, @PathVariable id: Long) = ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(github.read(project,kind,id))
    @PostMapping("/{project}/actions")
    fun action(@PathVariable project: String, @RequestBody action: GitHubControlMutation) = ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(github.mutate(project,action))
}
