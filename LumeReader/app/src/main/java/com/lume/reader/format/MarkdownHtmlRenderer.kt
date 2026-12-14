package com.lume.reader.format

import org.commonmark.Extension
import org.commonmark.ext.autolink.AutolinkExtension
import org.commonmark.ext.footnotes.FootnotesExtension
import org.commonmark.ext.gfm.strikethrough.StrikethroughExtension
import org.commonmark.ext.gfm.tables.TablesExtension
import org.commonmark.ext.task.list.items.TaskListItemsExtension
import org.commonmark.parser.Parser
import org.commonmark.renderer.html.HtmlRenderer

/** HTML rendering for CommonMark/GFM, raw HTML and static inline SVG. */
object MarkdownHtmlRenderer {
    private val extensions: List<Extension> = listOf(
        TablesExtension.create(),
        StrikethroughExtension.create(),
        AutolinkExtension.create(),
        FootnotesExtension.create(),
        TaskListItemsExtension.create(),
    )
    private val parser by lazy { Parser.builder().extensions(extensions).build() }
    private val renderer by lazy {
        HtmlRenderer.builder().extensions(extensions).escapeHtml(false).sanitizeUrls(true).build()
    }

    fun render(source: String, foreground: String, background: String, accent: String, muted: String): String {
        val body = renderer.render(parser.parse(source))
        val alerts = body.replace(
            Regex("""<blockquote>\\s*<p>\\[!(NOTE|TIP|IMPORTANT|WARNING|CAUTION)]</p>""", RegexOption.IGNORE_CASE)
        ) { match -> """<blockquote class="alert alert-${match.groupValues[1].lowercase()}">""" }
        return """<!doctype html>
<html lang="zh-CN"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1">
<style>
*{box-sizing:border-box}html,body{margin:0;padding:0;background:$background;color:$foreground}
body{font-family:serif;font-size:18px;line-height:1.82;overflow-wrap:anywhere;padding:18px 18px 40px}
h1,h2,h3,h4,h5,h6{line-height:1.35;margin:1.45em 0 .65em;font-weight:650}
h1{font-size:1.7em}h2{font-size:1.48em}h3{font-size:1.28em}h4{font-size:1.12em}
p{margin:.65em 0 1em}a{color:$accent;text-decoration:underline}
strong{font-weight:700}del{text-decoration:line-through}
hr{border:0;border-top:1px solid $muted;opacity:.45;margin:1.7em 0}
blockquote{margin:1em 0;padding:.15em 0 .15em 1em;border-left:3px solid $accent;color:$muted}
blockquote blockquote{margin:.5em 0}
.alert{border-left-width:4px;border-radius:6px;padding:.55em .8em;background:rgba(127,127,127,.08)}
.alert-note{border-color:#3b82f6}.alert-tip{border-color:#10b981}.alert-important{border-color:#8b5cf6}.alert-warning{border-color:#f59e0b}.alert-caution{border-color:#ef4444}
ul,ol{padding-left:1.55em;margin:.55em 0 1em}li{padding-left:.15em;margin:.25em 0}
input[type=checkbox]{width:1em;height:1em;vertical-align:middle}
pre{white-space:pre;overflow-x:auto;padding:12px;border-radius:9px;background:rgba(127,127,127,.13);font-size:.82em;line-height:1.55}
code{font-family:monospace;font-size:.88em;background:rgba(127,127,127,.13);border-radius:4px;padding:.08em .25em}
pre code{background:transparent;padding:0}
table{border-collapse:collapse;width:100%;display:block;overflow-x:auto;margin:1em 0;font-size:.88em}
th,td{border:1px solid rgba(127,127,127,.35);padding:7px 9px;min-width:76px}th{background:rgba(127,127,127,.12)}
img,svg{max-width:100%;height:auto}svg{display:block;margin:1em auto}
details{border:1px solid rgba(127,127,127,.3);border-radius:8px;padding:.7em .9em;margin:1em 0}
summary{cursor:pointer;font-weight:650}sup,sub{line-height:0}
mark{background:#fef08a;color:#422006;padding:0 .12em}
kbd{border:1px solid rgba(127,127,127,.45);border-bottom-width:2px;border-radius:4px;padding:1px 5px;font:.82em monospace}
.footnotes{border-top:1px solid rgba(127,127,127,.3);margin-top:2em;padding-top:1em;font-size:.88em}
</style></head><body>$alerts</body></html>"""
    }
}
