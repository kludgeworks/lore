/*
 * Copyright 2026 The Project Contributors
 * SPDX-License-Identifier: Apache-2.0
 */

package com.embabel.guide.rag

import com.embabel.agent.onnx.embeddings.OnnxEmbeddingService
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIf
import java.nio.file.Files
import java.nio.file.Path

/** Runs where the model is in the cache (`mise run start` puts it there); CI has no model. */
@EnabledIf("modelCached")
class PooledEmbeddingServiceTest {

    companion object {
        private val model = Path.of(System.getProperty("user.home"), ".embabel", "models", "gte-base-512", "model.onnx")
        private val tokenizer = Path.of("models", "gte-base-512", "tokenizer.json")

        @JvmStatic
        fun modelCached() = Files.exists(model) && Files.exists(tokenizer)
    }

    // Lengths that differ a lot, out of order, more than one batch.
    private val texts = listOf(
        "Run a task with mise run.",
        "A task can declare arguments with a usage spec. ".repeat(20),
        "Tasks",
        "Daemons start before the tasks that need them, and keep running after the task exits. ".repeat(6),
        "hk runs linters on staged files.",
        "fnox reads secrets from providers such as 1Password and the system keychain. ".repeat(3),
    )

    @Test
    fun `the pool gives Embabel's vectors, in the order of the texts`() {
        val single = OnnxEmbeddingService.create(model, tokenizer, dimensions = 768, name = "gte-base-512")
        val expected = texts.map { single.embed(it) }
        single.close()

        PooledEmbeddingService(model, tokenizer, 768, "gte-base-512", sessions = 2, batchSize = 2).use { pool ->
            val actual = pool.embed(texts)
            assertEquals(texts.size, actual.size)
            texts.indices.forEach { assertArrayEquals(expected[it], actual[it], 1e-4f, "text $it") }
            assertArrayEquals(expected[2], pool.embed(texts[2]), 1e-4f)
        }
    }
}
