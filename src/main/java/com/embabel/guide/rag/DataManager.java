/*
 * Copyright 2024-2026 Embabel Software, Inc.
 * Modifications copyright 2026 The Project Contributors
 * SPDX-License-Identifier: Apache-2.0
 */

package com.embabel.guide.rag;

import com.embabel.agent.api.reference.LlmReference;
import com.embabel.agent.api.reference.LlmReferenceProviders;
import com.embabel.agent.rag.ingestion.*;
import com.embabel.agent.rag.model.NavigableDocument;
import com.embabel.agent.rag.store.ChunkingContentElementRepository;
import com.embabel.agent.rag.store.ContentElementRepositoryInfo;
import com.embabel.agent.tools.file.FileTools;
import com.embabel.guide.GuideComposition;
import com.embabel.guide.GuideProperties;
import com.embabel.guide.PackConfig;
import com.google.common.collect.Iterables;
import org.drivine.manager.PersistenceManager;
import org.drivine.query.QuerySpecification;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;

/**
 * Exposes references and RAG configuration.
 * Depends on {@link ChunkingContentElementRepository} from the rag-core library,
 * so any backend implementing that interface (e.g. GraphObjectManagerStore for Neo4j) can be
 * plugged in without changes here.
 */
@Service
public class DataManager {

    private final Logger logger = LoggerFactory.getLogger(DataManager.class);
    private final List<LlmReference> references;
    private final ChunkingContentElementRepository store;

    private final HierarchicalContentReader hierarchicalContentReader;
    private final RepositoryIngestionService repositoryIngestionService;
    private final GuideComposition guideComposition;
    private final PersistenceManager persistenceManager;
    private final SitePages sitePages;

    // A start reads a page that is new, a snapshot, or whose configured source changed. The scheduled
    // refresh reads every page. Both write a page only when its fingerprint changed.
    private final ContentRefreshPolicy contentRefreshPolicy;
    private final ContentRefreshPolicy refreshEveryPagePolicy;

    /** What the store holds about each page and file: see {@link StoredStates}. */
    private final StoredStates states;

    /** Startup ingestion and the scheduled refresh never run at the same time. */
    private final java.util.concurrent.locks.ReentrantLock ingestionLock = new java.util.concurrent.locks.ReentrantLock();

    /** Pages read and written at once: as many as the embedding has sessions (guide.embedding.sessions). */
    private final int parallelPages;

    public DataManager(
            ChunkingContentElementRepository store,
            GuideComposition guideComposition,
            HierarchicalContentReader hierarchicalContentReader,
            RepositoryIngestionService repositoryIngestionService,
            @Qualifier("neo") PersistenceManager persistenceManager,
            SitePages sitePages,
            GuideProperties guideProperties
    ) {
        this.parallelPages = guideProperties.getEmbedding().getSessions();
        this.states = new StoredStates();
        this.contentRefreshPolicy = new FingerprintRefreshPolicy(false, states, List.of("-SNAPSHOT"));
        this.refreshEveryPagePolicy = new FingerprintRefreshPolicy(true, states, List.of("-SNAPSHOT"));
        this.store = store;
        this.hierarchicalContentReader = hierarchicalContentReader;
        this.repositoryIngestionService = repositoryIngestionService;
        this.guideComposition = guideComposition;
        this.persistenceManager = persistenceManager;
        this.sitePages = sitePages;
        this.references = loadReferences(guideComposition);
        store.provision();
        // Ingestion on startup is now handled by IngestionRunner (ApplicationRunner)
        // which is activated by guide.reload-content-on-startup=true
    }

    /**
     * Load the active packs' LLM references, de-duplicated by name: packs may share a repository.
     */
    private static List<LlmReference> loadReferences(GuideComposition guideComposition) {
        var seen = new java.util.HashSet<String>();
        var merged = new ArrayList<LlmReference>();
        for (String referencesFile : guideComposition.referenceFiles()) {
            for (LlmReference reference : LlmReferenceProviders.fromYmlFile(referencesFile)) {
                if (seen.add(reference.getName())) {
                    merged.add(reference);
                }
            }
        }
        return List.copyOf(merged);
    }

    public ContentElementRepositoryInfo getStats() {
        return store.info();
    }

    /** Convenience for tests that cannot reference Stats (e.g. Kotlin). */
    public int getDocumentCount() {
        return store.info().getDocumentCount();
    }

