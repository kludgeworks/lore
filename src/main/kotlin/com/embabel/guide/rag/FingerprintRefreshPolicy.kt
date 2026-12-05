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

/**
 * The fingerprint of a document: a SHA-256 of the title and text of its sections, in order. It is taken
 * from the parsed document, not from the bytes fetched, so a change to page furniture or to a build
 * timestamp that the parser removes is not a change of content.
 */
object ContentFingerprint {

    /** The property of a stored document that holds its fingerprint. */
    const val PROPERTY = "metadata.fingerprint"

    /** The property of a stored document that holds the source it was read from (see [PageState]). */
    const val SOURCE_PROPERTY = "metadata.source"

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
 * What the store holds about a page: its [fingerprint], and the [source] it was read from when that is
 * not the page itself (the markdown source of a site page, at a release tag). Either is null when not
 * recorded.
 */
data class PageState(val fingerprint: String?, val source: String?)

/** Reads and records the [PageState] of the pages in the store. */
interface PageStates {
    /** The stored state of the page at [uri], or null when the page is not in the store. */
    fun stored(uri: String): PageState?

    /** The source that the config names for the page at [uri] now, or null when it reads the page itself. */
    fun expectedSource(uri: String): String?

    fun record(uri: String, state: PageState)
}

/**
 * Decides when a page is read and written again.
 *
 * A page is read again when:
 * - it is not in the store;
 * - its URL matches [alwaysRefresh] (such as a `-SNAPSHOT` page);
 * - the config names another source for it than the one it was read from: a release tag raised in a
 *   site's `markdown-source`. A start thus takes in a Renovate update with no other step;
 * - [refresh] is set: the scheduled refresh reads every page again.
 *
 * A page that was read again is written again (Embabel first deletes the old document and its chunks)
 * only when its [ContentFingerprint] changed. Otherwise only its state is recorded. A stored page without
 * a fingerprint (stored before fingerprints existed) gets one and is not written again, so the first
 * refresh does not embed the whole store again.
 */
class FingerprintRefreshPolicy(
    private val refresh: Boolean,
    private val states: PageStates,
    private val alwaysRefresh: List<String> = emptyList(),
) : ContentRefreshPolicy {

    private fun snapshot(uri: String) = alwaysRefresh.any { uri.contains(it) }

    private fun sourceChanged(uri: String, stored: PageState): Boolean {
        val expected = states.expectedSource(uri) ?: return false
        return stored.source != expected
    }

    override fun shouldReread(repository: ChunkingContentElementRepository, rootUri: String): Boolean {
        if (refresh || snapshot(rootUri)) return true
        val stored = states.stored(rootUri) ?: return true
        return sourceChanged(rootUri, stored)
    }

    override fun shouldRefreshDocument(
        repository: ChunkingContentElementRepository,
        root: NavigableDocument,
    ): Boolean {
        val stored = states.stored(root.uri) ?: return true
        if (snapshot(root.uri)) return true
        val fingerprint = ContentFingerprint.of(root)
        if (stored.fingerprint != null && stored.fingerprint != fingerprint) return true
        // The text is the same (or was not recorded yet): keep the stored page, record its state.
        val current = PageState(fingerprint, states.expectedSource(root.uri))
        if (current != stored) states.record(root.uri, current)
        return false
    }
}
