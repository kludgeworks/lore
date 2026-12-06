/*
 * Copyright 2024-2026 Embabel Software, Inc.
 * Modifications copyright 2026 The Project Contributors
 * SPDX-License-Identifier: Apache-2.0
 */

package com.embabel.guide.rag

import com.embabel.agent.rag.ingestion.ContentFetcher
import com.embabel.agent.rag.ingestion.DirectoryParsingConfig
import com.embabel.agent.rag.ingestion.DirectoryParsingResult
import com.embabel.agent.rag.ingestion.HierarchicalContentReader
import com.embabel.agent.rag.model.DefaultMaterializedContainerSection
import com.embabel.agent.rag.model.LeafSection
import com.embabel.agent.rag.model.MaterializedDocument
import com.embabel.agent.rag.model.NavigableDocument
import com.embabel.agent.rag.model.NavigableSection
import java.net.URI
import com.embabel.agent.tools.file.FileReadTools
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID

/**
 * Reads the pages of [sites] from the markdown beside each ([MarkdownSiblingFetcher]) with [SiteMarkdown], and
 * everything else with [delegate]. In a directory (such as the books pack's), [delegate] finds the files and
 * [SiteMarkdown] reads the markdown ones: [delegate] takes the `---` that opens front matter as the title.
 *
 * A stopgap until embabel-agent's markdown parser reads headings only outside code and takes a heading's `{#id}`
 * as its section's anchor (embabel/embabel-agent#2221): then the sites can go back through [delegate].
 */
class SiteMarkdownReader(
    private val sites: List<SiteConfig>,
    private val fetcher: ContentFetcher,
    private val delegate: HierarchicalContentReader,
) : HierarchicalContentReader by delegate {

    override fun parseUrl(url: String): NavigableDocument =
        if (sites.any { it.ingests(url) }) {
            SiteMarkdown.parse(fetcher.fetch(URI(url)).content.toString(StandardCharsets.UTF_8), url)
        } else {
            delegate.parseUrl(url)
        }

    override fun parseFromDirectory(fileTools: FileReadTools, config: DirectoryParsingConfig): DirectoryParsingResult {
        val result = delegate.parseFromDirectory(fileTools, config)
        return result.copy(contentRoots = result.contentRoots.map { root ->
            val uri = URI(root.uri)
            if (uri.scheme == "file" && MARKDOWN.containsMatchIn(uri.path)) {
                SiteMarkdown.parse(Files.readString(Path.of(uri)), root.uri)
            } else {
                root
            }
        })
    }

    private companion object {
        val MARKDOWN = Regex("""\.(md|markdown)$""", RegexOption.IGNORE_CASE)
    }
}

/**
 * Markdown to a document of sections, as embabel-agent's markdown parser makes them, with three differences:
 * - YAML front matter at the top of the page (`---` to `---`), which the site renders as page metadata, is not
 *   content, and its `title:` is the document's title;
 * - a line inside fenced code is content, never a heading, though it starts with `#`;
 * - a heading's trailing `{#id}`, as the sites write the anchor the page gives it, leaves the title and becomes
 *   the fragment of the section's URI. A section without one has the URI of the nearest section above it that
 *   has one (a site anchors headings to level 3 at most), or else the page's.
 */
object SiteMarkdown {

    private val FENCE = Regex("""^ {0,3}(`{3,}|~{3,})""")
    private val HEADING = Regex("""^(#{1,6})(?:\s+(.*?))?\s*$""")
    private val FRONT_MATTER_TITLE = Regex("""^title:\s*(.*?)\s*$""")
    private val ANCHOR = Regex("""^(.*?)\s*\{#([^\s{}]+)\}$""")

    private class Heading(val level: Int, val title: String, val anchor: String?)

