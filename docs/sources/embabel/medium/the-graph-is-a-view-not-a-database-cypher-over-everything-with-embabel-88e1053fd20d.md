---
title: "The Graph Is a View, Not a Database: Cypher Over Everything with Embabel"
author: "Rod Johnson"
published: "Fri, 06 Nov 2026 10:23:29 GMT"
source: https://medium.com/@springrod/the-graph-is-a-view-not-a-database-cypher-over-everything-with-embabel-88e1053fd20d
retrieved: "2026-12-04 from the RSS feed"
---

# The Graph Is a View, Not a Database: Cypher Over Everything with Embabel

I [recently discussed](https://medium.com/@springrod/a-new-layer-for-a-new-client-introducing-embabel-worlds-616ccde93533) why the **context or semantic layer** is critical AI infrastructure, and introduced [Embabel Worlds](http://worlds.embabel.com).

Let’s look under the hood and consider some important design decisions.

[Code mode](https://blog.cloudflare.com/code-mode/) — where LLMs write small programs rather than call single-verb tools —is the future. It’s far superior to traditional tool calling, and Embabel Worlds embraces it.

This raises the question of *what language should we ask LLMs to code in?*

There need not be a single choice. LLMs are proficient in every viable language, so we can even let them choose — assuming we can provide necessary surfaces for each language. Even second or third tier languages have more than enough available training data.

#### Why a Declarative Query Language?

We can also choose between *types* of language. Choosing between Python and TypeScript is largely about libraries; choosing between different language *families*, like query or logic programming languages, has different pros and cons that are important to consider.

> **We chose a declarative query language as a core choice for Embabel Worlds**.

Declarative query languages have a number of benefits. They are:

* **Optimisable:** The query specifies the intent and the engine chooses the execution plan, with the freedom to improve it.
* **Analysable before execution:** Queries can be inspected, costed, permission-checked and rewritten. Code in regular high level languages cannot be to the same extent.
* **Safe:** They can be limited to be read-only and bounded, with no arbitrary side effects.
* **Joins are first-class:** Combining data is a declaration, and doesn’t require looping.
* **Data independent:** With an appropriate planner, queries can be independent of how data is stored, surviving changes to storage, schema layout and access paths.
* **Concise and verifiable:** Short queries, validated against a schema, allow fewer places for bugs (or LLM errors) to hide.

In short, they’re perfect for AI agents to write in.

> You can’t do everything an agent might want to do in a declarative query language, but what you can do, you should. It‘s an ideal way to ground LLM responses.

#### Much Bigger Than a Database

But aren’t we limited to working with data in a database that supports our query language?

Absolutely not.

> As we build out a critical new infrastructure layer, the query language should not dictate data representation.

> Rather than try to put everything in a particular database — which is both impossible and undesirable — we should intentionally separate query language from data sourcing.

The answer is federation. This is not a new idea. However, it’s more important than ever before, given the proliferation of systems that people now care about. It’s particularly well suited to working with LLMs:

* The value of getting the right data to an LLM is so great that the cost of a federated query is more acceptable than in traditional architectures.
* It offers a novel way to get model intelligence inside query paths, where it directly acts on data.

Making federation performant is a hard engineering problem. Solving hard engineering problems is the job of infrastructure vendors, and we welcome the challenge. A core part of Embabel Worlds is our sophisticated query planner that can work with a variety of sources, considering security, performance, rate limiting, batching, and other considerations.

#### Which Query Language?

The obvious choice is SQL. Immense amounts of training data; many implementations; federation-ready projects like the excellent [Apache Calcite](https://calcite.apache.org/).

But is SQL the right fit? Sure, it enables us to join data between systems and perform useful functions like counting, grouping, and math in a concise and readable way. But it is verbose and costly to perform deep navigation between entities — something that LLMs may need to do to answer questions. And modeling rich relationships between entities via join tables is complex and costly.

We considered SQL, but chose [Cypher](https://en.wikipedia.org/wiki/Cypher_(query_language)), the graph query language. Cypher is widely adopted, and is the starting point for the [GQL standard](https://www.gqlstandards.org/).

Cypher offers SQL-inspired filtering and grouping, but also has edges that carry meaning. Relationships are first class. It’s much more natural for querying dynamic data and following deep traversals.

When relationships are first class, they can have properties. This is a intuitive model. For example, consider the concept of an actor appearing in a movie, and how naturally it’s expressed in Cypher:

```
MATCH (a:Actor)-[r:ACTED_IN]->(m:Movie)                                                                                                               
  WHERE m.year > 2000                                                                                                                                   
  RETURN a.name, r.role, m.title
```

To do this in SQL we’d need a join table. Likely costlier, and certainly less intuitive and more verbose:

```
SELECT a.name, ai.role, m.title                                                                                                                       
  FROM actors a                                                                                                                                         
  JOIN acted_in ai ON ai.actor_id = a.id                                                                                                                
  JOIN movies m    ON m.id = ai.movie_id                                                                                                                
  WHERE m.year > 2000;
```

In many cases, Cypher is so compelling that the main objection to adopting it has so far been the need to introduce a new database. Data tends to stick where it lands, so by decoupling the query language from the storage, we remove that understandable objection.

A context layer is critical infrastructure that *must* support multiple client types. Cypher is compelling as a primary choice, but we don’t need to reject others. We can also add SQL, GraphQL and other surfaces.

> A sophisticated context layer provides insights independent of the data representation.

> When we want SQL, we can put a view on top of our context layer, as Embabel Worlds supports. This gives us the best of both worlds — the intuitive and expressive Cypher for agents, and the incredible reach of SQL into existing, established tools.

#### Cypher Over Everything With Embabel Worlds

[Embabel Worlds](http://worlds.embabel.com) provides federated Cypher across a wide and extensible range of sources.

> We don’t limit our Cypher queries to what sits in a particular graph database. The graph is a view, which should not dictate data storage. We have our own blazingly fast [openCypher TCK-compliant](https://mvnrepository.com/artifact/org.opencypher/tck) Cypher implementation that can work over a range of sources.

Embabel Worlds can run on a graph database but doesn’t need one. We can store data in SQLite, Postgres and Oracle, allowing you to use a database you already run, while also supporting tools that speak Cypher.

It enables Cypher over a range of sources — existing databases, APIs, tabular data — whatever you choose to expose. Consider the following example around Australian Electoral Commission data, querying Australian House of Representatives seats:

```
MATCH (e:Electorate)   
RETURN e.division, e.member, e.marginPct, e.state
```

Straightforward…so far, not magical. But consider how simple the query is to see which are the most marginal seats held by the government:

```
MATCH (e:Electorate)   
WHERE e.marginPct < 3 AND e.heldByAbbrev = 'ALP'  
RETURN e.division, e.member, e.marginPct, e.state  
ORDER BY e.marginPct ASC
```

Compared to a Python, JavaScript or other program, this is simple and intuitive.

Having the ability to operate over APIs is surprisingly powerful, but it gets *much* better the more systems you relate.

Consider a query that joins multiple systems. We need to agree on a key to join on — Embabel provides a sophisticated mechanisms for that. But the result is powerful and intuitive. Imagine we want to find which customers owe us money while they’re waiting on an resolved support case. This joins systems that know nothing about each other, providing insight above them. SupportCase comes from a ticketing system, while BillingInvoice is from a payment system:

```
MATCH (c:SupportCase {status: 'open'})<-[:HAS_CASE]-(a:CustomerAccount)                                                                               
        -[:BILLED_AS]->(:BillingCustomer)-[:HAS_INVOICE]->(inv:BillingInvoice)                                                                          
  WHERE inv.paymentStatus <> 'succeeded'                                                                                                                
  RETURN a.name AS account,                                                                                                                             
         count(DISTINCT c) AS openCases,                                                                                                                
         sum(DISTINCT inv.amountDueCents) / 100.0 AS owed                                                                                               
  ORDER BY owed DESC
```

All of these nodes are *virtual,* although we can apply the full power of Cypher to them. None is copied into persistent storage. The Cypher — and the LLM that is likely generating it — knows nothing about how these nodes are retrieved and materialized, which involves API calls and secrets. That information is provided by the Embabel realm definition that extends our ontology. The same metadata also supports exploration in the Embabel Worlds Query Studio, with autocompletion and tool tips:

#### Adding Model Intelligence

Queries in Embabel Worlds are legal Cypher, which helps LLMs generate them. We considered our own DSL to extend Cypher capabilities, but decided against it. There are more than enough languages already.

However, this does not prevent us extending the capabilities of Cypher for the AI era. For example, we add functions that apply model intelligence *inside* queries. Take this query, which classifies issues. The ai.classify function uses a model to classify issues based on a prompt. The virtual Cypher execution engine is responsible for parallelizing the model calls and getting them the right, focused, content. The user can choose the model — even models other than LLMs for some tasks:

```
MATCH (:GitHubRepository {full_name: 'embabel/me'})-[:HAS_ISSUE]->(i:GitHubIssue)                                                                     
  WHERE i.state = 'open'                                                                                                                                
    AND coalesce(i.isChangeRequest, false) = false                                                                                                      
    AND ai.relevant(i, 'describes a defect or missing capability, not a question, chore or discussion')                                                 
  RETURN i.number                                                          AS issue,                                                                    
         i.title                                                           AS title,                                                                    
         ai.classify(i, 'kind: bug, performance, usability or documentation') AS kind,                                                                  
         ai.classify(i, 'blast radius: one user, one realm or every appliance') AS reach,                                                               
         i.comments                                                        AS comments                                                                  
  ORDER BY ai.score(i, 'how much this hurts people using the product today') DESC                                                                     
  LIMIT 15
```

Embabel Worlds also supports extracting structures from text, with the graph shape specified in Cypher:

```
CALL ai.fromText(                                                                                                                                     
    'Ada Lovelace worked with Charles Babbage on the Analytical Engine, which he designed in London.',                                                  
    '(p:Pioneer)-[w:WORKED_ON]->(m:Machine)'                                                                                                            
  ) YIELD p, w, m                                                                                                                                       
  RETURN p, w, m
```

Normally, as in this case, the types would be defined in an Embabel realm, but it’s possible to define them inline, using our *other* preferred programming language — TypeScript:

```
CALL ai.fromText(  
  'Ada Lovelace worked with Charles Babbage on the Analytical Engine, which he designed in London.',  
  '(p:Pioneer)-[w:WORKED_ON]->(m:Machine)',  
  {types: "  
    class Pioneer extends Entity {  
      declare name: string  
      @Relationship({ type: 'WORKED_ON' })  
      declare worked: Machine[]  
    }  
    /** A machine or invention. */  
    class Machine extends Entity {  
      declare name: string  
    }  
  "}) YIELD p, w, m  
RETURN p, w, m
```

Both these two queries produce the following graph, as shown in the Embabel Worlds UI:

The ability to move between text and structure, and introduce as much structure as possible, is critical to making Gen AI dependable. [Embabel agent framework](https://github.com/embabel/embabel-agent) and Embabel Worlds provide a sophisticated solution.

Of course using model intelligence inside Cypher queries, and federating sources that may be rated limited, means ensuring that queries can run without locking any database. Our runtime takes care of this.

The full virtual Cypher spec is public: see the [cheat sheet](https://worlds.embabel.com/cheatsheet) for other examples of what’s possible.

Our Cypher implementation also provides excellent error messages. Because queries are predominantly LLM-generated, there’s even greater value in explaining precisely why a query is invalid, to help the model retry. This feedback goes beyond syntax — as in a traditional database — to semantic errors.

#### Adding Views and Watches

We build beyond Cypher in various other ways, such as:

* *Introducing Views*. Unlike SQL, Cypher does not offer views. We do, and it’s a great unit of query composition and reuse.
* Allowing views to be *watched.* Changes in their results can have business importance and
* *Establishing query pipelines* using the [GOAP planning capabilities](https://medium.com/@springrod/ai-for-your-gen-ai-how-and-why-embabel-plans-3930244218f6) of Embabel.

#### Your Context Layer Awaits

[Embabel Worlds](http://worlds.embabel.com) offers a powerful semantic layer you can try today. Experiment in our Query Studio to see just how powerful our Cypher implementation is. You don’t need to introduce a new database. It can query whatever you care about — your databases, APIs, external systems, or anything else you care about. You’ll be up and running in minutes. What will you build?
