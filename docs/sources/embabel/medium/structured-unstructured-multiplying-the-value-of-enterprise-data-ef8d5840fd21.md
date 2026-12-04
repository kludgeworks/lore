---
title: "Structured × Unstructured: Multiplying the Value of Enterprise Data"
author: "Rod Johnson"
published: "Mon, 16 Nov 2026 10:08:44 GMT"
source: https://medium.com/@springrod/structured-unstructured-multiplying-the-value-of-enterprise-data-ef8d5840fd21
retrieved: "2026-12-04 from the RSS feed"
---

# Structured × Unstructured: Multiplying the Value of Enterprise Data

For decades, we’ve treated structured and unstructured data as separate problems. Databases allow precise questions and give reliable answers, but only about structured information. Search gives access to everything else, but without the same precision or ability to join, aggregate and reason over it.

Gen AI makes it possible to do much more with unstructured data. But the value is still greater if we address the two problems in a consistent way.

In my [last blog](https://medium.com/@springrod/the-graph-is-a-view-not-a-database-cypher-over-everything-with-embabel-88e1053fd20d), I talked about how [Embabel Worlds](http://worlds.embabel.com) lets us query *anything* with Cypher. This includes unstructured data.

That post showed Virtual Cypher joining structured data across live systems, with the Embabel Worlds engine planning the most efficient possible traversal via API calls. Today we add documents. Reports, audits and policies explain structured data but sit apart from it, needing to be related by hand. In Embabel Worlds they come into the same virtual graph and are queried in the same language.

#### Setup

Today’s example joins two Australian government sources relating to contracts: APIs and PDF audit reports.

Embabel’s virtual knowledge graph is extended via **realms.** The Embabel Worlds server knows nothing about Australian government data—it is added by the gov-au realm. Each realm can extend the user’s ontology (world) dynamically. You can easily add your own sources and their meaning.

Contract rows come from AusTender’s [public OCDS API.](https://api.tenders.gov.au/ocds) [Open Contracting Data Standard](https://www.open-contracting.org/data-standard/) is a JSON standard for procurement data adopted by around 50 governments. The realm describes it in an OpenAPI file, apis/austender-ocds.yaml. It specifies querying using /findByDates/contractPublished/{from}/{to}, filtering by date range, and specifying pagination for efficiency.

We uploaded the audit reports to our Embabel Worlds instance.

#### A Simple Query

Let’s start with a simple RAG query for audit reports concerning fighting vehicles. We can express this in Cypher. The query works on the indexed documents and doesn’t involve any API calls:

```
MATCH (:Concept {value: 'fighting vehicles'})-[rel:RELEVANT_TO]->(d:Document)                                                                                                                     
  WHERE 'anao' IN d.tags                                                                                                                                                                            
  RETURN d.title AS report, rel.score AS score, rel.snippet AS bestPassage,                                                                                                                         
         size(rel.morePassages) AS otherPassages, d.uri AS link                                                                                                                                     
  ORDER BY score DESC
```

This returns results like this:

```
Defence’s Procurement of Infantry Fighting Vehicles (Land 400 Phase 3)   
1   
…l Report No. 26 2025–26 Defence’s Procurement of Infantry Fighting Vehicles (Land 400 Phase 3) 7 Summary and recommendations Background 1. Department of Defence’s (Defence) Land Combat Vehicle System comprises 211 Boxer combat reconnaissance vehicles (Land 400 Phase 2   
https://www.anao.gov.au/sites/default/files/2026-03/Auditor-General_Report_2025-26_26.pdf
```

The query starts with the Concept virtual node and the RELEVANT\_TO virtual edge, performing RAG. Note that there is a score property on the edge — we make full use of Cypher’s first class relationships.

#### Joining Structured and Unstructured Data

This is RAG with metadata. Useful but not novel. What if we could integrate this RAG query, and other model calls, in answering a bigger question that also involved structured data?

For example, what if want to query for records of interest and then retrieve and summarize the documents that explain them?

Let’s select the really big contracts and aggregate by government agency, then summarize what audit reports say about the procurement practices of each agency.

This query combines API calls, agentic RAG and focused model calls for summarization:

```
MATCH (w:PublicationWindow {window: '2026-06-22T00:00:00Z/2026-06-29T00:00:00Z'})                                                                                                                 
        -[:PUBLISHED]->(r:ContractRelease)                                                                                                                                                         
  WHERE r.procurementMethod = 'limited'                                                                                                                                                             
  WITH r.agencyName AS agency, count(r) AS contracts, sum(toFloat(r.amount)) AS limitedValue                                                                                                        
  WHERE limitedValue > 50000000                                                                                                                                                                     
  MATCH (:Concept {value: agency + ' procurement'})-[rel:RELEVANT_TO]->(d:Document)                                                                                                                 
  WHERE 'anao' IN d.tags AND rel.score > 0.8                                                                                                                                                       
  WITH agency, contracts, limitedValue,                                                                                                                                                             
       collect(d.title) AS audits,                                                                                                                                                                  
       summarize([rel.snippet] + rel.morePassages,                                                                                                                                                  
            'what the auditor found about how this agency procures and manages contracts',   
            { ai: { voice: 'hardboiled investigative journalist' }}) AS auditorSaid                                                                                      
  ORDER BY limitedValue DESC                                                                                                                                                                        
  RETURN agency,                                                                                                                                                                                    
         contracts,                                                                                                                                                                                 
         '$' + toString(round(limitedValue / 1000000.0, 1)) + 'M' AS limitedTender,                                                                                                                 
         audits,                                                                                                                                                                                    
         auditorSaid
```

The following is the first results row, concerning the Department of Defence, which spends a lot Australian taxpayer money:

```
Department of Defence   
731   
$221.2M   
[  
  "Defence's Management of Contracts for the Supply of Munitions - Part 1",  
  "Defence's Procurement of Infantry Fighting Vehicles (Land 400 Phase 3)",  
  "Defence's Management of Contracts for the Supply of Munitions - Part 1",  
  "Defence's Procurement of Infantry Fighting Vehicles (Land 400 Phase 3)"  
]  
The auditor found the Department of Defence's contract management and procurement   
was hampered by incomplete planning, failing to estimate maximum contract values   
including options, and insufficient risk assessments before decision-making.   
Tender processes lacked rigor to ensure value for money,   
with governance committees urged to enforce timely, scale-appropriate   
risk advice for complex procurements.
```

The notional flow looks like this:

The query is standard Cypher. Let’s examine it line by line.

First we retrieve the contracts we’re interested in, within a given period. This works against structured data:

```
MATCH (w:PublicationWindow {window: '2026-06-22T00:00:00Z/2026-06-29T00:00:00Z'})                                                                                                                 
        -[:PUBLISHED]->(r:ContractRelease)        
    WHERE r.procurementMethod = 'limited'
```

PublicationWindow is a virtual node. PUBLISHED is a virtual edge. The results are retrieved from the government API. The gov-aurealm provides metadata defining the properties of the virtual nodes and enabling the Embabel planning engine to express the API requests efficiently. The WHERE clause works over validated properties.

Next, we aggregate the contracts using familiar Cypher constructs. Then we jump into RAG using Concept — RELEVANT\_TO — Document as we saw in the simple RAG query:

```
WITH r.agencyName AS agency, count(r) AS contracts, sum(toFloat(r.amount)) AS limitedValue                                                                                                        
  WHERE limitedValue > 50000000                                                                                                                                                                     
  MATCH (:Concept {value: agency + ' procurement'})-[rel:RELEVANT_TO]->(d:Document)                                                                                                                 
  WHERE 'anao' IN d.tags AND rel.score > 0.8
```

Now we have the documents and snippets we care about, and can use the Embabel summarize function to summarize the findings:

```
WITH agency, contracts, limitedValue,                                                                                                                                                             
       collect(d.title) AS audits,                                                                                                                                                                  
       summarize([rel.snippet] + rel.morePassages,                                                                                                                                                  
            'what the auditor found about how this agency procures and manages contracts',   
            { ai: { voice: 'hardboiled investigative journalist' }}) AS auditorSaid                                                                                      
  ORDER BY limitedValue DESC                                                                                                                                                                        
  RETURN agency,                                                                                                                                                                                    
         contracts,                                                                                                                                                                                 
         '$' + toString(round(limitedValue / 1000000.0, 1)) + 'M' AS limitedTender,                                                                                                                 
         audits,                                                                                                                                                                                    
         auditorSaid
```

Embabel takes care of routing the summarization calls to the appropriate model and batching the calls if needed. See the [Virtual Cypher cheat sheet](https://worlds.embabel.com/cheatsheet) for a full set of our Cypher extensions to add AI intelligence. It’s possible to configure which model will be used for each operation.

Such Cypher will likely be machine, rather than human, authored. It can be authored once and used repeatedly, ensuring that repeated agent runs are as deterministic as possible.

#### Beyond Traditional RAG

Conventional RAG retrieves passages from structured data to generate an answer. Some systems allow metadata to filter the sources consulted. But it’s not part of something bigger, unless you build it into a program.

Embabel Worlds makes it easy to incorporate RAG within a bigger query. This has important benefits, such as “compiling” LLM intelligence for repeated use, and decomposing problems so that models are used in the most focused way possible.

#### Beyond Cypher 25

You might wonder whether Cypher 25’s new [SEARCH](https://neo4j.com/docs/cypher-manual/25/clauses/search) keyword is sufficient. It allows vector and full-text search to be incorporated directly into Cypher queries. For example:

```
MATCH (d:Document)  
SEARCH d IN (  
    VECTOR INDEX documentEmbeddings  
    FOR $queryVector  
    LIMIT 10  
)  
SCORE AS score  
RETURN d.title, score
```

This is a welcome addition to Cypher, but it’s not the same thing.

Embabel Worlds also supports SEARCH, but our virtual node and relationship model offers a significantly higher-level abstraction:

* *Agentic RAG, not just search***.** Following a RELEVANT\_TO relationship can use sophisticated agentic retrieval, rather than simply finding the nearest vectors or matching keywords.
* ***The data doesn’t need to be in a single database*.** Embabel Worlds lets you query anything you care about. Operational data remains where it belongs. In the example we’ve just seen, the structured data behind the API was never copied into Embabel Worlds, although we did need to ingest and index the documents.
* *Evidence is first-class, in idiomatic Cypher***.** RELEVANT\_TO returns relationships with scores, relevant passages and supporting evidence. We can inspect, filter, aggregate and pass that evidence to further processing using ordinary Cypher constructs.
* *Retrieval is an implementation detail***.** The query expresses what information is relevant, not how to find it. The engine can evolve its retrieval strategy without requiring applications to rewrite their queries.

> Cypher 25’s SEARCH provides a database-level search abstraction. Embabel Worlds' Concept/RELEVANT\_TO model provides a higher-level abstraction over how knowledge is discovered and related.

#### Unifying Structured and Unstructured Data

[Embabel Worlds](http://worlds.embabel.com) provides a rich unification of structured and unstructured data. We aren’t just searching documents from Cypher. We’re making the knowledge in those documents part of a virtual graph that spans live business systems. The breakthrough isn’t that LLMs can work with documents. It’s that applications can treat what those documents say as part of the world they operate in, and relate it to structured data.

Because this intelligence lives in a shared context layer, every application and agent can benefit from it without implementing the underlying machinery. For example, it’s easy to [build applications on it](https://medium.com/@springrod/vibe-coding-meet-reality-0fb1e4e04053), without programming.

Embabel Worlds provides a unified view of everything that matters in your business. This includes documents and structured data, and is extensible as your world changes. What will you build when you can query anything you care about?
