/*
 * Copyright 2026 The Project Contributors
 * SPDX-License-Identifier: Apache-2.0
 */

package com.embabel.guide

import org.testcontainers.utility.DockerImageName
import org.testcontainers.utility.ImageNameSubstitutor

/**
 * Runs the Testcontainers Neo4j on the same version as `compose.yaml`.
 *
 * Drivine's `DrivineTestContainer` hard-codes `neo4j:5.26.1-community` and offers no setting to
 * change it, so without this the tests exercise a different Neo4j major line from the one the app
 * runs on. Registered in `src/test/resources/testcontainers.properties`; keep [NEO4J_IMAGE] in step
 * with the `NEO4J_VERSION` default in `compose.yaml`.
 */
class Neo4jImageSubstitutor : ImageNameSubstitutor() {

    override fun apply(original: DockerImageName): DockerImageName =
        if (original.repository == "neo4j") DockerImageName.parse(NEO4J_IMAGE) else original

    override fun getDescription(): String = "Neo4j image pinned to $NEO4J_IMAGE"

    companion object {
        const val NEO4J_IMAGE = "neo4j:2026.10.2-community-trixie"
    }
}
