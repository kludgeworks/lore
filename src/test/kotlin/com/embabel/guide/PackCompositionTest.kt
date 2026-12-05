/*
 * Copyright 2026 The Project Contributors
 * SPDX-License-Identifier: Apache-2.0
 */

package com.embabel.guide

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.boot.context.properties.bind.Bindable
import org.springframework.boot.context.properties.bind.Binder
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer
import org.springframework.context.support.GenericApplicationContext

/**
 * Packs rely on Spring Boot merging maps across profiles by key, while lists replace each other.
 * These tests load real profile files, so they fail if that merge behaviour changes.
 */
class PackCompositionTest {

    private fun packsFor(vararg profiles: String): Map<String, PackConfig> =
        GenericApplicationContext().use { context ->
            context.environment.setActiveProfiles(*profiles)
            ConfigDataApplicationContextInitializer().initialize(context)
            Binder.get(context.environment)
                .bind("guide.packs", Bindable.mapOf(String::class.java, PackConfig::class.java))
                .orElse(emptyMap())!!
        }

    @Test
    fun `pack profiles merge into one map and keep their own lists`() {
        val packs = packsFor("pack-test-a", "pack-test-b")
        assertEquals(setOf("test-a", "test-b"), packs.keys)
        assertEquals(listOf("https://example.com/a1", "https://example.com/shared"), packs.getValue("test-a").urls)
        assertEquals(listOf("https://example.com/b1", "https://example.com/shared"), packs.getValue("test-b").urls)
    }

    @Test
    fun `composition joins the packs' lists without duplicates`() {
        val composition = GuideComposition(
            GuideProperties(
                reloadContentOnStartup = false,
                chunkerConfig = null,
                domain = DomainConfig(name = "Test", description = "test", references = listOf("own")),
                toolPrefix = "",
                packs = packsFor("pack-test-a", "pack-test-b"),
            ),
        )
        assertEquals(
            listOf("https://example.com/a1", "https://example.com/shared", "https://example.com/b1"),
            composition.urls(),
        )
        assertEquals(listOf(composition.repositoryDirectory("test-b")), composition.directories("test-b"))
        assertEquals(listOf("references-test.yml"), composition.referenceFiles())
        assertTrue("A: first pack" in composition.effectiveDomain().references)
    }

    @Test
    fun `packOf finds the pack that lists a URL or holds a file`() {
        val composition = GuideComposition(
            GuideProperties(
                reloadContentOnStartup = false,
                chunkerConfig = null,
                domain = DomainConfig(name = "Test", description = "test"),
                toolPrefix = "",
                packs = mapOf(
                    "a" to PackConfig(urls = listOf("https://example.com/guide/"), directories = listOf("/data/a")),
                    "b" to PackConfig(repositories = listOf(RepositoryConfig(url = "https://github.com/x/y.git"))),
                ),
            ),
        )
        assertEquals("a", composition.packOf("https://example.com/guide"))
        assertEquals("a", composition.packOf("file:///data/a/docs/readme.md"))
        assertEquals("b", composition.packOf("file://" + composition.repositoryDirectory("b") + "/y/README.md"))
        assertEquals(null, composition.packOf("https://example.com/other"))
        assertEquals(null, composition.packOf("file:///data/ab/readme.md"))
    }
}
