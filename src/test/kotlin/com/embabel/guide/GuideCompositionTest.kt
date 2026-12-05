/*
 * Copyright 2026 The Project Contributors
 * SPDX-License-Identifier: Apache-2.0
 */

package com.embabel.guide

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.boot.context.properties.bind.Binder
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer
import org.springframework.context.support.GenericApplicationContext

/**
 * Loads the real app profiles from the main classpath, so these assert what each app actually serves.
 */
class GuideCompositionTest {

    private fun compositionFor(app: String): Pair<GuideComposition, List<String>> =
        GenericApplicationContext().use { context ->
            context.environment.setActiveProfiles(app)
            ConfigDataApplicationContextInitializer().initialize(context)
            val properties = Binder.get(context.environment).bind("guide", GuideProperties::class.java).get()
            GuideComposition(properties) to context.environment.activeProfiles.toList()
        }

    @Test
    fun `bpmner is the group of its five packs`() {
        val (composition, profiles) = compositionFor("bpmner")
        assertEquals(setOf("spring", "ddd-modulith", "embabel", "bpmn", "jdx"), composition.packs().keys)
        assertTrue(profiles.containsAll(listOf("pack-spring", "pack-ddd-modulith", "pack-embabel", "pack-bpmn", "pack-jdx"))) {
            "active profiles: $profiles"
        }
    }

    @Test
    fun `bpmner joins every pack's sources once`() {
        val (composition, _) = compositionFor("bpmner")
        val urls = composition.urls()
        assertTrue("https://docs.spring.io/spring-boot/reference/features/profiles.html" in urls) // spring
        assertTrue("https://docs.spring.io/spring-modulith/reference/verification.html" in urls) // ddd-modulith
        assertTrue("https://odrotbohm.de/2023/07/sliced-onion-architecture/" in urls) // ddd-modulith
        assertTrue(composition.sites().any { it.sitemap == "https://hub.embabel.com/sitemap.xml" }) // embabel
        assertEquals(urls.distinct(), urls)
        assertEquals(
            listOf("references-bpmn.yml", "references-ddd-modulith.yml", "references-embabel.yml", "references-jdx.yml", "references-spring.yml"),
            composition.referenceFiles(),
        )
        assertTrue(composition.packs().getValue("ddd-modulith").repositories.any { it.url.endsWith("/library.git") })
        assertTrue(composition.packs().getValue("embabel").repositories.any { it.url.endsWith("/shepherd.git") })
    }

    @Test
    fun `bpmner's own settings name the app and the packs describe their sources`() {
        val (composition, _) = compositionFor("bpmner")
        val domain = composition.effectiveDomain()
        assertEquals("Embabel & Domain-Driven Design", domain.name)
        assertTrue(domain.references.any { it.startsWith("Spring Modulith") }) { "${domain.references}" }
        assertTrue(domain.references.any { it.startsWith("embabel-agent") }) { "${domain.references}" }
    }

    @Test
    fun `a site's pages belong to the pack that lists the site`() {
        val (composition, _) = compositionFor("bpmner")
        assertEquals("embabel", composition.packOf("https://hub.embabel.com/reference/flow"))
        assertEquals("embabel", composition.packOf("https://drivine.org/jvm/testing/"))
        assertEquals(null, composition.packOf("https://drivine.org/jvm/license/")) // excluded
    }

    @Test
    fun `each URL belongs to exactly one pack`() {
        val (composition, _) = compositionFor("bpmner")
        val owners = composition.packs().flatMap { (name, pack) -> pack.urls.map { it to name } }.groupBy({ it.first }, { it.second })
        val shared = owners.filterValues { it.size > 1 }
        assertTrue(shared.isEmpty()) { "URLs in more than one pack: $shared" }
    }

    @Test
    fun `eulaw is spring, ddd-modulith, eu-law, bazel and jdx`() {
        val (composition, _) = compositionFor("eulaw")
        assertEquals(setOf("spring", "ddd-modulith", "eu-law", "bazel", "jdx"), composition.packs().keys)
        assertEquals("EU law", composition.effectiveDomain().name)
        assertTrue("https://legal.un.org/ilc/texts/instruments/english/conventions/1_1_1969.pdf" in composition.urls())
        assertTrue(composition.ownDirectories("eu-law").any { it.endsWith("docs/sources/eu-law") })
        assertTrue(composition.urls().none { it.startsWith("https://docs.embabel.com") }) { "no Embabel content" }
        assertEquals("bazel", composition.packOf("https://bazel.build/versions/9.3.3/start/java"))
        assertNull(composition.packOf("https://bazel.build/start/java")) { "only the 9.3 pages" }
        assertEquals("jdx", composition.packOf("https://mise.jdx.dev/tasks/file-tasks.html"))
    }
}
