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
                referencesFile = "references-test.yml",
                domain = DomainConfig(name = "Test", description = "test", references = listOf("own")),
                content = ContentConfig(),
                toolPrefix = "",
                directories = null,
                packs = packsFor("pack-test-a", "pack-test-b"),
            ),
        )
        assertEquals(
            listOf("https://example.com/a1", "https://example.com/shared", "https://example.com/b1"),
            composition.urls(),
        )
        assertEquals(listOf("https://github.com/example/b.git"), composition.repositories().map { it.url })
        assertEquals(listOf("references-test.yml"), composition.referenceFiles())
        assertTrue("A: first pack" in composition.effectiveDomain().references)
    }
}
