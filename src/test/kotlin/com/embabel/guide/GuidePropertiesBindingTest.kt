/*
 * Copyright 2026 The Project Contributors
 * SPDX-License-Identifier: Apache-2.0
 */

package com.embabel.guide

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test
import org.springframework.boot.context.properties.bind.Binder
import org.springframework.boot.context.properties.source.ConfigurationPropertySources
import org.springframework.boot.env.YamlPropertySourceLoader
import org.springframework.core.env.StandardEnvironment
import org.springframework.core.io.ClassPathResource

/**
 * Binds the real application.yml, so a misnamed key fails here instead of being silently ignored.
 * `guide.content-chunker` was ignored for a long time because GuideProperties expects `chunker-config`.
 */
class GuidePropertiesBindingTest {

    private val properties: GuideProperties by lazy {
        val env = StandardEnvironment()
        YamlPropertySourceLoader().load("application", ClassPathResource("application.yml"))
            .forEach(env.propertySources::addLast)
        Binder(ConfigurationPropertySources.from(env.propertySources)).bind("guide", GuideProperties::class.java).get()
    }

    @Test
    fun `chunker config binds from application yml`() {
        val chunker = properties.chunkerConfig
        assertNotNull(chunker, "guide.chunker-config did not bind")
        assertEquals(1500, chunker!!.maxChunkSize)
        assertEquals(200, chunker.overlapSize)
    }
}
