/*
 * Copyright 2026 The Project Contributors
 * SPDX-License-Identifier: Apache-2.0
 */

package com.embabel.guide.rag

import com.embabel.agent.rag.ingestion.AbstractChunkTransformer
import com.embabel.agent.rag.ingestion.ChunkTransformationContext
import com.embabel.agent.rag.model.Chunk
import com.embabel.guide.GuideComposition
import org.slf4j.LoggerFactory

/**
 * Tags each chunk with the pack that owns its document, as the `pack` metadata property (stored on
 * the chunk node as `metadata.pack`). Searches filter on it, so one shared store serves any app.
 * A chunk no active pack claims gets no tag, and no pack-filtered search will return it.
 */
class PackChunkTransformer(
    private val guideComposition: GuideComposition,
) : AbstractChunkTransformer() {

    private val logger = LoggerFactory.getLogger(PackChunkTransformer::class.java)

    override fun additionalMetadata(chunk: Chunk, context: ChunkTransformationContext): Map<String, Any> {
        val uri = context.document?.uri ?: return emptyMap()
        val pack = guideComposition.packOf(uri)
        if (pack == null) {
            logger.warn("No active pack owns {}; its chunks are untagged and hidden from search", uri)
            return emptyMap()
        }
        return mapOf(PACK to pack)
    }

    companion object {
        const val PACK = "pack"
    }
}