    /** Convenience for tests that cannot reference Stats (e.g. Kotlin). */
    public int getChunkCount() {
        return store.info().getChunkCount();
    }

    @NonNull
    public List<LlmReference> referencesForAllUsers() {
        return Collections.unmodifiableList(references);
    }

    public void provisionDatabase() {
        store.provision();
    }

    /**
     * Read all files under this directory on this local machine.
     * Each document is written individually so a single failure does not
     * prevent the remaining documents from being ingested.
     *
     * @param dir             absolute path
     * @param failedDocuments collector for per-document failures (mutated)
     * @return the parsing result (may still be useful even when some documents failed)
     */
    public DirectoryParsingResult ingestDirectory(String dir, List<IngestionFailure> failedDocuments) {
        var ft = FileTools.readOnly(dir);
        var directoryParsingResult = hierarchicalContentReader
                .parseFromDirectory(ft, new DirectoryParsingConfig());

        // Bound concurrent document writes so a large directory doesn't exhaust the Neo4j connection
        // pool ("pending acquisition queue is full"). Embedding is CPU-bound, so the processor count
        // is ample parallelism while staying well under the driver's pool.
        var writePermits = new Semaphore(Math.max(2, Runtime.getRuntime().availableProcessors()));

        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<?>> futures = new ArrayList<>();
            for (var root : directoryParsingResult.getContentRoots()) {
                futures.add(executor.submit(() -> {
                    String docTitle = "unknown";
                    boolean acquired = false;
                    try {
                        writePermits.acquire();
                        acquired = true;
                        var doc = (NavigableDocument) root;
                        docTitle = doc.getTitle();
                        var uri = doc.getUri();
                        var stored = states.stored(uri);
                        if (stored != null) {
                            if (stored.getFingerprint() == null) {
                                // Stored whole before files got fingerprints: give it one, once
                                states.record(uri, new PageState(ContentFingerprint.INSTANCE.of(doc), null));
                            }
                            logger.debug("Skipping {}: already in the store", uri);
                            return;
                        }
                        if (store.existsRootWithUri(uri)) {
                            store.deleteRootAndDescendants(uri);
                        }
                        logger.info("Parsed root: {} with {} descendants", docTitle,
                                Iterables.size(doc.descendants()));
                        store.writeAndChunkDocument(doc);
                        states.record(uri, new PageState(ContentFingerprint.INSTANCE.of(doc), null));
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        synchronized (failedDocuments) {
                            failedDocuments.add(IngestionFailure.fromException(dir + " -> " + docTitle, ie));
                        }
                    } catch (Throwable t) {
                        logger.error("Failed to write document '{}' from directory {}: {}",
                                docTitle, dir, t.getMessage(), t);
                        synchronized (failedDocuments) {
                            failedDocuments.add(IngestionFailure.fromException(
                                    dir + " -> " + docTitle, t));
                        }
                    } finally {
                        if (acquired) {
                            writePermits.release();
                        }
                    }
                }));
            }
            // Wait for all documents in this directory to finish chunking and storing
            for (Future<?> future : futures) {
                try {
                    future.get();
                } catch (Exception e) {
                    logger.error("Virtual thread execution failed", e);
                }
            }
        }

