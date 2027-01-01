package app.purecipes.adminportal

import app.purecipes.backend.db.RecipeDraftStatus
import kotlinx.html.FlowContent
import kotlinx.html.HTML
import kotlinx.html.a
import kotlinx.html.body
import kotlinx.html.div
import kotlinx.html.head
import kotlinx.html.header
import kotlinx.html.li
import kotlinx.html.link
import kotlinx.html.main
import kotlinx.html.meta
import kotlinx.html.nav
import kotlinx.html.script
import kotlinx.html.span
import kotlinx.html.strong
import kotlinx.html.style
import kotlinx.html.title
import kotlinx.html.ul
import kotlinx.html.unsafe

private const val PICO_CSS_URL = "https://cdn.jsdelivr.net/npm/@picocss/pico@2/css/pico.min.css"
private const val HTMX_JS_URL = "https://unpkg.com/htmx.org@2.0.4"
private const val UPLOADS_PATH_MARKER = "/uploads/recipes/"

data class AdminPortalNavItem(
	val id: String,
	val label: String,
	val href: String,
)

val defaultAdminPortalNavItems: List<AdminPortalNavItem> = listOf(
	AdminPortalNavItem(id = "drafts", label = "Review Queue", href = "/drafts"),
)

private val portalStyles = """
	:root { --pico-font-size: 92%; }
	.portal-shell { max-width: 1320px; margin: 0 auto; padding: 1rem 1.25rem 3rem; }
	.portal-nav { border-bottom: 1px solid var(--pico-muted-border-color); margin-bottom: 1.25rem; }
	.status-tabs { display: flex; flex-wrap: wrap; gap: 0.45rem; margin-bottom: 1rem; }
	.status-tab {
		display: inline-flex; align-items: center; gap: 0.4rem;
		padding: 0.35rem 0.7rem; border-radius: 999px;
		border: 1px solid var(--pico-muted-border-color);
		text-decoration: none; font-size: 0.85rem; color: var(--pico-color);
	}
	.status-tab.active {
		background: var(--pico-primary-background);
		border-color: var(--pico-primary-border);
		color: var(--pico-primary-inverse);
	}
	.badge {
		display: inline-block; padding: 0.15rem 0.5rem; border-radius: 999px;
		font-size: 0.75rem; font-weight: 600; letter-spacing: 0.02em;
	}
	.badge-raw { background: #e2e8f0; color: #1e293b; }
	.badge-ai { background: #dbeafe; color: #1d4ed8; }
	.badge-review { background: #fef3c7; color: #92400e; }
	.badge-approved { background: #dcfce7; color: #166534; }
	.badge-published { background: #d1fae5; color: #065f46; }
	.badge-rejected { background: #fee2e2; color: #991b1b; }
	.badge-warn { background: #ffedd5; color: #9a3412; }
	.filter-grid {
		display: grid; grid-template-columns: 2fr 1fr 1fr 1fr 1.35fr auto;
		gap: 0.75rem; align-items: end; margin-bottom: 1rem;
	}
	.filter-grid label, .filter-grid input, .filter-grid select, .filter-grid > button {
		margin-bottom: 0;
	}
	.sort-controls { display: flex; gap: 0.35rem; align-items: stretch; }
	.sort-controls select { margin-bottom: 0; flex: 1; min-width: 0; }
	.sort-dir-btn { width: 2.6rem; padding: 0; margin-bottom: 0; flex-shrink: 0; }
	.draft-thumb {
		width: 64px; height: 48px; object-fit: cover; border-radius: 6px;
		border: 1px solid var(--pico-muted-border-color);
	}
	.draft-thumb-empty {
		width: 64px; height: 48px; display: inline-flex; align-items: center; justify-content: center;
		border-radius: 6px; border: 1px dashed var(--pico-muted-border-color);
		font-size: 0.7rem; color: var(--pico-muted-color);
	}
	.muted-meta { font-size: 0.8rem; color: var(--pico-muted-color); }
	.pagination-bar {
		display: flex; justify-content: space-between; align-items: center;
		margin-top: 1rem; gap: 1rem;
	}
	.editor-header {
		display: flex; justify-content: space-between; align-items: flex-start;
		gap: 1rem; flex-wrap: wrap; margin-bottom: 1rem;
	}
	.action-bar { display: flex; gap: 0.5rem; flex-wrap: wrap; }
	.editor-grid {
		display: grid; grid-template-columns: minmax(0, 1.35fr) minmax(0, 1fr);
		gap: 1.25rem; align-items: start;
	}
	.editor-grid > * { min-width: 0; }
	.meta-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 0.65rem; }
	.metadata-note {
		font-size: 0.82rem; color: var(--pico-muted-color);
		background: var(--pico-card-sectioning-background-color);
		padding: 0.55rem 0.75rem; border-radius: 6px; margin: 0.75rem 0;
	}
	.checkbox-fieldset { margin: 0.75rem 0; padding: 0; border: 0; }
	.checkbox-fieldset legend { font-weight: 600; margin-bottom: 0.4rem; }
	.checkbox-grid {
		display: grid; grid-template-columns: repeat(3, minmax(0, 1fr));
		gap: 0.35rem 0.75rem;
	}
	.checkbox-grid label {
		display: flex; align-items: center; gap: 0.4rem;
		margin-bottom: 0; font-size: 0.85rem; cursor: pointer;
	}
	.queue-header {
		display: flex; justify-content: space-between; align-items: center;
		gap: 1rem; flex-wrap: wrap; margin-bottom: 0.75rem;
	}
	.preview-image {
		width: 100%; max-height: 360px; object-fit: cover; border-radius: 8px;
		border: 1px solid var(--pico-muted-border-color); margin-bottom: 0.75rem;
	}
	.notice {
		padding: 0.7rem 0.9rem; border-radius: 6px; margin-bottom: 1rem;
		font-weight: 500;
	}
	.notice-ok { background: #dcfce7; color: #166534; }
	.notice-err { background: #fee2e2; color: #991b1b; }
	.htmx-indicator { display: none; }
	.htmx-request .htmx-indicator, .htmx-request.htmx-indicator { display: block; }
	.loading-banner {
		padding: 0.7rem 0.9rem; border-radius: 6px; margin-bottom: 1rem;
		background: #eff6ff; color: #1e40af; border: 1px solid #bfdbfe;
		font-weight: 500;
	}
	.loading-banner progress { margin: 0.45rem 0 0; }
	.raw-panel { position: sticky; top: 1rem; min-width: 0; overflow-wrap: anywhere; }
	.compare-panel { margin-bottom: 1.25rem; }
	.compare-header {
		display: flex; justify-content: space-between; align-items: center;
		gap: 0.75rem; flex-wrap: wrap; margin-bottom: 0.65rem;
	}
	.compare-table { width: 100%; table-layout: fixed; margin-bottom: 0.75rem; font-size: 0.85rem; }
	.compare-table th, .compare-table td { vertical-align: top; padding: 0.4rem 0.55rem; word-wrap: break-word; }
	.compare-idx { width: 2.5rem; color: var(--pico-muted-color); text-align: right; }
	.compare-changed { background: #fffbeb; }
	.compare-group-row { background: var(--pico-card-sectioning-background-color); }
	.compare-table td.compare-group-cell {
		background: var(--pico-card-sectioning-background-color);
		padding-top: 0.9rem; padding-bottom: 0.45rem;
		text-align: center;
		font-weight: 700;
		letter-spacing: 0.01em;
	}
	.badge-sim-low { background: #dcfce7; color: #166534; }
	.badge-sim-mod { background: #fef3c7; color: #92400e; }
	.badge-sim-high { background: #fee2e2; color: #991b1b; }
	@media (max-width: 900px) {
		.filter-grid { grid-template-columns: 1fr 1fr; }
		.editor-grid { grid-template-columns: 1fr; }
		.meta-grid { grid-template-columns: 1fr 1fr; }
	}
""".trimIndent()

