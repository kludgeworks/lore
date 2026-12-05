/*
 * Copyright 2026 The Project Contributors
 * SPDX-License-Identifier: Apache-2.0
 */

package com.embabel.guide.references

import com.embabel.agent.api.reference.LlmReference
import com.embabel.agent.api.reference.LlmReferenceProvider

/**
 * A code-browsing reference like [com.embabel.coding.tools.git.GitHubRepository], but backed by a
 * persistent checkout and optionally pinned to an explicit git ref (tag, branch or commit).
 *
 * Two differences from the upstream provider, both of which matter at this project's scale:
 *  - **Persistent checkouts.** Upstream clones into a temp directory that is deleted on shutdown, so
 *    every reference repository is re-cloned from GitHub on every boot. [ReferenceRepositoryCache]
 *    keeps a stable checkout and refreshes it cheaply instead.
 *  - **Pinning.** Upstream always tracks the default branch HEAD; passing [ref] through means the
 *    code browsed matches a known release. A null/blank [ref] tracks the default branch, which is
 *    the upstream behaviour — so this class is a drop-in replacement for `GitHubRepository` and is
 *    used for unpinned repositories too, purely to get the caching.
 *
 * Referenced from `references-*.yml` by fully-qualified name, e.g.:
 * ```yaml
 * - fqn: com.embabel.guide.references.PinnedGitHubRepository
 *   url: https://github.com/TNG/ArchUnit.git
 *   ref: v1.5.0
 *   description: ArchUnit — architecture testing library for Java.
 * ```
 */
data class PinnedGitHubRepository(
    val url: String,
    val description: String,
    val ref: String? = null,
) : LlmReferenceProvider {

    private val reference: LlmReference =
        ReferenceRepositoryCache.reference(url, description, ref?.ifBlank { null })

    override fun reference(): LlmReference = reference
}