        return directoryParsingResult;
    }

    /**
     * Ingest the page at the given URL
     *
     * @param url the URL to ingest
     * @return true if the page was stored now, false if it was already in the store
     */
    public boolean ingestPage(String url) {
        return ingestPage(url, contentRefreshPolicy);
    }

    private boolean ingestPage(String url, ContentRefreshPolicy policy) {
        var root = policy.ingestUriIfNeeded(store, hierarchicalContentReader, url);
        if (root != null) {
            states.record(root.getUri(), new PageState(
                    ContentFingerprint.INSTANCE.of(root), states.expectedSource(root.getUri())));
            logger.info("Ingested page: {} with {} descendants",
                    root.getTitle(),
                    Iterables.size(root.descendants())
            );
            return true;
        }
        logger.info("Page at {} was already ingested, skipping", url);
        return false;
    }

    /**
     * Whether the stored document at [uri], which has no fingerprint, was written whole. The store writes a
     * document piece by piece, without a transaction: the root, its sections, its chunks with their
     * embeddings, and last the reading order (ordinal) of its sections. A stop part way through leaves a
     * section without its ordinal. The query scans the section labels, so it runs only for a document with
     * no fingerprint.
     */
    private boolean storedWhole(String uri) {
        return persistenceManager.getOne(
                QuerySpecification.withStatement(
                                "MATCH (d:ContentRoot {uri: $uri}) "
                                        + "RETURN NOT EXISTS { MATCH (e:ContentElement) WHERE e.root_document_id = d.id "
                                        + "AND e.ordinal IS NULL AND (e:LeafSection OR e:ContainerSection) } AS whole")
                        .bind(Map.of("uri", uri))
                        .transform(Boolean.class));
    }

    /**
     * The fingerprint and source of each stored page and file, as properties of its document node. A
     * document gets its fingerprint when it is written whole, so one without a fingerprint was stored
     * before fingerprints, or its write did not finish: {@link #stored} tells which.
     */
    private final class StoredStates implements PageStates {

        private @org.jspecify.annotations.Nullable String property(String uri, String property) {
            return persistenceManager.maybeGetOne(
                    QuerySpecification.withStatement(
                                    "MATCH (d:ContentRoot {uri: $uri}) RETURN d.`" + property + "` AS p")
                            .bind(Map.of("uri", uri))
                            .transform(String.class));
        }

        @Override
        public @org.jspecify.annotations.Nullable PageState stored(String uri) {
            if (!store.existsRootWithUri(uri)) {
                return null;
            }
            var fingerprint = property(uri, ContentFingerprint.PROPERTY);
            if (fingerprint == null && !storedWhole(uri)) {
                // Not stored, for its reader: it deletes what is left and writes the document again.
                logger.info("Writing {} again: its last write did not finish", uri);
                return null;
            }
            return new PageState(fingerprint, property(uri, ContentFingerprint.SOURCE_PROPERTY));
        }

        @Override
        public @org.jspecify.annotations.Nullable String expectedSource(String uri) {
            for (SiteConfig site : guideComposition.sites()) {
                if (site.getMarkdownSource() != null && site.ingests(uri)) {
                    return MarkdownSiblingFetcher.sourceOf(java.net.URI.create(uri), site.getMarkdownSource()).toString();
                }
            }
            return null;
        }

        @Override
        public void record(String uri, PageState state) {
            var params = new java.util.HashMap<String, Object>();
            params.put("uri", uri);
            params.put("f", state.getFingerprint());
            params.put("s", state.getSource());
            persistenceManager.execute(
                    QuerySpecification.withStatement(
                                    "MATCH (d:ContentRoot {uri: $uri}) SET d.`" + ContentFingerprint.PROPERTY + "` = $f, "
                                            + "d.`" + ContentFingerprint.SOURCE_PROPERTY + "` = $s")
                            .bind(params));
        }
    }

    /**
     * The web pages stored for a pack: the URIs of the documents whose chunks carry the pack's tag.
     */
    private List<String> storedPages(String pack) {
        return persistenceManager.query(
                QuerySpecification.withStatement(
                                "MATCH (c:Chunk) WHERE c.`metadata." + PackChunkTransformer.PACK + "` = $pack "
                                        + "WITH DISTINCT c.root_document_id AS id "
                                        + "MATCH (d:ContentRoot {id: id}) WHERE d.uri STARTS WITH 'http' "
                                        + "RETURN d.uri AS uri")
                        .bind(Map.of("pack", pack))
                        .transform(String.class));
    }

    /**
     * Deletes the stored pages of [pack] that it no longer names: a URL removed from its config, or the
     * URL of an old version after a version was raised. Not done when a sitemap of the pack failed, as its
     * pages would all look removed.
     */
    private List<String> prune(String pack, Collection<String> named) {
        var keep = new java.util.HashSet<>(named);
        var removed = new ArrayList<String>();
        for (String uri : storedPages(pack)) {
            if (!keep.contains(uri)) {
                logger.info("🗑 Pruning {} from pack {}: the pack no longer names it", uri, pack);
                store.deleteRootAndDescendants(uri);
                removed.add(uri);
            }
        }
        return removed;
    }

    /**
     * The number of chunks tagged with a pack.
     */
    public long chunkCount(String pack) {
        return persistenceManager.getOne(
                QuerySpecification.withStatement(
                                "MATCH (c:Chunk) WHERE c.`metadata." + PackChunkTransformer.PACK + "` = $pack "
                                        + "RETURN count(c) AS n")
                        .bind(Map.of("pack", pack))
                        .transform(Long.class));
    }

    /**
     * The active packs, in name order.
     */
    public List<String> activePacks() {
        return List.copyOf(guideComposition.packs().keySet());
    }

    /**
     * The active packs that have no chunks in the store yet, in name order.
     */
    public List<String> missingPacks() {
        // A pack with nothing to ingest (references only, such as bpmn) never gets chunks: skip it.
        return guideComposition.packs().entrySet().stream()
                .filter(e -> !e.getValue().getUrls().isEmpty() || !e.getValue().getSites().isEmpty()
                        || !guideComposition.directories(e.getKey()).isEmpty())
                .map(Map.Entry::getKey)
                .filter(pack -> chunkCount(pack) == 0)
                .toList();
    }

    /**
     * Ingest every active pack that has no chunks yet.
     *
     * @return structured result with loaded/failed URLs and directories (with reasons)
     */
    public IngestionResult loadReferences() {
        return loadPacks(missingPacks());
    }

    /**
     * Ingest the given packs: clone each pack's repositories into its own directory, then load its
     * URLs and directories. Each item is ingested independently -- a single failure never prevents
     * the remaining items from being processed.
     *
     * @param packs names of active packs
     * @return structured result with loaded/failed URLs and directories (with reasons)
     */
    public IngestionResult loadPacks(Collection<String> packs) {
        return loadPacks(packs, true);
    }

    /**
     * Ingest what packs already in the store do not hold yet: new URLs, new files in their directories,
     * and pages or files whose last write did not finish (Lore stopped part way). Pages and files stored
     * whole are skipped; repositories are not cloned again.
     *
     * @param packs names of active packs
     * @return structured result with loaded/failed URLs and directories
     */
    public IngestionResult loadNew(Collection<String> packs) {
        return loadPacks(packs, false);
    }

    private IngestionResult loadPacks(Collection<String> packs, boolean clone) {
        ingestionLock.lock();
        try {
            return loadPacksLocked(packs, clone);
        } finally {
            ingestionLock.unlock();
        }
    }

    /**
     * Reads every page of [packs] again, and writes those whose text changed: the scheduled refresh. It
     * neither prunes (the config does not change while Lore runs) nor reads directories or repositories.
     * When an ingestion runs, it does nothing.
     *
     * @return the pages written again, or empty when an ingestion was running
     */
    public java.util.Optional<IngestionResult> refreshPages(Collection<String> packs) {
        if (!ingestionLock.tryLock()) {
            logger.info("Refresh skipped: an ingestion is running");
            return java.util.Optional.empty();
        }
        try {
            var start = Instant.now();
            var written = Collections.synchronizedList(new ArrayList<String>());
            var failed = Collections.synchronizedList(new ArrayList<IngestionFailure>());
            var active = guideComposition.packs();
            for (String pack : packs) {
                PackConfig config = active.get(pack);
                if (config == null) {
                    continue;
                }
                var urls = new ArrayList<>(config.getUrls());
                for (SiteConfig site : config.getSites()) {
                    try {
                        urls.addAll(sitePages.pages(site));
                    } catch (Throwable t) {
                        failed.add(IngestionFailure.fromException(site.getSitemap(), t));
                    }
                }
                ingestPages(urls, refreshEveryPagePolicy, (url, stored) -> {
                    if (stored) {
                        written.add(url);
                    }
                }, failed);
            }
            logger.info("Refreshed packs {}: {} pages written again ({} failed)", packs, written.size(), failed.size());
            return java.util.Optional.of(new IngestionResult(written, failed, List.of(), List.of(), List.of(),
                    Duration.between(start, Instant.now())));
        } finally {
            ingestionLock.unlock();
        }
    }

    /**
     * Ingests [urls] with [policy], {@link #parallelPages} at a time, so that the embedding sessions are all
     * busy. Calls [loaded] with each page that loaded and whether it was written, and adds each failure to
     * [failures], which must be safe to add to from several threads. Returns when all are done.
     */
    private void ingestPages(
            List<String> urls,
            ContentRefreshPolicy policy,
            java.util.function.BiConsumer<String, Boolean> loaded,
            List<IngestionFailure> failures
    ) {
        var pool = java.util.concurrent.Executors.newFixedThreadPool(parallelPages);
        try {
            var runs = new ArrayList<java.util.concurrent.Future<?>>();
            for (var url : urls) {
                runs.add(pool.submit(() -> {
                    try {
                        logger.info("⏳ Loading URL: {}...", url);
                        boolean stored = ingestPage(url, policy);
                        logger.info("✅ Loaded URL: {}", url);
                        loaded.accept(url, stored);
                    } catch (Throwable t) {
                        logger.error("❌ Failure loading URL {}: {}", url, t.getMessage(), t);
                        failures.add(IngestionFailure.fromException(url, t));
                    }
                }));
            }
            for (var run : runs) {
                run.get();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Ingestion interrupted", e);
        } catch (java.util.concurrent.ExecutionException e) {
            throw new IllegalStateException(e.getCause());
        } finally {
            pool.shutdownNow();
        }
    }

    private IngestionResult loadPacksLocked(Collection<String> packs, boolean clone) {
        var start = Instant.now();
        var loadedUrls = Collections.synchronizedList(new ArrayList<String>());
        var failedUrls = Collections.synchronizedList(new ArrayList<IngestionFailure>());
        var ingestedDirs = new ArrayList<String>();
        var failedDirs = new ArrayList<IngestionFailure>();
        var failedDocuments = new ArrayList<IngestionFailure>();
        var active = guideComposition.packs();

        for (String pack : packs) {
            PackConfig config = active.get(pack);
            if (config == null) {
                logger.warn("Pack {} is not active; skipping", pack);
                continue;
            }
            logger.info("📦 Ingesting pack {}{}...", pack, clone ? "" : " (what it does not hold yet)");
            if (clone && !config.getRepositories().isEmpty()) {
                logger.info("Cloning {} repositories for pack {}...", config.getRepositories().size(), pack);
                repositoryIngestionService.cloneRepositories(
                        config.getRepositories(), guideComposition.repositoryDirectory(pack));
            }

            // A site's pages are ingested like listed URLs. Pages already stored are skipped, so a page
            // added to a site arrives at the next start.
            var urls = new ArrayList<>(config.getUrls());
            boolean sitemapFailed = false;
            for (SiteConfig site : config.getSites()) {
                try {
                    var pages = sitePages.pages(site);
                    logger.info("Site {}: {} pages", site.getSitemap(), pages.size());
                    urls.addAll(pages);
                } catch (Throwable t) {
                    logger.error("❌ Failure reading sitemap {}: {}", site.getSitemap(), t.getMessage(), t);
                    failedUrls.add(IngestionFailure.fromException(site.getSitemap(), t));
                    sitemapFailed = true;
                }
            }
            if (!sitemapFailed) {
                var pruned = prune(pack, urls);
                if (!pruned.isEmpty()) {
                    logger.info("Pruned {} pages from pack {}", pruned.size(), pack);
                }
            }
            ingestPages(urls, contentRefreshPolicy, (url, stored) -> {
                if (stored || clone) {
                    loadedUrls.add(url);
                }
            }, failedUrls);

            // Packs already in the store re-check their directories, clones too, but clone nothing: a first
            // ingest that stopped part way is finished. Files stored whole are skipped.
            for (String dir : guideComposition.directories(pack)) {
                if (!clone && !java.nio.file.Files.isDirectory(java.nio.file.Path.of(dir))) {
                    logger.warn("Directory {} of pack {} is missing; it is cloned again with guide.force-reload=true", dir, pack);
                    continue;
                }
                try {
                    logger.info("⏳ Ingesting directory: {}...", dir);
                    ingestDirectory(dir, failedDocuments);
                    logger.info("✅ Ingested directory: {}", dir);
                    ingestedDirs.add(dir);
                } catch (Throwable t) {
                    logger.error("❌ Failure ingesting directory {}: {}", dir, t.getMessage(), t);
                    failedDirs.add(IngestionFailure.fromException(dir, t));
                }
            }
        }
        logger.info("Ingested packs {}: {} URLs ({} failed), {} directories ({} failed, {} document failures)",
                packs, loadedUrls.size(), failedUrls.size(), ingestedDirs.size(), failedDirs.size(),
                failedDocuments.size());

        return new IngestionResult(loadedUrls, failedUrls, ingestedDirs, failedDirs,
                failedDocuments, Duration.between(start, Instant.now()));
    }

}
