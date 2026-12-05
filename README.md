# Lore: an MCP knowledge server

Lore gives MCP clients (Claude Code, Claude Desktop, Codex, Cursor and others) access to curated
knowledge bases. A knowledge base holds documentation, blog posts, books and source repositories.
Lore serves them over streamable HTTP at `http://localhost:1337/mcp`:

- The `docs_` tools search the ingested content.
- The `repo_` tools browse reference repositories without ingesting them.

Lore does not call an LLM. It makes embeddings locally with an ONNX model, so it needs no API key.

## Origin

Lore is a fork of [embabel/guide](https://github.com/embabel/guide), the MCP server and chatbot of
the Embabel Agent Framework. The fork started from upstream commit `3746576` (12 May 2026). The
upstream code has the Apache License 2.0, and Lore keeps that license (see
[LICENSE](LICENSE)). The Embabel authors keep the copyright of their code.

Lore changes these things:

- Lore keeps only the MCP server. Lore has no web chat, no hub and no LLM calls.
- Packs and apps replace the single knowledge base (see [Packs and apps](#packs-and-apps)).
- Each chunk has a pack tag, and the search tools return only chunks of the running app's packs.

The Java and Kotlin packages keep the upstream name `com.embabel.guide`.

## Quickstart

1. Install the tools: `mise install`. This gives JDK 26 and Maven (see [Prerequisites](#prerequisites)).
2. Start Docker.
3. Run Lore:

   ```bash
   mise run run-lore
   ```

The `run-lore` task starts Neo4j in Docker and runs the `bpmner` app. At the first start, Lore
ingests all packs of the app. This can take a long time. When ingestion is complete, Lore writes an
`INGESTION COMPLETE` banner. Press `Ctrl+C` to stop Lore. Neo4j continues to run. To stop Neo4j, run
`docker compose down`.

To run a different app, set `GUIDE_PROFILE`:

```bash
GUIDE_PROFILE=eulaw mise run run-lore
```

You can also put `GUIDE_PROFILE` in a `.env` file. Copy `.env.example` to `.env` to make one. The
mise tasks read `.env` if it exists.

## Tasks

All tasks are in `mise.toml`. Run `mise tasks` to see the list.

| Task | What it does |
|---|---|
| `mise run run-lore` | Starts Neo4j, stops a Lore that already runs, then runs Lore. Lore ingests the content that is not in the store yet. |
| `mise run fresh-ingest` | Deletes all Lore data, then runs Lore. Lore ingests all packs of the app again. |
| `mise run wipe-store` | Deletes all nodes, constraints and indexes in Neo4j, and the cloned repositories. |
| `mise run neo4j` | Starts Neo4j in Docker and waits until it is healthy. |
| `mise run stop-lore` | Stops the Lore process on port `GUIDE_PORT` (default `1337`). |

At each start, Lore does these steps:

1. It ingests each pack of the app that has no chunks in the store.
2. For the other packs, it ingests new URLs and new files in the pack's own `directories`.
3. It does not read again the pages and files that are already in the store.

Thus, to refresh content that changed at its source, run `mise run fresh-ingest`. Also run it after
you change the embedding model.

## Packs and apps

Lore makes its knowledge bases from **packs**. An **app** is a set of packs. You run an app.

| Pack | Contents | Files |
|---|---|---|
| `spring` | Spring reference manuals. Spring sample repositories (browse only). | `application-pack-spring.yml`, `references-spring.yml` |
| `ddd-modulith` | Domain-Driven Design, Sliced Onion, Spring Modulith, jMolecules, ArchUnit | `application-pack-ddd-modulith.yml`, `references-ddd-modulith.yml` |
| `embabel` | Embabel documentation, blog posts, framework and example repositories | `application-pack-embabel.yml`, `references-embabel.yml` |
| `bpmn` | ELK, GLSP and build-rule repositories (browse only) | `application-pack-bpmn.yml`, `references-bpmn.yml` |
| `eu-law` | EU legislation formats and data: Formex, Cellar, ELI, AKN4EU | `application-pack-eu-law.yml` |
| `bazel` | Bazel 9 with Bzlmod for Java: Bazel docs, rulesets, guides. Template repositories (browse only). | `application-pack-bazel.yml`, `references-bazel.yml` |

| App | Packs |
|---|---|
| `bpmner` | spring, ddd-modulith, embabel, bpmn |
| `eulaw` | spring, ddd-modulith, eu-law, bazel |

The files are in `src/main/resources/`.

### Packs

A pack is a Spring profile file. It writes only under `guide.packs.<name>`. A pack can have these
keys:

| Key | What it holds |
|---|---|
| `urls` | Web pages to ingest. One URL belongs to one pack only. |
| `sites` | Sites to ingest page by page: a `sitemap`, `include` and `exclude` patterns, and an optional `version` with a `version-url`. Lore reads each page from the Markdown file that the site keeps beside the page. |
| `repositories` | Git repositories to clone into `.workspace/repos/<pack>/` and ingest |
| `directories` | Local directories to ingest |
| `references-file` | Repositories that the `repo_` tools browse |
| `about` | Lines that `guide://about` shows |

Spring Boot merges maps from different profiles, but it replaces lists. Each pack writes under its
own key, so the packs of an app combine without loss.

Some pages are not available to Lore. For example, Medium blocks crawlers, and some sites no longer
exist. Keep a Markdown copy of such a page in a pack directory, for example `docs/sources/embabel`.
Put the source URL and the date of the copy in the front matter of the file.

Lore ingests one document for each URL. When a Spring manual changes, use its table of contents to
update the chapter URLs. A single-page edition needs only one URL.

### Apps

An app is a profile group in `application.yml`. The group names the packs of the app. The file
`application-<app>.yml` holds only the `guide.domain` settings of the app: its name, its
description and its tool guidance. To add an app, add a group line and an app file. You do not need
to change code.

To serve two apps at the same time, run two Lore processes on different ports, for example with
`SERVER_PORT=1338`. The two processes use the same store.

### One store for all apps

All apps use the same Neo4j database, `neo4j`. (Neo4j Community has only one database.)

- During ingestion, Lore gives each chunk the tag of its pack (`metadata.pack`). The pack is the one
  that lists the URL, or the one whose directory holds the file.
- During a search, the `docs_` tools return only chunks of the packs of the running app.
- Each chunk has a `url`: the URL of its section (with the anchor of its heading, for site pages), or of its document. Search results show this URL, so a client can cite the source.
- Lore stores a pack only one time, also when several apps use it. Thus a change to a different app
  does not need a new ingestion.

### Personal packs

You can add your own pack on top of an app:

1. Copy the example: `cp config/application-user.yml.example config/application-myname.yml`.
2. Change the pack key to `myname`, and add your URLs, repositories and directories.
3. Set `GUIDE_PROFILE=bpmner,myname` in `.env`.
4. Run `mise run run-lore`.

Spring Boot reads profile files from `./config/` without other settings. Git ignores
`config/application-*.yml`, so your packs stay local.

Use a personal pack for content that you must not publish, for example books that you own. Git
ignores `docs/ingest/`, so you can keep such files there.

### Pinned versions

You can pin a referenced repository to a release. Then the knowledge base shows a known version and
not the current `main` branch.

- **Ingested repositories** (`repositories` in a pack): add `tag: <git-tag>`. For example,
  `arch-evident-spring` uses `steps/7`. A repository without a tag follows its default branch.
- **Browsed repositories** (`references-*.yml`): use
  `fqn: com.embabel.guide.references.PinnedGitHubRepository` with `ref: <tag, branch or commit>`.
  For example: ArchUnit `v1.5.0`, spring-modulith `2.1.0`, jMolecules `2.0.1`, embabel-agent
  `v1.5.4`. An entry with the fqn `com.embabel.coding.tools.git.GitHubRepository` follows the
  default branch.

Lore pins libraries to the release line of its Spring Boot version, 4.1. Example applications and
repositories without releases follow `main`.

Select a pin by its release line, not by its release date. Some projects keep release lines for
Boot 3.5, 4.0 and 4.1 and release them on the same day. For example, Spring Modulith released
1.4.12, 2.0.7 and 2.1.0 together, and only 2.1.x is for Boot 4.1. Check the `spring-boot.version`
property of the project. Do not use the "latest release" badge on GitHub.

Put each repository in one references file only. Entries with the same name use one checkout,
`.workspace/references/<name>`. If two entries ask for different refs, Lore deletes and clones the
checkout again at each start.

### Claude Projects

When you make a Claude Project for an app, use the briefing for its domain:
[claude_project.md](docs/claude_project.md) (Embabel) or
[claude_project_ddd.md](docs/claude_project_ddd.md) (DDD).

## Prerequisites

- **JDK 26.** The build compiles with `--release 26` and runs Error Prone and NullAway. `mise.toml`
  pins Temurin 26 and Maven. Run `mise install`, or set `JAVA_HOME` to a JDK 26. The Maven wrapper
  (`./mvnw`) and `.mvn/jvm.config` hold all other build settings.
- **Docker**, for Neo4j.

You can also run Lore without mise:

```bash
docker compose up -d --wait neo4j
SPRING_PROFILES_ACTIVE=local,bpmner ./mvnw spring-boot:run
```

The `local` profile lets Spring Boot start the Neo4j container (`spring-boot-docker-compose`). When
Lore stops, the container continues to run.

## Connect an MCP client

The endpoint is `http://localhost:1337/mcp`. It uses streamable HTTP and has no authentication on
loopback. Two rules apply to all clients:

- Use `/mcp` exactly. `/mcp/` is not the endpoint.
- The server is stateful. It sends an `Mcp-Session-Id` header on `initialize`, and the client must
  send it back. Some clients stop after `initialize` and do not list the tools. Connect these clients
  through [`mcp-remote`](https://github.com/geelen/mcp-remote) with `--transport http-only`.

| Client | Connection | Configuration |
|---|---|---|
| Claude Code | direct | `type: http`, `url: …/mcp` |
| Codex | direct | `url = "…/mcp"` |
| Copilot CLI | direct | `type: http`, `url: …/mcp` |
| Claude Desktop | `mcp-remote` | `command: npx … mcp-remote … http-only` |
| Antigravity | `mcp-remote` | `command: npx … mcp-remote … http-only` |
| Cursor | `mcp-remote` | `command: npx … mcp-remote … http-only` |

### Check the server

Send an `initialize` request:

```bash
curl -i --max-time 5 -X POST http://localhost:1337/mcp \
  -H 'Content-Type: application/json' \
  -H 'Accept: application/json, text/event-stream' \
  -d '{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2024-11-05","capabilities":{},"clientInfo":{"name":"curl","version":"0"}}}'
```

A `200` response with an `Mcp-Session-Id` header shows that the server operates correctly.

To try the tools, run the MCP Inspector (`npx @modelcontextprotocol/inspector`). Select the
**Streamable HTTP** transport and connect to `http://localhost:1337/mcp`.

### Claude Code

```bash
claude mcp add lore --transport http http://localhost:1337/mcp
```

In Claude Code, type `/mcp` to see the status of the server. Run `claude --debug` to see more log
messages.

Claude Code asks before it runs an MCP tool. If you select "Yes, don't ask again", Claude Code keeps
the permission in `.claude/settings.local.json`. Git ignores this file. Wildcards do not operate for
MCP tool permissions, so approve or list each tool.

The tool names have no prefix by default, for example `mcp__lore__docs_vectorSearch`. To add a
prefix, set `guide.tool-prefix`.

See the [Claude Code MCP documentation](https://code.claude.com/docs/en/mcp) and
[permission modes](https://code.claude.com/docs/en/iam#permission-modes).

### Codex

Add this to `~/.codex/config.toml`:

```toml
[mcp_servers.lore]
url = "http://127.0.0.1:1337/mcp"
# Optional timeouts:
# startup_timeout_sec = 60
# tool_timeout_sec = 120
```

### Copilot CLI

Add this to `~/.copilot/mcp-config.json`:

```json
{
  "mcpServers": {
    "lore-dev": {
      "type": "http",
      "url": "http://localhost:1337/mcp",
      "tools": ["*"]
    }
  }
}
```

### Claude Desktop, Cursor and Antigravity

These clients use `mcp-remote`. Add this server entry to the configuration file of the client:

| Client | Configuration file |
|---|---|
| Claude Desktop | `claude_desktop_config.json` |
| Cursor | `~/.cursor/mcp.json` |
| Antigravity | `~/.gemini/config/mcp_config.json` |

```json
{
  "mcpServers": {
    "lore-dev": {
      "command": "npx",
      "args": ["-y", "mcp-remote", "http://127.0.0.1:1337/mcp", "--transport", "http-only"]
    }
  }
}
```

For Antigravity, do not use `"serverUrl": "…/mcp"`. The connection opens, but the client shows no
tools. Antigravity does not accept `"httpUrl"`.

For Claude Desktop, see
[Connect Local Servers](https://modelcontextprotocol.io/docs/develop/connect-local-servers). Make a
[Project](https://www.anthropic.com/news/projects) that tells Claude what Lore is for (see
[Claude Projects](#claude-projects)).

## Neo4j

`compose.yaml` runs only Neo4j. You can change these settings with environment variables or `.env`:

| Variable | Default | Description |
|---|---|---|
| `NEO4J_VERSION` | `2026.10.2-community-trixie` | Neo4j Docker image tag |
| `NEO4J_USERNAME` | `neo4j` | Neo4j user name |
| `NEO4J_PASSWORD` | `brahmsian` | Neo4j password |
| `NEO4J_HTTP_PORT` | `7474` | Neo4j HTTP port |
| `NEO4J_BOLT_PORT` | `7687` | Neo4j Bolt port |

To see the data, open the Neo4j Browser at http://localhost:7474/browser/ and log in with the user
name and password above. To delete all data, run `mise run wipe-store`.

Neo4j keeps a maximum of 128 MB of transaction logs. Lore can make the store again from its sources,
so it does not need more logs for backups.

Lore keeps its content in Neo4j through `GraphObjectManagerStore` from `embabel-agent-rag-graph`.
`RagConfiguration` makes the connection from `database.dataSources.neo` in `application.yml`.

### Data API

| Request | What it does |
|---|---|
| `GET http://localhost:1337/api/v1/data/stats` | Shows the numbers of documents and chunks in the store |
| `POST http://localhost:1337/api/v1/data/load-references` | Ingests the packs of the app and returns the result as JSON |

## Tests

Run the tests:

```bash
./mvnw test
```

The tests examine the configuration binding, the composition of packs into apps, and ingestion. One
integration test ingests a directory into Neo4j. The tests need JDK 26 and Neo4j, but no LLM API key.

The tests can get Neo4j in two ways:

| Mode | `USE_LOCAL_NEO4J` | Neo4j source | Use |
|---|---|---|---|
| CI (default) | not set or `false` | Testcontainers starts Neo4j | GitHub Actions, new environments |
| Local | `true` | Your Neo4j from `mise run neo4j` | Faster test runs |

```bash
mise run neo4j
USE_LOCAL_NEO4J=true ./mvnw test
```

## Troubleshooting

If a Lore process continues to run after a crash (for example, of the IDE), the port stays in use.
Run `mise run stop-lore` to stop it.
