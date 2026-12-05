/*
 * Copyright 2026 The Project Contributors
 * SPDX-License-Identifier: Apache-2.0
 */

package com.embabel.guide.rag

import com.embabel.agent.rag.store.ChunkingContentElementRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock

class FingerprintRefreshPolicyTest {

    private val url = "https://mise.jdx.dev/tasks/"
    private val v1 = "https://raw.githubusercontent.com/jdx/mise/v1/docs/tasks/index.md"
    private val v2 = "https://raw.githubusercontent.com/jdx/mise/v2/docs/tasks/index.md"
    private val repository = mock(ChunkingContentElementRepository::class.java)

    private fun page(text: String) = SiteMarkdown.parse("# Tasks\n\n$text\n\n## File tasks {#file}\n\nScripts.\n", url)
    private fun fingerprint(text: String) = ContentFingerprint.of(page(text))

    /** A store of one page, [stored] or absent, whose config names [expected] as its source. */
    private class States(var stored: PageState?, val expected: String?) : PageStates {
        val recorded = mutableListOf<PageState>()
        override fun stored(uri: String) = stored
        override fun expectedSource(uri: String) = expected
        override fun record(uri: String, state: PageState) {
            recorded += state
            stored = state
        }
    }

    private fun policy(refresh: Boolean, states: States) = FingerprintRefreshPolicy(refresh, states, listOf("-SNAPSHOT"))

    @Test
    fun `a fingerprint changes with the text, not with a new parse of the same text`() {
        assertEquals(fingerprint("Run them."), fingerprint("Run them."))
        assertNotEquals(fingerprint("Run them."), fingerprint("Run them all."))
    }

    @Test
    fun `a start reads a new page, and not a stored one with the same source`() {
        assertTrue(policy(false, States(null, v1)).shouldReread(repository, url))
        assertFalse(policy(false, States(PageState(fingerprint("Run them."), v1), v1)).shouldReread(repository, url))
        assertFalse(policy(false, States(PageState("x", null), null)).shouldReread(repository, "https://example.com/"))
    }

    @Test
    fun `a start reads a page again when the config names a new source, as after a Renovate update`() {
        val states = States(PageState(fingerprint("Run them."), v1), v2)
        val policy = policy(false, states)

        assertTrue(policy.shouldReread(repository, url))
        // The text at the new tag is the same: the page is kept, and its new source recorded.
        assertFalse(policy.shouldRefreshDocument(repository, page("Run them.")))
        assertEquals(PageState(fingerprint("Run them."), v2), states.stored)
        // The text changed: the page is written again.
        states.stored = PageState(fingerprint("Run them."), v1)
        assertTrue(policy.shouldRefreshDocument(repository, page("Run them all.")))
    }

    @Test
    fun `the refresh reads every page, and writes only those whose text changed`() {
        val states = States(PageState(fingerprint("Run them."), v1), v1)
        val policy = policy(true, states)

        assertTrue(policy.shouldReread(repository, url))
        assertFalse(policy.shouldRefreshDocument(repository, page("Run them.")))
        assertTrue(states.recorded.isEmpty()) { "nothing changed, so nothing is recorded" }
        assertTrue(policy.shouldRefreshDocument(repository, page("Run them all.")))
    }

    @Test
    fun `a stored page without a fingerprint gets one, and is not written again`() {
        val states = States(PageState(null, null), v1)

        assertFalse(policy(true, states).shouldRefreshDocument(repository, page("Run them.")))
        assertEquals(PageState(fingerprint("Run them."), v1), states.stored)
    }

    @Test
    fun `a new page and a snapshot page are written`() {
        assertTrue(policy(false, States(null, null)).shouldRefreshDocument(repository, page("Run them.")))
        val snapshot = SiteMarkdown.parse("# A\n\nB.\n", "https://example.com/1.0-SNAPSHOT/")
        val states = States(PageState(ContentFingerprint.of(snapshot), null), null)
        assertTrue(policy(false, states).shouldReread(repository, snapshot.uri))
        assertTrue(policy(false, states).shouldRefreshDocument(repository, snapshot))
        assertNull(States(null, null).stored(url))
    }
}
