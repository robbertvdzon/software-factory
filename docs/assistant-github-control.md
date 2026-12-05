# GitHub-bediening vanuit Robberts assistent

De gewone dashboard-API heeft een begrensde GitHub-facade onder `/api/v1/github-control`.
De bestaande Google-/sessieauthenticatie en dashboardinterceptor blijven verplicht.
De bestaande GitHubcredential blijft uitsluitend in Software Factory. Geen tokenexport,
algemene HTTP-proxy, shellcommando of extra model in de route.

`assistant-github-projects.json` is een versievaste subset van de centrale infrastructuurcatalogus.
Alleen expliciete aliassen met een `robbertvdzon/...`-repository zijn toegestaan. Het script
`robberts-infrastructure/assistant-catalog/sync_backend.py --check` controleert deze kopie.

GET `/{project}/workflows`, `/{project}/runs`, `/{project}/runs/{id}`, `/{project}/jobs/{runId}`,
`/{project}/pulls` en `/{project}/pulls/{number}` geven gefilterde statusvelden terug. Selecties
zijn begrensd (100 workflows, 25 recente runs, 100 jobs, 50 open PR's), geen volledige historie.
Geen ruwe logregels, repositorycredentials, commitberichten of verborgen tooluitvoer.

POST `/{project}/actions` ondersteunt:

- `rerun` / `rerun_failed` / `cancel`: expliciet runId en laatst gelezen expectedAttempt;
  herstart alleen na afronding, annuleren uitsluitend zolang niet afgerond. Dit kan bestaande
  build-/deployworkflows starten. De actuele GitHub-status blijft de waarheidsbron.
- `merge`: expliciet prNumber en volledige expectedHeadSha, geen concept-PR en niet-lege
  bestaande project-mergepolicy. Alle verplichte checks moeten Ready zijn op exact die HEAD.
  De bestaande GitHubApi-merger geeft de verwachte SHA atomisch aan GitHub door.
  Onbekende projecten zonder mergechecks krijgen geen permissieve fallback.

De assistent gebruikt voor al deze mutaties haar duurzame MCP-idempotentieclaims, ook vanuit
de eigen app-chat. Deze gewone SF-REST-facade echoot requestId maar bewaart zelf geen tweede
mutatielog. Een HTTP-ontvangst bewijst geen afgeronde pipeline/merge/deployment. Bij onzekere
uitkomst eerst de bestaande toestand lezen; nooit automatisch met een nieuwe requestId herhalen.
De upstream API kan run_attempt niet atomisch met een cancel/rerun vergelijken; de voorcontrole
weert bekende verouderde pogingen, maar is geen algemene compare-and-swap-garantie.

Verificatie: gerichte tests voor pad-/projectafwijzing vóór credentialgebruik, gefilterde uitvoer,
verouderde runpoging en HEAD-wijziging vóór merge. Volledige `mvn verify` incl. Modulith-
architectuur, module-API-conventies en PostgreSQL/Testcontainers op 5 december 2026 groen.
Er zijn voor deze bouwtest geen echte GitHub-runs herstart of PR's via de nieuwe API gemerged.
Live normale login/lees-API volgt na deployment; write-gates worden zonder productieactie getest.

## Begrensde storylijst voor de assistent

`GET /api/v1/stories/assistant-page?after=SF-123` gebruikt dezelfde normale dashboardauthenticatie.
Maximaal 50 compacte stories, lexicografisch op onveranderlijke key; `nextCursor` is de laatste
key wanneer een volgende pagina bestaat. Beschrijvingen, comments en dashboardbijlagen ontbreken
bewust; de bestaande storydetailroute blijft beschikbaar. Nieuwe keys vóór de cursor verschijnen
bij een nieuwe lezing vanaf pagina één. Geen schrijf- of AI-aanroep en geen wijziging aan de frontendlijst.
