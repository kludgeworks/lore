/*
 * Copyright 2026 The Project Contributors
 * SPDX-License-Identifier: Apache-2.0
 */

package com.embabel.guide

import com.embabel.guide.rag.SiteConfig
import org.springframework.stereotype.Component
import java.net.URI
import java.nio.file.Path

/**
 * Joins the active packs (`guide.packs`) into what ingestion, the `repo_` tools and `guide://about`
 * use, and says which pack owns an ingested document. An app is a Spring profile group of pack
 * profiles, so the active packs are whatever the app's group turned on. Packs are visited in name
 * order, so every joined list has a stable order.
 */
@Component
class GuideComposition(
    private val guideProperties: GuideProperties,
) {

    /** The active packs, sorted by name. */
    fun packs(): Map<String, PackConfig> = guideProperties.packs.toSortedMap()

    /** Reference (`.yml`) files to load, de-duplicated. */
    fun referenceFiles(): List<String> = packs().values.mapNotNull { it.referencesFile }.distinct()

    /** Web pages to ingest, de-duplicated. */
    fun urls(): List<String> = packs().values.flatMap { it.urls }.distinct()

    /** Sites to ingest page by page, de-duplicated. */
    fun sites(): List<SiteConfig> = packs().values.flatMap { it.sites }.distinct()

    /** The app's domain, with the packs' `about` bullets appended to its own `references`. */
    fun effectiveDomain(): DomainConfig {
        val domain = guideProperties.domain
        return domain.copy(references = (domain.references + packs().values.flatMap { it.about }).distinct())
    }

    /** Where a pack's repositories are cloned: `.workspace/repos/<pack>`, absolute. */
    fun repositoryDirectory(pack: String): String = guideProperties.resolvePath("$REPOS_DIR/$pack")

    /**
     * The directories ingested for a pack, absolute: its clone directory when it has repositories,
     * then its own `directories`.
     */
    fun directories(pack: String): List<String> {
        val config = packs()[pack] ?: return emptyList()
        val clones = if (config.repositories.isEmpty()) emptyList() else listOf(repositoryDirectory(pack))
        return (clones + config.directories.map { guideProperties.resolvePath(it) }).distinct()
    }

    /** A pack's own `directories`, absolute, without its clone directory. */
    fun ownDirectories(pack: String): List<String> =
        packs()[pack]?.directories?.map { guideProperties.resolvePath(it) }?.distinct() ?: emptyList()

    /**
     * The pack that owns an ingested document's URI: the pack listing the URL, the pack with a site
     * that ingests the page, or the pack whose directory holds the file. Null when no active pack
     * claims it.
     */
    fun packOf(uri: String): String? {
        urlOwners[uri.trimEnd('/')]?.let { return it }
        packs().entries.firstOrNull { (_, pack) -> pack.sites.any { it.ingests(uri) } }?.let { return it.key }
        val path = filePath(uri) ?: return null
        return directoryOwners.firstOrNull { (dir, _) -> path.startsWith(dir) }?.second
    }

    private val urlOwners: Map<String, String> by lazy {
        packs().flatMap { (name, pack) -> pack.urls.map { it.trimEnd('/') to name } }.toMap()
    }

    /** Longest directory first, so a nested pack directory wins over an enclosing one. */
    private val directoryOwners: List<Pair<Path, String>> by lazy {
        packs().keys.flatMap { name -> directories(name).map { Path.of(it).normalize() to name } }
            .sortedByDescending { it.first.nameCount }
    }

    private fun filePath(uri: String): Path? = when {
        uri.startsWith("file:") -> runCatching { Path.of(URI(uri)).normalize() }.getOrNull()
        uri.startsWith("/") -> Path.of(uri).normalize()
        else -> null
    }

    companion object {
        const val REPOS_DIR = ".workspace/repos"
    }
}
