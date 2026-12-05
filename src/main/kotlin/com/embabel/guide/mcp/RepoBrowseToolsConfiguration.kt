/*
 * Copyright 2026 The Project Contributors
 * SPDX-License-Identifier: Apache-2.0
 */

package com.embabel.guide.mcp

import com.embabel.agent.api.tool.ToolObject
import com.embabel.agent.mcpserver.McpExportToolCallbackPublisher
import com.embabel.agent.mcpserver.McpToolExport
import com.embabel.guide.GuideComposition
import com.embabel.guide.rag.DataManager
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/**
 * Publishes [RepoBrowseTools] to the MCP server.
 *
 * Embabel's MCP server does NOT export arbitrary Spring AI `ToolCallbackProvider` beans — it
 * collects [McpExportToolCallbackPublisher] beans and exports their callbacks. A
 * `MethodToolCallbackProvider` bean registers fine with Spring and is simply never published, which
 * is a silent failure: the application starts cleanly and `tools/list` just keeps returning the old
 * set. [McpToolExport.fromToolObject] is the supported route.
 *
 * Before this bean existed the server published only the RAG `docs_*` tools, so the repositories
 * declared in `references-*.yml` were reachable from the Guide chat agent but invisible to MCP
 * clients (Claude Code, Codex, opencode, Antigravity).
 *
 * Note [McpToolExport] also offers `fromLlmReferences`, which would export every reference's own
 * tools directly. That is deliberately not used here: it applies each reference's
 * `namingStrategy`, so every repository would contribute its own `<repo>_readFile`,
 * `<repo>_findFiles`, … — roughly six tool definitions per repository in every request's context.
 * The facade keeps that constant at four regardless of how many repositories are configured.
 */
@Configuration
class RepoBrowseToolsConfiguration {

    @Bean
    fun repoBrowseToolExport(dataManager: DataManager): McpExportToolCallbackPublisher =
        McpToolExport.fromToolObject(ToolObject(RepoBrowseTools(dataManager)))

    /** The `lore_skill` tool: a SKILL.md for this app, so a client can install a skill for Lore. */
    @Bean
    fun skillToolExport(guideComposition: GuideComposition): McpExportToolCallbackPublisher =
        McpToolExport.fromToolObject(ToolObject(SkillTool(guideComposition)))
}
