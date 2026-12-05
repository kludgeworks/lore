/*
 * Copyright 2026 The Project Contributors
 * SPDX-License-Identifier: Apache-2.0
 */

package com.embabel.guide.mcp

import com.embabel.guide.GuideComposition
import org.springframework.ai.tool.annotation.Tool
import org.springframework.core.io.ClassPathResource

/**
 * Gives an MCP client a skill (a SKILL.md file) that teaches its agent how to use this server.
 *
 * The text is the template `skill/SKILL.md`, filled in from the running app: its domain name and
 * description, the `about` lines of its packs, and its tool guidance. So each app gives its own skill.
 */
class SkillTool(
    private val guideComposition: GuideComposition,
) {

    @Tool(
        name = "lore_skill",
        description = "Return a skill (a SKILL.md file) that tells an agent how to use this Lore server: " +
                "which tools to call, in which order, and how to cite the results. To install it, save " +
                "the text as <skills folder>/<name>/SKILL.md, where <name> is the name in its front matter.",
    )
    fun skill(): String = render()

    fun render(): String {
        val domain = guideComposition.effectiveDomain()
        val about = domain.references.joinToString("\n") { "- $it" }.ifBlank { "- See the `guide://about` resource." }
        return TEMPLATE
            .replace("{{skill-name}}", skillName(domain.name))
            .replace("{{name}}", domain.name)
            .replace("{{description}}", domain.description.trim().replace(Regex("\\s+"), " "))
            .replace("{{about}}", about)
            .replace("{{tool-guidance}}", domain.toolGuidance?.trim().orEmpty().ifBlank { "None." })
    }

    companion object {
        private val TEMPLATE: String =
            ClassPathResource("skill/SKILL.md").inputStream.use { it.readBytes().decodeToString() }

        /** "EU law" gives "lore-eu-law": a skill name has only lower-case letters, digits and hyphens. */
        fun skillName(domainName: String): String =
            "lore-" + domainName.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
    }
}
