/*
 * Copyright 2024-2025 Embabel Software, Inc.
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
package com.embabel.guide.rag;

import com.embabel.agent.rag.ingestion.ChunkTransformer;
import com.embabel.agent.rag.ingestion.ContentChunker;
import com.embabel.agent.rag.ingestion.ContentFetcher;
import com.embabel.agent.rag.ingestion.FetchRoute;
import com.embabel.agent.rag.ingestion.HierarchicalContentReader;
import com.embabel.agent.rag.ingestion.HttpContentFetcher;
import com.embabel.agent.rag.ingestion.RoutingContentFetcher;
import com.embabel.agent.rag.ingestion.RssContentFetcher;
import com.embabel.agent.rag.ingestion.TikaHierarchicalContentReader;
import kotlin.Pair;

import java.util.ArrayList;
import com.embabel.agent.rag.graph.GraphObjectManagerStore;
import com.embabel.agent.rag.graph.GraphRagStore;
import com.embabel.agent.rag.graph.GraphRagServiceProperties;
import com.embabel.common.ai.model.EmbeddingService;
import com.embabel.guide.GuideComposition;
import com.embabel.guide.GuideProperties;
import org.drivine.manager.GraphObjectManager;
import org.drivine.manager.PersistenceManager;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.DependsOn;
import org.springframework.context.annotation.Primary;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.aop.framework.autoproxy.BeanNameAutoProxyCreator;
import java.util.Properties;

/**
 * Configuration for RAG (Retrieval Augmented Generation) components.
 * Creates the Neo4j-backed {@link GraphRagStore} and related beans for RAG operations.
 *
 * The EmbeddingService is provided by the ONNX embeddings auto-configuration
 * and registered via registerSingleton. @DependsOn ensures the ONNX initializer
 * runs first so the EmbeddingService bean exists when this configuration is wired.
 */
@Configuration
@EnableConfigurationProperties(GraphRagServiceProperties.class)
@DependsOn("onnxEmbeddingInitializer")
class RagConfiguration {

    @Bean
    ChunkTransformer chunkTransformer(GuideComposition guideComposition) {
        return new PackChunkTransformer(guideComposition);
    }

    @Bean
    HierarchicalContentReader hierarchicalContentReader(GuideProperties guideProperties) {
        // Medium's RSS feed only exposes ~10 most recent articles per author.
        // Try RSS first; on failure fall back to direct HTTP in case Medium
        // is currently lax (its bot-blocking tightens and relaxes over time).
        var http = new HttpContentFetcher();
        var mediumRss = new RssContentFetcher(
                RssContentFetcher.Companion.templateResolver("https://medium.com/feed/{0}"),
                http);
        var mediumFetcher = new FallbackContentFetcher(mediumRss, http);

        var routes = new ArrayList<Pair<String, ContentFetcher>>();
        routes.add(new Pair<>("https://medium.com/**", mediumFetcher));
        for (FetchRoute route : guideProperties.getFetchRoutes()) {
            routes.add(new Pair<>(route.getPattern(), route.buildFetcher()));
        }
        return new TikaHierarchicalContentReader(new RoutingContentFetcher(http, routes), new HtmlBoilerplateMapper());
    }

    /**
     * Bean name stays {@code drivineStore}: {@link #transactionalProxyCreator()} targets it by name.
     *
     * <p>Filtered vector searches over-fetch by {@code embabel.agent.rag.graph.filtered-search-over-fetch}
     * (default 5) before applying the property filter, so a narrow filter such as the pack filter
     * is not starved by nearest neighbours it then discards.
     */
    @Bean
    @Primary
    GraphRagStore drivineStore(
            @Qualifier("neo") PersistenceManager persistenceManager,
            @Qualifier("neoGraphObjectManager") GraphObjectManager graphObjectManager,
            EmbeddingService embeddingService,
            ChunkTransformer chunkTransformer,
            GraphRagServiceProperties graphRagProperties,
            GuideProperties guideProperties) {
        var chunkerConfig = guideProperties.getChunkerConfig() != null
                ? guideProperties.getChunkerConfig()
                : new ContentChunker.Config();
        return new GraphObjectManagerStore(
                graphObjectManager,
                persistenceManager,
                graphRagProperties,
                chunkerConfig,
                chunkTransformer,
                embeddingService
        );
    }

    @Bean
    public BeanNameAutoProxyCreator transactionalProxyCreator() {
        var creator = new BeanNameAutoProxyCreator();
        creator.setBeanNames("drivineStore");
        creator.setInterceptorNames("drivineTransactionInterceptor");
        // Use a JDK interface proxy, NOT CGLIB. The store's write methods
        // (writeAndChunkDocument / onNewRetrievables) are final, so a CGLIB subclass proxy cannot
        // advise them and — being built via Objenesis without running the constructor — would invoke
        // them on a proxy whose `logger` field is null (NPE during ingestion). A JDK proxy delegates
        // every interface call to the real target instead, so final methods run on the constructed
        // store (logger intact) and still participate in the transaction. Consumers must inject
        // an interface the store implements (ChunkingContentElementRepository / SearchOperations),
        // not the concrete class.
        creator.setProxyTargetClass(false);
        return creator;
    }

    @Bean
    public TransactionInterceptor drivineTransactionInterceptor(PlatformTransactionManager transactionManager) {
        var attributes = new Properties();
        attributes.setProperty("*", "PROPAGATION_REQUIRED");
        return new TransactionInterceptor(transactionManager, attributes);
    }
}