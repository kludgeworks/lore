package com.embabel.guide

import org.springframework.stereotype.Component

/**
 * Joins the active packs (`guide.packs`) into what ingestion, the `repo_` tools and `guide://about`
 * use. An app is a Spring profile group of pack profiles, so the active packs are whatever the app's
 * group turned on. Packs are visited in name order, so every joined list has a stable order.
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

    /** Repositories to clone and ingest, de-duplicated by URL. */
    fun repositories(): List<RepositoryConfig> = packs().values.flatMap { it.repositories }.distinctBy { it.url }

    /** Local directories to ingest: `guide.directories`, then the packs', de-duplicated. */
    fun directories(): List<String> =
        ((guideProperties.directories ?: emptyList()) + packs().values.flatMap { it.directories }).distinct()

    /** The app's domain, with the packs' `about` bullets appended to its own `references`. */
    fun effectiveDomain(): DomainConfig {
        val domain = guideProperties.domain
        return domain.copy(references = (domain.references + packs().values.flatMap { it.about }).distinct())
    }
}
