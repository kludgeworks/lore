![Build](https://github.com/embabel/embabel-agent/actions/workflows/maven.yml/badge.svg)

![Java](https://img.shields.io/badge/java-%23ED8B00.svg?style=for-the-badge&logo=openjdk&logoColor=white)
![Spring](https://img.shields.io/badge/spring-%236DB33F.svg?style=for-the-badge&logo=spring&logoColor=white)
![Apache Tomcat](https://img.shields.io/badge/apache%20tomcat-%23F8DC75.svg?style=for-the-badge&logo=apache-tomcat&logoColor=black)
![Apache Maven](https://img.shields.io/badge/Apache%20Maven-C71A36?style=for-the-badge&logo=Apache%20Maven&logoColor=white)
![JSON](https://img.shields.io/badge/JSON-000?logo=json&logoColor=fff)
![GitHub Actions](https://img.shields.io/badge/github%20actions-%232671E5.svg?style=for-the-badge&logo=githubactions&logoColor=white)
![Docker](https://img.shields.io/badge/docker-%230db7ed.svg?style=for-the-badge&logo=docker&logoColor=white)
![IntelliJ IDEA](https://img.shields.io/badge/IntelliJIDEA-000000.svg?style=for-the-badge&logo=intellij-idea&logoColor=white)

# Lore: an MCP knowledge server

<img src="https://github.com/embabel/embabel-agent/blob/main/embabel-agent-api/images/315px-Meister_der_Weltenchronik_001.jpg?raw=true" width="180">

Lore exposes curated knowledge bases as documentation, relevant blogs and other content, and
up-to-the-minute API information. It ships several knowledge bases selected by profile — the Embabel
Agent Framework and a Domain-Driven Design / Spring Modulith reference (see
[Knowledge base profiles](#knowledge-base-profiles)).

Lore serves this to MCP clients (Claude Desktop, Claude Code, Codex, Cursor and others) over
streamable HTTP at `/mcp`: `docs_` tools search the ingested content, and `repo_` tools browse
reference repositories. Lore calls no LLM itself; it embeds content locally with an ONNX model.

## Quickstart

Requires **Docker** running and **JDK 26** (`mise install`; see [Prerequisites](#prerequisites)).
No LLM API key is needed. The Spring Boot app starts Neo4j itself via `spring-boot-docker-compose`
(the `neo4j` service in `compose.yaml`), so there is no separate `docker compose` step.

```bash
# Auto-starts Neo4j, ingests the bpmner knowledge base if the store is empty, then serves on :1337.
SPRING_PROFILES_ACTIVE=local,bpmner ./mvnw spring-boot:run
```

- **`local`** turns on the managed Neo4j container
  (`spring.docker.compose.lifecycle-management=start-only`: Neo4j starts on boot and is left running
  when the app stops).
- **`bpmner`** selects the app, which turns on its packs.
- On startup, Lore ingests each of the app's packs that is not in the store yet, and adds new URLs and
  new files in their `directories` to packs that are. To refresh content already stored, run
  `scripts/fresh-ingest.sh`.

The app serves MCP (streamable HTTP) on `http://localhost:1337/mcp`. On the first run, watch for the
`INGESTION COMPLETE` banner. Stop with `Ctrl+C`; Neo4j keeps running (stop it with
`docker compose down`).

## Knowledge bases: packs and apps

Lore composes its knowledge bases from reusable **packs**, combined into **apps**. You run an app.

| Pack           | Contents                                                      | Files |
|----------------|---------------------------------------------------------------|-------|
| `spring`       | Spring reference manuals; Spring sample repos (browse only)   | `application-pack-spring.yml`, `references-spring.yml` |
| `ddd-modulith` | DDD, Sliced Onion, Spring Modulith, jMolecules, ArchUnit      | `application-pack-ddd-modulith.yml`, `references-ddd-modulith.yml` |
| `embabel`      | Embabel docs, blogs, framework and example repos              | `application-pack-embabel.yml`, `references-embabel.yml` |
| `bpmn`         | ELK, GLSP and build-rule repos (browse only)                  | `application-pack-bpmn.yml`, `references-bpmn.yml` |
| `eu-law`       | EU legislation formats and data: Formex, Cellar, ELI, AKN4EU  | `application-pack-eu-law.yml` |

| App      | Packs                                    | Run with |
|----------|------------------------------------------|----------|
| `bpmner` | spring, ddd-modulith, embabel, bpmn      | `SPRING_PROFILES_ACTIVE=local,bpmner` |
| `eulaw`  | spring, ddd-modulith, eu-law             | `SPRING_PROFILES_ACTIVE=local,eulaw` |

- **A pack** is a profile file that writes only under `guide.packs.<name>`: `urls` to ingest,
  `repositories` to clone and ingest, `directories`, a `references-file` for the `repo_` browse tools,
  and `about` bullets for `guide://about`. Spring Boot merges maps across profiles but replaces lists,
  so each pack owning its own key is what lets several packs combine. A URL belongs to one pack.
- **An app** is a profile group in `application.yml` that lists its packs, plus
  `application-<app>.yml` with only the app's `guide.domain` name, description and tool guidance.
  Adding an app is configuration only: a group line and an app file. To serve two apps at once, run
  one Lore per app on different ports (`SERVER_PORT=1338`); they share the store.

All apps share the single Neo4j `neo4j` database (Neo4j Community supports only one):

- **At ingest**, every chunk is tagged with the pack that owns it (`metadata.pack`): the pack that
  lists its URL, or whose directory holds its file. Each pack's repositories are cloned into
  `.workspace/repos/<pack>/`.
- **At search**, the `docs_` tools only return chunks from the running app's packs.
- **On startup**, Lore ingests each of the app's packs that has no chunks yet, and adds new URLs and
  files to the others. Packs shared by several apps, such as `spring`, are stored once, and switching
  apps needs no re-ingest.
- Sources that can't be fetched (Medium blocks crawlers) can be saved as files under a pack's
  `directories`, such as `docs/sources/embabel`.

Spring manuals: Lore ingests one document per URL. When updating a manual, use its current table of
contents to update the chapter URLs. A single-page edition needs only one entry.

Re-ingest after editing a pack:

```bash
GUIDE_PROFILE=bpmner ./scripts/fresh-ingest.sh    # or append-ingest.sh to add without wiping
```

When creating a Claude Project / MCP project for a profile, point it at the matching briefing:
[claude_project.md](docs/claude_project.md) (Embabel) or
[claude_project_ddd.md](docs/claude_project_ddd.md) (DDD).

### Pinning referenced versions

Referenced repositories can be pinned to a specific release so the knowledge base reflects a known
version instead of whatever is currently on `main`:

- **Ingested repos** (`guide.repositories`): add `tag: <git-tag>` (e.g. `arch-evident-spring` →
  `steps/7`). Without a `tag:`, the repo tracks its default branch.
- **Code-browsing tools** (`references-*.yml`): use
  `fqn: com.embabel.guide.references.PinnedGitHubRepository` with `ref: <tag/branch/commit>`
  (e.g. ArchUnit `v1.5.0`, spring-modulith `2.1.0`, jMolecules `2.0.1`, embabel-agent `v1.5.4`).
  Entries that keep the plain `com.embabel.coding.tools.git.GitHubRepository` fqn track the default branch.

Libraries are pinned to the release line matching the **Spring Boot 4.1** baseline; example/demo apps
and repos that publish no releases intentionally track `main`. Bump a pin deliberately when upgrading.

Pick the pin by release *line*, not by release date. Several of these projects maintain Boot 3.5,
4.0 and 4.1 lines in parallel and cut them on the same day — Spring Modulith shipped 1.4.12, 2.0.7
and 2.1.0 together, and only 2.1.x targets Boot 4.1. Confirm against the project's own
`spring-boot.version` property rather than the GitHub "latest release" badge.

Each repository should appear in one references file only: entries with the same name share one
`.workspace/references/<name>` checkout, and two entries wanting different refs would wipe and
re-clone it on every start.

## Prerequisites

- **JDK 26.** The build targets `--release 26` and runs Error Prone / NullAway during compilation.
  The toolchain is pinned with [mise](https://mise.jdx.dev) (`mise.toml` → Temurin 26): run
  `mise install`, or point `JAVA_HOME` at a JDK 26 yourself. The Maven wrapper (`./mvnw`) and the
  committed `.mvn/jvm.config` (Error Prone `--add-exports`) mean no further build setup is needed.
- **Docker** — for Neo4j, the default graph backend.

## Running the app

The ingest scripts are the simplest way to run locally — each one starts Neo4j (Docker), optionally
clears it, ingests the selected profile's content on startup, and runs the app in the foreground:

```bash
GUIDE_PROFILE=bpmner ./scripts/fresh-ingest.sh      # wipe Neo4j content, then ingest + run
GUIDE_PROFILE=bpmner ./scripts/append-ingest.sh     # keep existing data, ingest new + run
```

Set `GUIDE_PROFILE` to an app such as `bpmner`, optionally followed by personal packs (`bpmner,<name>`); it can also live in
a local `.env`. The scripts export `SPRING_PROFILES_ACTIVE=local,<profile>` and run
`./mvnw spring-boot:run`. The server starts on `http://localhost:1337` with MCP (streamable HTTP) at `/mcp`
and the data API under `/api/v1/data`. Watch for the `INGESTION COMPLETE` banner.

To run **without** re-ingesting (serve the data already in Neo4j), start Neo4j and the app directly:

```bash
docker compose up neo4j -d
SPRING_PROFILES_ACTIVE=local,bpmner ./mvnw spring-boot:run
```

## Loading data

```bash
curl -X POST http://localhost:1337/api/v1/data/load-references
```

To see stats on data, make a GET request or browse to http://localhost:1337/api/v1/data/stats

RAG content storage uses the `ChunkingContentElementRepository` interface from the `embabel-agent-rag-core` library. The default backend is Neo4j via `GraphObjectManagerStore`. You can plug in other backends by providing a different `ChunkingContentElementRepository` bean.

## Graph database

The RAG vector store is **Neo4j**, accessed via `GraphObjectManagerStore` (from `embabel-agent-rag-graph`).
`RagConfiguration` wires it up at startup from `database.dataSources.neo` in
`src/main/resources/application.yml`.

Start Neo4j with Docker Compose:

```bash
docker compose up neo4j -d
```

Neo4j listens on `7687` (bolt); browse it at http://localhost:7474/browser/ — see
[Viewing and Deleting Data](#viewing-and-deleting-data) below.

## Viewing and Deleting Data

Go to the Neo Browser at http://localhost:7474/browser/

Log in with username `neo4j` and password `brahmsian` (or your custom password if you set one).

To delete all data run the following query:

```cypher

MATCH (n:ContentElement)
DETACH DELETE n
```

## Exposing MCP Tools

Starting the server exposes the Lore MCP tools over **streamable HTTP** at
`http://localhost:1337/mcp`. (Earlier versions served SSE on `/sse`; that transport has been
retired.)

The server runs in **stateful** streamable-HTTP mode: it issues an `Mcp-Session-Id` on `initialize`
that the client must echo on later requests. Most clients handle this transparently, but a few
(notably Antigravity's built-in client) complete `initialize` and then stall before listing tools —
those must be bridged through [`mcp-remote`](https://github.com/geelen/mcp-remote) (see below).

### Verifying With MCP Inspector (Optional)

An easy way to verify the tools are exposed and experiment with calling them is by running the MCP inspector:

```bash
npx @modelcontextprotocol/inspector
```

Within the inspector UI, choose the **Streamable HTTP** transport and connect to
`http://localhost:1337/mcp`.

## Consuming the Lore MCP Server

The endpoint is `http://localhost:1337/mcp` (streamable HTTP, no auth on loopback). Two rules apply
to every client:

- **No trailing slash**: use `/mcp` exactly; `/mcp/` is not the endpoint.
- **Native vs. bridged** — clients with a solid streamable-HTTP implementation connect directly to
  the URL. Clients whose built-in client stalls on the stateful session handshake must bridge
  through `mcp-remote` with `--transport http-only`.

| Client         | Connects        | Config shape                            |
|----------------|-----------------|-----------------------------------------|
| Claude Code    | native          | `type: http`, `url: …/mcp`              |
| Codex          | native          | `url = "…/mcp"`                         |
| Copilot CLI    | native          | `type: http`, `url: …/mcp`              |
| Claude Desktop | `mcp-remote`    | `command: npx … mcp-remote … http-only` |
| Antigravity    | `mcp-remote`    | `command: npx … mcp-remote … http-only` |
| Cursor         | `mcp-remote`    | `command: npx … mcp-remote … http-only` |

- [Claude Code](#claude-code)
- [Codex](#codex)
- [Antigravity](#antigravity)
- [Claude Desktop](#claude-desktop)
- [Cursor](#cursor)
- [Copilot CLI](#copilot-cli)

### Verifying the Server is Running

Before configuring a client, confirm the streamable endpoint answers an `initialize` POST:

```bash
curl -i --max-time 5 -X POST http://localhost:1337/mcp \
  -H 'Content-Type: application/json' \
  -H 'Accept: application/json, text/event-stream' \
  -d '{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2024-11-05","capabilities":{},"clientInfo":{"name":"curl","version":"0"}}}'
```

A `200` response carrying an `Mcp-Session-Id` header means the server is healthy. If you're running
on a different port, update the URL accordingly.

### Claude Desktop

Claude Desktop's config only supports stdio servers, so bridge the streamable endpoint through
`mcp-remote`. Add this stanza to `claude_desktop_config.json`:

```json
{
  "mcpServers": {
    "lore-dev": {
      "command": "npx",
      "args": [
        "-y",
        "mcp-remote",
        "http://localhost:1337/mcp",
        "--transport",
        "http-only"
      ]
    }
  }
}
```

See [Connect Local Servers](https://modelcontextprotocol.io/docs/develop/connect-local-servers) for detailed
documentation.

You should create a [Project](https://www.anthropic.com/news/projects) to ensure that Claude knows its purpose and how
to use tools.
See [claude_project.md](docs/claude_project.md) (Embabel) or
[claude_project_ddd.md](docs/claude_project_ddd.md) (DDD) for suggested content, matching the
`GUIDE_PROFILE` you are running.

### Claude Code

If you're using Claude Code, adding the Lore MCP server will
powerfully augment its capabilities for working on Embabel applications
and helping you learn Embabel.

Claude Code speaks streamable HTTP natively:

```bash
claude mcp add lore --transport http http://localhost:1337/mcp
```

This writes a `{ "type": "http", "url": "http://localhost:1337/mcp" }` entry. Within the Claude Code
shell, type `/mcp` to test the connection. Choose the number of the `lore` server to check its
status.

Start via `claude --debug` to see more logging.

See [Claude Code MCP documentation](https://code.claude.com/docs/en/mcp) for further information.

#### Auto-Approving Lore MCP Tools

By default, Claude Code asks for confirmation before running MCP tools. When you accept a tool with "Yes, don't ask
again", Claude Code saves that permission to your local `.claude/settings.local.json` file (which is auto-ignored by
git).

**Note:** Wildcards do not work for MCP tool permissions. Each tool must be approved individually or listed explicitly
in your settings.

**Tool naming:** By default, `guide.toolPrefix` is empty, so MCP tools are exposed with their original names (e.g.,
`mcp__lore__docs_vectorSearch`). You can set a custom prefix in your application configuration to namespace your
tools.

See [Claude Code Permission Modes](https://code.claude.com/docs/en/iam#permission-modes) for detailed documentation on
how permissions work.

### Codex

Codex connects to the streamable URL directly. Create or update `~/.codex/config.toml` and add:

```toml
[mcp_servers.lore]
url = "http://127.0.0.1:1337/mcp"
# Optional timeouts:
# startup_timeout_sec = 60
# tool_timeout_sec = 120
```

### Cursor

#### Configuration

Cursor MCP config (Linux):

- `~/.cursor/mcp.json`

Bridge the streamable endpoint through `mcp-remote` (Cursor's built-in client is unreliable with
the stateful session):

```json
{
  "mcpServers": {
    "lore-dev": {
      "command": "npx",
      "args": [
        "-y",
        "mcp-remote",
        "http://localhost:1337/mcp",
        "--transport",
        "http-only"
      ]
    }
  }
}
```

### Antigravity

Antigravity's built-in MCP client (a Go HTTP client) completes `initialize` against a direct
`serverUrl` but then **stalls** — it never lists tools, leaving the server stuck on an orange
status. Bridge through `mcp-remote` instead — Antigravity accepts a `command`-based stdio server.
Config lives in `~/.gemini/config/mcp_config.json`:

```json
{
  "mcpServers": {
    "lore-dev": {
      "command": "npx",
      "args": [
        "-y",
        "mcp-remote",
        "http://127.0.0.1:1337/mcp",
        "--transport",
        "http-only"
      ]
    }
  }
}
```

> **Do not** use `"serverUrl": "…/mcp"` here: it connects but exposes no tools (the stall described
> above). `"httpUrl"` is also rejected — Antigravity only accepts `serverUrl` or `command`.

### Copilot CLI

#### Configuration

- Modify the $HOME/.copilot/mcp-config.json with Lore MCP server configuration

```json
{
  "mcpServers": {
    "lore-dev": {
      "type": "http",
      "url": "http://localhost:1337/mcp",
      "tools": [
        "*"
      ]
    }
  }
}
```

## Neo4j (Docker Compose)

`compose.yaml` runs only Neo4j. The app starts it itself under the `local` profile; to start it by hand:

```bash
docker compose up neo4j -d
```

| Variable          | Default                      | Description            |
|-------------------|------------------------------|------------------------|
| `NEO4J_VERSION`   | `2026.10.2-community-trixie` | Neo4j Docker image tag |
| `NEO4J_USERNAME`  | `neo4j`                      | Neo4j username         |
| `NEO4J_PASSWORD`  | `brahmsian`                  | Neo4j password         |
| `NEO4J_HTTP_PORT` | `7474`                       | Neo4j HTTP port        |
| `NEO4J_BOLT_PORT` | `7687`                       | Neo4j Bolt port        |

## Testing

### Prerequisites

Tests need **JDK 26** (see [Prerequisites](#prerequisites)) and Neo4j: see
[Local vs CI Testing](#local-vs-ci-testing) below. No LLM API key is needed.

### Local vs CI Testing

The test suite uses Neo4j, which can be provided in two ways:

| Mode                  | `USE_LOCAL_NEO4J` | How Neo4j is provided                       | Best for                           |
|-----------------------|-------------------|---------------------------------------------|------------------------------------|
| **CI (default)**      | unset/`false`     | Testcontainers spins up Neo4j automatically | GitHub Actions, fresh environments |
| **Local development** | `true`            | You run Neo4j via Docker Compose            | Faster iteration                   |

#### For Local Development

For faster test runs during development, use a local Neo4j instance:

1. **Start Neo4j**:

```bash
docker compose up neo4j -d
```

2. **Run tests with `USE_LOCAL_NEO4J=true`**:

```bash
USE_LOCAL_NEO4J=true ./mvnw test
```

Or add to your shell profile for persistence:

```bash
export USE_LOCAL_NEO4J=true
```

#### For CI

Leave `USE_LOCAL_NEO4J` unset (the default). GitHub Actions uses Testcontainers to automatically spin up Neo4j.

### Running Tests

```bash
./mvnw test
```

The suite covers configuration binding and profile composition, ingestion, and an integration test
that ingests a directory into Neo4j.

## Miscellaneous

Sometimes (for example if your IDE crashes) you will be left with an orphaned server process and won't be able to
restart.
To kill the server:

```aiignore
lsof -ti:1337 | xargs kill -9
```
