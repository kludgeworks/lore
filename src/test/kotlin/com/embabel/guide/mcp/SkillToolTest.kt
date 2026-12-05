/*
 * Copyright 2026 The Project Contributors
 * SPDX-License-Identifier: Apache-2.0
 */

package com.embabel.guide.mcp

import com.embabel.guide.GuideComposition
import com.embabel.guide.GuideProperties
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.boot.context.properties.bind.Binder
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer
import org.springframework.context.support.GenericApplicationContext

class SkillToolTest {

    private fun skillFor(app: String): String =
        GenericApplicationContext().use { context ->
            context.environment.setActiveProfiles(app)
            ConfigDataApplicationContextInitializer().initialize(context)
            val properties = Binder.get(context.environment).bind("guide", GuideProperties::class.java).get()
            SkillTool(GuideComposition(properties)).render()
        }

    @Test
    fun `a skill name has only lower-case letters, digits and hyphens`() {
        assertEquals("lore-eu-law", SkillTool.skillName("EU law"))
        assertEquals("lore-bpmn-modeler", SkillTool.skillName("  BPMN / Modeler "))
    }

    @Test
    fun `the skill is filled in from the app`() {
        val skill = skillFor("eulaw")

        assertTrue(skill.startsWith("---\nname: lore-eu-law\ndescription: Use when a question is about EU legislation")) {
            skill.take(300)
        }
        assertTrue(skill.contains("# Lore: EU law"))
        assertTrue(skill.contains("- Spring Modulith: opinionated modularisation")) { "a pack's about line" }
        assertTrue(skill.contains("To link a topic, search for it first.")) { "the app's tool guidance" }
        assertFalse(skill.contains("{{")) { "a placeholder is left: $skill" }
    }

    @Test
    fun `each app gives its own skill`() {
        val skill = skillFor("bpmner")

        assertFalse(skill.contains("name: lore-eu-law"))
        assertTrue(skill.contains("Embabel")) { skill.take(400) }
    }
}
