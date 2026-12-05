/*
 * Copyright 2026 The Project Contributors
 * SPDX-License-Identifier: Apache-2.0
 */

package com.embabel.guide.mcp

import com.embabel.agent.api.reference.LlmReference
import com.embabel.agent.tools.file.FileReadTools
import com.embabel.guide.rag.DataManager
import org.slf4j.LoggerFactory
import org.springframework.ai.tool.annotation.Tool
import org.springframework.ai.tool.annotation.ToolParam

/**
 * A facade over the repository references declared in `references-*.yml`, published as four MCP
 * tools regardless of how many repositories are configured.
 *
 * Why a facade rather than exposing each reference's own tools: [LlmReference.namingStrategy]
 * prefixes every tool with the sanitised reference name, so each repository would contribute
 * `<repo>_readFile`, `<repo>_findFiles`, `<repo>_listFiles`, `<repo>_fileCount`, `<repo>_fileSize`.
 * Fifteen repositories would then put ~90 tool definitions into every request's context. Taking the
 * repository as a *parameter* instead keeps the tool count constant as repositories are added.
 *
 * These are browse tools, not retrieval: they resolve globs and paths deterministically and never
 * compete with each other. Adding repositories here therefore costs nothing in RAG retrieval
 * quality — unlike `guide.repositories`, whose contents are embedded into the shared vector store
 * and do compete. Source-only repositories belong here; only prose worth embedding belongs there.
 */
class RepoBrowseTools(
    private val dataManager: DataManager,
) {

    private val logger = LoggerFactory.getLogger(RepoBrowseTools::class.java)

    /** Cap on returned paths. A broad glob over a large repository can otherwise blow the context. */
    private val maxResults = 200

    /** References that expose a file tree. Non-file references (e.g. API references) are skipped. */
    private fun browsable(): List<Pair<LlmReference, FileReadTools>> =
        dataManager.referencesForAllUsers().mapNotNull { ref ->
            (ref as? FileReadTools)?.let { ref to it }
        }

    /** Accepts either the reference name (`embabel-agent`) or its tool prefix (`embabel_agent`). */
    private fun resolve(repo: String): Pair<LlmReference, FileReadTools>? {
        val wanted = repo.trim()
        val normalised = wanted.replace(Regex("[^a-zA-Z0-9 ]"), "_").lowercase()
        return browsable().firstOrNull { (ref, _) ->
            ref.name.equals(wanted, ignoreCase = true) || ref.toolPrefix() == normalised
        }
    }

    private fun unknownRepo(repo: String): String =
        "Unknown repository '$repo'. Available: ${browsable().joinToString { it.first.name }}"

    /** findFiles returns absolute paths; readFile and listFiles take repository-relative ones. */
    private fun relativise(paths: List<String>, tools: FileReadTools): List<String> {
        val root = tools.root.trimEnd('/')
        return paths.map { it.removePrefix(root).trimStart('/') }
    }

    @Tool(
        name = "repo_list",
        description = "List the source repositories available for browsing, with a description of " +
                "each. Use this first to discover the repository names accepted by the other repo_ tools.",
    )
    fun repoList(): String {
        val repos = browsable()
        if (repos.isEmpty()) return "No browsable repositories are configured."
        return repos.joinToString("\n\n") { (ref, _) ->
            "${ref.name}\n  ${ref.description.trim().replace("\n", "\n  ")}"
        }
    }

    @Tool(
        name = "repo_findFiles",
        description = "Find files in a repository by glob pattern (e.g. '**/ProcessOptions.kt' or " +
                "'**/*.kt'). Returns repository-relative paths that can be passed straight to repo_readFile.",
    )
    fun repoFindFiles(
        @ToolParam(description = "Repository name, as returned by repo_list") repo: String,
        @ToolParam(description = "Glob pattern, e.g. '**/ProcessOptions.kt'") glob: String,
    ): String {
        val (ref, tools) = resolve(repo) ?: return unknownRepo(repo)
        return try {
            val found = relativise(tools.findFiles(glob), tools)
            when {
                found.isEmpty() -> "No files in ${ref.name} match '$glob'."
                found.size > maxResults ->
                    found.take(maxResults).joinToString("\n") +
                            "\n\n(${found.size} matches, showing first $maxResults. Narrow the glob.)"

                else -> found.joinToString("\n")
            }
        } catch (t: Throwable) {
            logger.warn("findFiles failed for repo={} glob={}", ref.name, glob, t)
            "Error searching ${ref.name} for '$glob': ${t.message}"
        }
    }

    @Tool(
        name = "repo_readFile",
        description = "Read a file from a repository. The path is repository-relative, as returned " +
                "by repo_findFiles or repo_listFiles.",
    )
    fun repoReadFile(
        @ToolParam(description = "Repository name, as returned by repo_list") repo: String,
        @ToolParam(description = "Repository-relative file path") path: String,
    ): String {
        val (ref, tools) = resolve(repo) ?: return unknownRepo(repo)
        return try {
            tools.readFile(path)
        } catch (t: Throwable) {
            logger.warn("readFile failed for repo={} path={}", ref.name, path, t)
            "Could not read '$path' from ${ref.name}: ${t.message}. " +
                    "Use repo_findFiles to locate the correct path."
        }
    }

    @Tool(
        name = "repo_listFiles",
        description = "List the files and directories at a path within a repository. Entries are " +
                "prefixed 'f:' for file and 'd:' for directory. Use an empty path for the repository root.",
    )
    fun repoListFiles(
        @ToolParam(description = "Repository name, as returned by repo_list") repo: String,
        @ToolParam(description = "Repository-relative directory path; empty string for the root") path: String,
    ): String {
        val (ref, tools) = resolve(repo) ?: return unknownRepo(repo)
        return try {
            val entries = tools.listFiles(path)
            if (entries.isEmpty()) "Nothing at '$path' in ${ref.name}."
            else entries.take(maxResults).joinToString("\n") +
                    if (entries.size > maxResults) "\n\n(${entries.size} entries, showing first $maxResults.)" else ""
        } catch (t: Throwable) {
            logger.warn("listFiles failed for repo={} path={}", ref.name, path, t)
            "Could not list '$path' in ${ref.name}: ${t.message}"
        }
    }
}
