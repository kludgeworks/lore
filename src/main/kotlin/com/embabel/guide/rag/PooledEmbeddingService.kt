/*
 * Copyright 2026 The Project Contributors
 * SPDX-License-Identifier: Apache-2.0
 */

package com.embabel.guide.rag

import ai.djl.huggingface.tokenizers.HuggingFaceTokenizer
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import com.embabel.agent.config.models.onnx.embeddings.OnnxEmbeddingProperties
import com.embabel.agent.onnx.OnnxModelLoader
import com.embabel.agent.onnx.embeddings.OnnxEmbeddingService
import com.embabel.guide.EmbeddingConfig
import com.embabel.common.ai.model.EmbeddingService
import com.embabel.common.ai.model.PricingModel
import org.slf4j.LoggerFactory
import java.nio.file.Path
import java.util.concurrent.Callable
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue

/**
 * Embeds with several ONNX sessions at once, in batches of texts of similar length.
 *
 * Embabel's [OnnxEmbeddingService] runs one session with ONNX Runtime's default threads, and embeds all
 * the texts of a call (the chunks of a page) as one batch padded to its longest text. A spike on 399 chunks
 * of the store (2026-12-06) measured, on an M1 Max: 4.9 chunks/s that way; 8.8/s with 2 sessions of 5
 * threads each and batches of 8 sorted by length; 9.2/s with 4 sessions of 2 threads. A shared session
 * called from several threads gained little: its calls queue on its one thread pool.
 *
 * Each session is an [OnnxEmbeddingService] of its own, so the vectors are Embabel's: the store needs no
 * re-ingest. Each session holds its own copy of the model (about 440 MB for gte-base).
 *
 * The batches of one call run in parallel, and so do calls from several threads (see
 * `DataManager`, which ingests [sessions] pages at once).
 */
class PooledEmbeddingService(
    modelPath: Path,
    tokenizerPath: Path,
    override val dimensions: Int,
    override val name: String,
    val sessions: Int,
    private val batchSize: Int,
) : EmbeddingService, AutoCloseable {

    private val logger = LoggerFactory.getLogger(PooledEmbeddingService::class.java)

    override val provider: String = OnnxEmbeddingService.PROVIDER

    override val pricingModel: PricingModel? = null

    private val environment = OrtEnvironment.getEnvironment()

    private val workers: List<OnnxEmbeddingService>

    private val idle = LinkedBlockingQueue<OnnxEmbeddingService>()

    private val pool: ExecutorService

    init {
        require(sessions >= 1) { "sessions must be at least 1" }
        require(batchSize >= 1) { "batchSize must be at least 1" }
        val threads = maxOf(1, Runtime.getRuntime().availableProcessors() / sessions)
        workers = (1..sessions).map {
            val options = OrtSession.SessionOptions()
            options.setIntraOpNumThreads(threads)
            OnnxEmbeddingService(
                environment = environment,
                session = environment.createSession(modelPath.toString(), options),
                tokenizer = HuggingFaceTokenizer.newInstance(tokenizerPath),
                dimensions = dimensions,
                name = name,
            )
        }
        idle.addAll(workers)
        pool = Executors.newFixedThreadPool(sessions) { task -> Thread(task, "embedding").apply { isDaemon = true } }
        logger.info("Embedding with {} ONNX sessions of {} threads, in batches of {}", sessions, threads, batchSize)
    }

    override fun embed(text: String): FloatArray = embed(listOf(text)).first()

    override fun embed(texts: List<String>): List<FloatArray> {
        if (texts.isEmpty()) return emptyList()
        // Similar lengths in a batch: a batch is padded to its longest text.
        val batches = texts.indices.sortedBy { texts[it].length }.chunked(batchSize)
        val vectors = arrayOfNulls<FloatArray>(texts.size)
        val runs = batches.map { batch -> pool.submit(Callable { batch to withWorker { it.embed(batch.map(texts::get)) } }) }
        for (run in runs) {
            val (batch, embedded) = run.get()
            batch.forEachIndexed { i, index -> vectors[index] = embedded[i] }
        }
        return vectors.map { it!! }
    }

    private fun <T> withWorker(work: (OnnxEmbeddingService) -> T): T {
        val worker = idle.take()
        try {
            return work(worker)
        } finally {
            idle.put(worker)
        }
    }

    override fun close() {
        pool.shutdownNow()
        workers.forEach { it.close() }
    }

    companion object {
        /**
         * The model and tokenizer of the platform's ONNX embedding, found as Embabel finds them: in the cache
         * directory, or at a `file:` URI. The platform's initializer has already downloaded them.
         */
        @JvmStatic
        fun of(onnx: OnnxEmbeddingProperties, config: EmbeddingConfig): PooledEmbeddingService {
            val cache = Path.of(onnx.cacheDir, onnx.modelName)
            return PooledEmbeddingService(
                modelPath = OnnxModelLoader.resolve(onnx.modelUri, cache, "model.onnx"),
                tokenizerPath = OnnxModelLoader.resolve(onnx.tokenizerUri, cache, "tokenizer.json"),
                dimensions = onnx.dimensions,
                name = onnx.modelName,
                sessions = config.sessions,
                batchSize = config.batchSize,
            )
        }
    }
}
