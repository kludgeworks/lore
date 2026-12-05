/*
 * Copyright 2026 The Project Contributors
 * SPDX-License-Identifier: Apache-2.0
 */

package com.embabel.guide.references

import com.embabel.coding.tools.git.ClonedRepositoryReference
import com.embabel.coding.tools.git.FileFormatLimits
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.api.ResetCommand
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.absolutePathString

/**
 * A persistent, refreshed-on-startup cache of the repositories declared in `references-*.yml`.
 *
 * The upstream [com.embabel.coding.tools.git.RepositoryReferenceProvider.cloneRepository] clones
 * into a fresh temp directory with `deleteOnClose = true`, so every reference repository was
 * re-cloned from GitHub on every boot. With a growing reference list that dominated startup time,
 * which matters here because startup is already minutes long.
 *
 * Instead each repository gets a stable directory under [CACHE_ROOT], and startup does the cheapest
 * correct thing:
 *  - **absent** — shallow clone (depth 1)
 *  - **present and pinned to the same ref** — nothing at all, no network
 *  - **present but pinned to a different ref** — discard and re-clone at the new ref
 *  - **present and tracking a branch** — fetch and hard-reset to the remote head
 *
 * The requested ref is recorded in [REF_MARKER] so a `ref:` bump in YAML is detected without
 * interrogating a shallow clone's history.
 *
 * Refresh failures are logged and swallowed: a cached copy that is slightly stale is far better than
 * a server that will not start offline or when GitHub is unreachable.
 *
 * IMPORTANT: [CACHE_ROOT] must stay outside `.workspace/repos`. That directory is listed in
 * `guide.directories` and is ingested into the vector store wholesale — putting reference source
 * there would re-create the retrieval-drowning problem these browse-only repositories exist to avoid.
 */
object ReferenceRepositoryCache {

    /** Deliberately NOT under .workspace/repos — see the class comment. */
    const val CACHE_ROOT = ".workspace/references"

    private const val REF_MARKER = ".embabel-ref"
    private const val DEFAULT_BRANCH_MARKER = "@default"

    private val logger = LoggerFactory.getLogger(ReferenceRepositoryCache::class.java)

    /**
     * Return a browsable reference for [url], cloning or refreshing the cached checkout as needed.
     *
     * @param ref tag, branch or commit to pin to; null tracks the repository's default branch.
     */
    @Synchronized
    fun reference(url: String, description: String, ref: String?): ClonedRepositoryReference {
        val dir = Path.of(CACHE_ROOT, repoName(url)).toAbsolutePath()
        val wanted = ref ?: DEFAULT_BRANCH_MARKER

        if (isPopulated(dir)) {
            val cached = readMarker(dir)
            when {
                cached != wanted -> {
                    logger.info("Reference {} was at '{}', want '{}' — re-cloning", repoName(url), cached, wanted)
                    dir.toFile().deleteRecursively()
                }

                ref != null -> logger.debug("Reference {} already pinned at {} — skipping fetch", repoName(url), ref)
                else -> pull(dir, repoName(url))
            }
        }

        if (!isPopulated(dir)) {
            clone(url, dir, ref)
            writeMarker(dir, wanted)
        }

        return ClonedRepositoryReference(
            url = url,
            description = description,
            localPath = dir,
            deleteOnClose = false,
            fileFormatLimits = FileFormatLimits(),
        )
    }

    private fun repoName(url: String): String = url.substringAfterLast('/').removeSuffix(".git")

    private fun isPopulated(dir: Path): Boolean = Files.isDirectory(dir.resolve(".git"))

    private fun readMarker(dir: Path): String? =
        dir.resolve(REF_MARKER).takeIf { Files.exists(it) }?.let { Files.readString(it).trim() }

    private fun writeMarker(dir: Path, value: String) {
        runCatching { Files.writeString(dir.resolve(REF_MARKER), value) }
            .onFailure { logger.warn("Could not write {} marker in {}", REF_MARKER, dir, it) }
    }

    private fun clone(url: String, dir: Path, ref: String?) {
        logger.info("⏳ Cloning reference repository {} into {}", url, dir.absolutePathString())
        Files.createDirectories(dir.parent)
        try {
            Git.cloneRepository()
                .setURI(url)
                .setDirectory(dir.toFile())
                .setCloneAllBranches(ref == null)
                .setDepth(1)
                .also { cmd -> ref?.let { cmd.setBranch(it) } }
                .call()
                .close()
            logger.info("✅ Cloned reference repository {}{}", repoName(url), ref?.let { " at $it" } ?: "")
        } catch (t: Throwable) {
            // Never leave a half-clone behind: it would be treated as cached on the next boot.
            runCatching { dir.toFile().deleteRecursively() }
            throw t
        }
    }

    /** Best-effort "quick pull" for repositories that track their default branch. */
    private fun pull(dir: Path, name: String) {
        try {
            Git.open(dir.toFile()).use { git ->
                git.fetch().call()
                val head = git.repository.resolve("FETCH_HEAD")
                if (head == null) {
                    logger.debug("No FETCH_HEAD for {} — leaving cached checkout as is", name)
                    return
                }
                git.reset().setMode(ResetCommand.ResetType.HARD).setRef(head.name).call()
                logger.info("✅ Updated reference repository {} to {}", name, head.name.take(8))
            }
        } catch (t: Throwable) {
            logger.warn("Could not refresh reference repository {} ({}) — using cached copy", name, t.message)
        }
    }
}