    fun parse(markdown: String, uri: String): MaterializedDocument {
        val rootId = UUID.randomUUID().toString()
        val leaves = mutableListOf<LeafSection>()
        val parents = mutableMapOf<Int, LeafSection>() // level -> the latest section at that level
        val metadata = mapOf("Content-Type-Hint" to "text/markdown")

        var heading: Heading? = null
        var sectionId = ""
        var parent: LeafSection? = null
        val text = StringBuilder()
        var fence: String? = null

        fun close() {
            val current = heading ?: return
            val sectionUri = current.anchor?.let { withFragment(uri, it) } ?: parent?.uri ?: uri
            val leaf = LeafSection(
                id = sectionId,
                uri = sectionUri,
                title = current.title,
                text = text.toString().trim(),
                parentId = parent?.id ?: rootId,
                metadata = metadata + mapOf(
                    "root_document_id" to rootId,
                    "container_section_id" to (parent?.id ?: rootId),
                    "leaf_section_id" to sectionId,
                ),
            )
            leaves += leaf
            parents[current.level] = leaf
            parents.keys.filter { it > current.level }.forEach(parents::remove)
        }

        for (line in withoutFrontMatter(markdown.lines())) {
            val opening = FENCE.find(line)?.groupValues?.get(1)
            val match = if (fence == null && opening == null) HEADING.matchEntire(line) else null
            when {
                fence != null -> {
                    if (opening != null && opening[0] == fence!![0] && opening.length >= fence!!.length) fence = null
                    text.appendLine(line)
                }
                opening != null -> {
                    fence = opening
                    text.appendLine(line)
                }
                match != null -> {
                    close()
                    val level = match.groupValues[1].length
                    val raw = match.groupValues[2]
                    val anchored = ANCHOR.matchEntire(raw)
                    heading = Heading(
                        level,
                        anchored?.groupValues?.get(1) ?: raw,
                        anchored?.groupValues?.get(2),
                    )
                    sectionId = UUID.randomUUID().toString()
                    parent = (level - 1 downTo 1).firstNotNullOfOrNull { parents[it] }
                    text.clear()
                }
                heading != null && (line.isNotBlank() || text.isNotEmpty()) -> text.appendLine(line)
                heading == null && line.isNotBlank() -> {
                    // Text before the first heading: a section of its own, titled from the page.
                    heading = Heading(0, "", null)
                    sectionId = UUID.randomUUID().toString()
                    text.appendLine(line)
                }
            }
        }
        close()

        val title = frontMatterTitle(markdown.lines())
            ?: leaves.firstOrNull { it.title.isNotBlank() }?.title
            ?: "Document"
        return MaterializedDocument(
            id = rootId,
            uri = uri,
            title = title,
            children = hierarchy(leaves.map { if (it.title.isBlank()) it.copy(title = title) else it }, rootId),
            metadata = metadata,
        )
    }

    /** [lines] without the YAML front matter that opens them, if they open with a closed block. */
    fun withoutFrontMatter(lines: List<String>): List<String> {
        if (lines.firstOrNull()?.removePrefix("\uFEFF")?.trimEnd() != "---") return lines
        val end = lines.drop(1).indexOfFirst { it.trimEnd() == "---" || it.trimEnd() == "..." }
        return if (end < 0) lines else lines.drop(end + 2)
    }

    /** The `title:` of the front matter that opens [lines], without quotes, if it has one. */
    fun frontMatterTitle(lines: List<String>): String? {
        val frontMatter = lines.size - withoutFrontMatter(lines).size
        if (frontMatter == 0) return null
        return lines.subList(1, frontMatter - 1)
            .firstNotNullOfOrNull { FRONT_MATTER_TITLE.matchEntire(it)?.groupValues?.get(1) }
            ?.removeSurrounding("\"")?.removeSurrounding("'")
            ?.takeIf { it.isNotBlank() }
    }

    /** [uri] with [fragment] in place of any fragment it has. */
    fun withFragment(uri: String, fragment: String): String = uri.substringBefore('#') + "#" + fragment

    /**
     * Sections with children become containers, as embabel-agent's parser builds them; a container's own text
     * goes first, as a leaf of its own.
     */
    private fun hierarchy(leaves: List<LeafSection>, rootId: String): List<NavigableSection> {
        val byParent = leaves.groupBy { it.parentId }

        fun build(leaf: LeafSection): NavigableSection {
            val children = byParent[leaf.id] ?: return leaf
            val preamble = if (leaf.text.isBlank()) emptyList() else listOf(
                leaf.copy(
                    id = "${leaf.id}_preamble",
                    parentId = leaf.id,
                    metadata = leaf.metadata + ("leaf_section_id" to "${leaf.id}_preamble"),
                )
            )
            return DefaultMaterializedContainerSection(
                id = leaf.id,
                uri = leaf.uri,
                title = leaf.title,
                children = preamble + children.map(::build),
                parentId = leaf.parentId,
                metadata = leaf.metadata,
            )
        }

        return byParent[rootId].orEmpty().map(::build)
    }
}