fun HTML.adminPortalPage(
	pageTitle: String,
	activeNavId: String = "drafts",
	navItems: List<AdminPortalNavItem> = defaultAdminPortalNavItems,
	content: FlowContent.() -> Unit,
) {
	head {
		meta(charset = "utf-8")
		meta(name = "viewport", content = "width=device-width, initial-scale=1")
		title { +"$pageTitle — Purecipes Admin Portal" }
		link(rel = "stylesheet", href = PICO_CSS_URL)
		script(src = HTMX_JS_URL) {}
		style { unsafe { raw(portalStyles) } }
	}
	body {
		div(classes = "portal-shell") {
			header(classes = "portal-nav") {
				nav {
					ul {
						li {
							strong {
								a(href = "/drafts") { +"Purecipes Admin Portal" }
							}
						}
					}
					ul {
						navItems.forEach { item ->
							li {
								val linkClasses = if (item.id == activeNavId) "contrast" else "secondary"
								a(href = item.href, classes = linkClasses) { +item.label }
							}
						}
					}
				}
			}
			main {
				content()
			}
		}
	}
}

fun FlowContent.statusBadge(status: RecipeDraftStatus) {
	val cssClass = when (status) {
		RecipeDraftStatus.RAW -> "badge badge-raw"
		RecipeDraftStatus.AI_GENERATED -> "badge badge-ai"
		RecipeDraftStatus.IN_REVIEW -> "badge badge-review"
		RecipeDraftStatus.APPROVED -> "badge badge-approved"
		RecipeDraftStatus.PUBLISHED -> "badge badge-published"
		RecipeDraftStatus.REJECTED -> "badge badge-rejected"
	}
	span(classes = cssClass) { +status.name }
}

fun resolvePortalImageUrl(rawUrl: String?): String? {
	val trimmed = rawUrl?.trim()?.takeIf(String::isNotBlank) ?: return null
	val markerIndex = trimmed.indexOf(UPLOADS_PATH_MARKER)
	return if (markerIndex >= 0) {
		trimmed.substring(markerIndex)
	} else {
		trimmed
	}
}
