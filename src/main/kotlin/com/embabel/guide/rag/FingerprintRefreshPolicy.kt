/*
 * Copyright 2026 The Project Contributors
 * SPDX-License-Identifier: Apache-2.0
 */

package com.embabel.guide.rag

import com.embabel.agent.rag.ingestion.ContentRefreshPolicy
import com.embabel.agent.rag.model.LeafSection
import com.embabel.agent.rag.model.NavigableDocument
import com.embabel.agent.rag.store.ChunkingContentElementRepository
import java.security.MessageDigest
import java.util.function.BiConsumer
import java.util.function.Function

/**
 * The fingerprint of a document: a SHA-256 of the title and text of its sections, in order. It is taken
 * from the parsed document, not from the bytes fetched, so a change to page furniture or to a build
 * timestamp that the parser removes is not a change of content.
 */
object ContentFingerprint {

    /** The property of a stored document that holds its fingerprint. */
    const val PROPERTY = "metadata.fingerprint"

    fun of(document: NavigableDocument): String {
        val digest = MessageDigest.getInstance("SHA-256")
        document.descendants().filterIsInstance<LeafSection>().forEach { leaf ->
            digest.update(leaf.title.toByteArray())
            digest.update(0)
            digest.update(leaf.text.toByteArray())
            digest.update(0)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}

/**
 * Decides when a stored document is read and written again.
 *
 * - Without [refresh], a document already in the store is not read again: a start ingests only what is new.
 * - With [refresh], each document is read again, and written again only when its [ContentFingerprint]
 *   differs from the stored one. Embabel then deletes the old document and its chunks first.
 * - A stored document without a fingerprint (stored before fingerprints existed) is not written again: its
 *   fingerprint is only recorded, so the first refresh does not embed the whole store again.
 * - A URL that matches [alwaysRefresh] (such as a `-SNAPSHOT` page) is read again at each start.
 *
 * @param storedFingerprint the fingerprint stored for a URI, or null when there is none
 * @param recordFingerprint stores a fingerprint for a URI
 */
class FingerprintRefreshPolicy(
    private val refresh: Boolean,
    private val storedFingerprint: Function<String, String?>,
    private val recordFingerprint: BiConsumer<String, String>,
    private val alwaysRefresh: List<String> = emptyList(),
) : ContentRefreshPolicy {

    override fun shouldReread(repository: ChunkingContentElementRepository, rootUri: String): Boolean =
        refresh || alwaysRefresh.any { rootUri.contains(it) } || !repository.existsRootWithUri(rootUri)

    override fun shouldRefreshDocument(
        repository: ChunkingContentElementRepository,
        root: NavigableDocument,
    ): Boolean {
        val fingerprint = ContentFingerprint.of(root)
        if (!repository.existsRootWithUri(root.uri)) return true
        if (alwaysRefresh.any { root.uri.contains(it) }) return true
        return when (storedFingerprint.apply(root.uri)) {
            null -> {
                recordFingerprint.accept(root.uri, fingerprint)
                false
            }
            fingerprint -> false
            else -> true
        }
    }
}
