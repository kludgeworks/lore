/*
 * Copyright 2024-2026 Embabel Software, Inc.
 * Modifications copyright 2026 The Project Contributors
 * SPDX-License-Identifier: Apache-2.0
 */

package com.embabel.guide.rag;

import com.embabel.agent.filter.PropertyFilter;
import com.embabel.agent.mcpserver.McpToolExport;
import com.embabel.agent.rag.service.SearchOperations;
import com.embabel.agent.rag.tools.ToolishRag;
import com.embabel.guide.GuideComposition;
import com.embabel.guide.GuideProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * Export MCP tools
 */
@Configuration
class McpToolExportConfiguration {

    @Bean
    McpToolExport documentationRagTools(
            SearchOperations searchOperations,
            GuideProperties properties,
            GuideComposition guideComposition
    ) {
        var toolishRag = new ToolishRag(
                "docs",
                guideComposition.effectiveDomain().getName() + " docs",
                searchOperations
        );
        // One store holds every pack; each app searches only its own packs.
        var packs = List.copyOf(guideComposition.packs().keySet());
        if (!packs.isEmpty()) {
            toolishRag = toolishRag.withMetadataFilter(new PropertyFilter.In(PackChunkTransformer.PACK, packs));
        }
        return SafeSearchTools.exportSafeTools(
                toolishRag,
                properties.toolNamingStrategy()
        );
    }
}
