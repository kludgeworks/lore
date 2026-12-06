/*
 * Copyright 2024-2026 Embabel Software, Inc.
 * Modifications copyright 2026 The Project Contributors
 * SPDX-License-Identifier: Apache-2.0
 */

package com.embabel.guide

import com.embabel.agent.rag.ingestion.ContentChunker
import com.embabel.agent.rag.ingestion.FetchRoute
import com.embabel.common.util.StringTransformer
import com.embabel.guide.rag.SiteConfig
import jakarta.validation.Valid
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.boot.context.properties.NestedConfigurationProperty
import org.springframework.boot.context.properties.bind.DefaultValue
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.validation.annotation.Validated
import java.nio.file.Path

/**
 * Describes the active knowledge base to MCP clients: the docs tool description and the
 * `guide://about` resource.
 *
 * @param name          short name of the domain, e.g. "Embabel" or "Domain-Driven Design & Spring Modulith"
 * @param description    short descriptor, e.g. "a powerful agent framework for the JVM"
 * @param references     bullet points describing the key references/tools available for this domain
 * @param toolGuidance   optional guidance on how to use the docs_ and repo_ tools for this domain
 */
data class DomainConfig(
    @field:NotBlank(message = "domain.name must not be blank")
    val name: String,
    @field:NotBlank(message = "domain.description must not be blank")
    val description: String,
    val references: List<String> = emptyList(),
    val toolGuidance: String? = null,
)

/**
 * A reusable slice of knowledge, bound from `guide.packs.<name>`. Each pack lives in its own
 * profile file (`application-pack-<name>.yml`) and writes only under its own key, so Spring Boot
 * merges the active packs into one map instead of letting one profile's lists replace another's.
 * [GuideComposition] joins the active packs' lists.
 *
 * @param urls           web pages to ingest
 * @param sites          sites ingested page by page, each page under its own URL (see [SiteConfig])
 * @param repositories   Git repositories to clone and ingest
 * @param directories    local directories to ingest (full tree); absolute, `~/...` or relative to user.dir
 * @param referencesFile classpath YML of code-browsing references (the `repo_` tools), if any
 * @param about          bullets describing the pack's key sources, shown in `guide://about`
 */
data class PackConfig(
    val urls: List<String> = emptyList(),
    val sites: List<SiteConfig> = emptyList(),
    val repositories: List<RepositoryConfig> = emptyList(),
    val directories: List<String> = emptyList(),
    val referencesFile: String? = null,
    val about: List<String> = emptyList(),
)

/**
 * Configuration for a Git repository to ingest.
 */
data class RepositoryConfig(
    val url: String,
    val tag: String? = null,
    val description: String? = null,
    val fqn: String? = null
)

/**
 * The scheduled refresh: while Lore runs, it reads the pages of the active packs again and writes those
 * whose text changed at its source (see `ContentRefreshJob`).
 *
 * @param cron when the refresh runs: a Spring cron expression (second, minute, hour, day of month, month,
 *             day of week), or `-` ([Scheduled.CRON_DISABLED]) for no refresh. Not set means no refresh.
 */
data class RefreshConfig(
    @field:ValidCron
    val cron: String = Scheduled.CRON_DISABLED,
)

/**
 * How ingestion runs the embedding model (see `PooledEmbeddingService`).
 *
 * @param sessions   the ONNX sessions that embed at once, which share the processors. Ingestion also reads
 *                   this many pages at once. Each session holds its own copy of the model in memory.
 * @param batchSize  the most texts that one session embeds in one run. Texts of similar length go together,
 *                   as a run pads every text to its longest.
 */
data class EmbeddingConfig(
    @field:Min(1)
    val sessions: Int = 2,
    @field:Min(1)
    val batchSize: Int = 8,
)

/**
 * Configuration properties for the Guide application.
 *
 * @param reloadContentOnStartup whether to reload RAG content on startup
 * @param chunkerConfig          chunker configuration for RAG ingestion
 * @param domain                 the app's name, description and tool guidance (see [DomainConfig])
 * @param packs                  the active packs, keyed by pack name (see [PackConfig])
 * @param refresh                the scheduled refresh of the stored pages (see [RefreshConfig])
 * @param embedding              how ingestion runs the embedding model (see [EmbeddingConfig])
 */
@Validated
@ConfigurationProperties(prefix = "guide")
data class GuideProperties(
    val reloadContentOnStartup: Boolean,
    @NestedConfigurationProperty val chunkerConfig: ContentChunker.Config?,
    @field:Valid @NestedConfigurationProperty val domain: DomainConfig,
    @DefaultValue("")
    val toolPrefix: String,
    val fetchRoutes: List<FetchRoute> = emptyList(),
    val packs: Map<String, PackConfig> = emptyMap(),
    @field:Valid @NestedConfigurationProperty val refresh: RefreshConfig = RefreshConfig(),
    @field:Valid @NestedConfigurationProperty val embedding: EmbeddingConfig = EmbeddingConfig(),
) {

    fun toolNamingStrategy(): StringTransformer = StringTransformer { name -> toolPrefix + name }

    /**
     * Resolves a path: ~/... to user.home, absolute as-is, else relative to user.dir.
     */
    fun resolvePath(path: String): String =
        resolvePath(path, System.getProperty("user.home"), System.getProperty("user.dir"))!!

    companion object {
        /**
         * Resolves a path with explicit home and cwd; used for testing.
         *
         * @param path     path to resolve (may be ~/..., absolute, or relative)
         * @param userHome value for user.home
         * @param userDir  value for user.dir (working directory)
         * @return resolved absolute path, or path if null/blank
         */
        @JvmStatic
        fun resolvePath(path: String?, userHome: String, userDir: String): String? {
            if (path == null || path.isBlank()) {
                return path
            }
            var expanded = path.trim()
            if (expanded.startsWith("~/") || expanded == "~") {
                expanded = if (expanded.length == 1) userHome
                else Path.of(userHome, expanded.substring(2)).normalize().toString()
            }
            val p = Path.of(expanded)
            return if (p.isAbsolute) {
                p.normalize().toAbsolutePath().toString()
            } else {
                Path.of(userDir, expanded).normalize().toAbsolutePath().toString()
            }
        }
    }
}
