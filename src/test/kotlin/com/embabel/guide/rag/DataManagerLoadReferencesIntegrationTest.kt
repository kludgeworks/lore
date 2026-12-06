/*
 * Copyright 2024-2025 Embabel Software, Inc.
 * Modifications copyright 2026 The Project Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.embabel.guide.rag

import com.embabel.guide.Neo4jPropertiesInitializer
import org.drivine.manager.PersistenceManager
import org.drivine.query.QuerySpecification
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.ai.mcp.client.common.autoconfigure.McpClientAutoConfiguration
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.boot.autoconfigure.ImportAutoConfiguration
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.ContextConfiguration
import org.springframework.test.context.TestPropertySource

/**
 * Integration test for DataManager.loadReferences() with guide.directories.
 * Uses the same Neo4j setup as other integration tests (local or Testcontainers via Neo4jPropertiesInitializer).
 * Verifies that when guide.directories is set, loadReferences() ingests the directory without throwing.
 */
@SpringBootTest
@ActiveProfiles("test")
@ContextConfiguration(initializers = [Neo4jPropertiesInitializer::class])
@ImportAutoConfiguration(exclude = [McpClientAutoConfiguration::class])
@TestPropertySource(
    properties = [
        "guide.packs.test.directories[0]=./src/test/resources/sample-repo-for-ingestion"
    ]
)
class DataManagerLoadReferencesIntegrationTest {

    @Autowired
    private lateinit var dataManager: DataManager

    @Autowired
    @Qualifier("neo")
    private lateinit var persistenceManager: PersistenceManager

    private fun rootIds(file: String): List<String> = persistenceManager.query(
        QuerySpecification.withStatement("MATCH (d:ContentRoot) WHERE d.uri ENDS WITH \$file RETURN d.id")
            .bind(mapOf("file" to file))
            .transform(String::class.java)
    )

    private fun fingerprinted(): Long = persistenceManager.getOne(
        QuerySpecification.withStatement(
            "MATCH (d:ContentRoot) WHERE d.uri CONTAINS 'sample-repo-for-ingestion' " +
                "AND d.`metadata.fingerprint` IS NOT NULL RETURN count(d)"
        ).transform(Long::class.java)
    )

    private fun unplacedSections(file: String): Long = persistenceManager.getOne(
        QuerySpecification.withStatement(
            "MATCH (d:ContentRoot) WHERE d.uri ENDS WITH \$file " +
                "MATCH (s:ContentElement {root_document_id: d.id}) " +
                "WHERE (s:LeafSection OR s:ContainerSection) AND s.ordinal IS NULL RETURN count(s)"
        ).bind(mapOf("file" to file)).transform(Long::class.java)
    )

    @Test
    fun `loadPacks ingests a pack's directory and tags its chunks`() {
        // The startup runner or a reused container may already hold the pack, so ingest it explicitly.
        val result = dataManager.loadPacks(listOf("test"))

        // Verify structured result
        assertTrue(result.failedUrls().isEmpty(), "No URLs configured so none should fail")
        assertTrue(result.failedDirectories().isEmpty(), "Directory ingestion should succeed")
        assertTrue(
            result.ingestedDirectories().isNotEmpty(),
            "Should have ingested at least one directory"
        )
        assertFalse(result.hasFailures(), "Should have no failures")
        assertTrue(result.elapsed().toMillis() >= 0, "Elapsed should be non-negative")

        // Verify data actually landed in the store
        val docCount = dataManager.getDocumentCount()
        val chunkCount = dataManager.getChunkCount()
        assertTrue(
            docCount >= 1,
            "Expected at least one document after ingesting sample-repo-for-ingestion; got documentCount=$docCount"
        )
        assertTrue(
            chunkCount >= 1,
            "Expected at least one chunk after ingesting; got chunkCount=$chunkCount"
        )

        // Every chunk is tagged with the pack that owns its directory
        assertTrue(dataManager.chunkCount("test") >= 1, "chunks are tagged with their pack, 'test'")
        assertTrue(dataManager.missingPacks().isEmpty(), "the test pack is no longer missing")
    }

    @Test
    fun `a file whose write stopped part way is written again, and a whole one is kept`() {
        dataManager.loadPacks(listOf("test"))
        val whole = rootIds("/README.txt").single()
        val broken = rootIds("/notes.txt").single()
        // As if Lore stopped before the store wrote the reading order of the file's sections: the file got
        // no fingerprint either
        persistenceManager.execute(
            QuerySpecification.withStatement(
                "MATCH (d:ContentRoot {id: \$id}) REMOVE d.`metadata.fingerprint` WITH d " +
                    "MATCH (s:ContentElement {root_document_id: d.id}) " +
                    "WHERE s:LeafSection OR s:ContainerSection REMOVE s.ordinal"
            ).bind(mapOf("id" to broken))
        )
        assertTrue(unplacedSections("/notes.txt") > 0)

        val result = dataManager.loadNew(listOf("test"))

        assertFalse(result.hasFailures(), "$result")
        assertEquals(listOf(whole), rootIds("/README.txt"), "a file stored whole is not written again")
        val rewritten = rootIds("/notes.txt").single()
        assertNotEquals(broken, rewritten, "the unfinished file is written again, in place of what was left")
        assertEquals(0, unplacedSections("/notes.txt"))
        assertEquals(2, fingerprinted(), "each file gets a fingerprint when it is written whole")
    }
}
