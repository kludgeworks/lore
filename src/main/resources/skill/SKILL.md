---
name: {{skill-name}}
description: Use when a question is about {{description}}. Searches the {{name}} knowledge base on the Lore MCP server, reads its reference source code, and cites the sources it finds.
---

# Lore: {{name}}

Lore is an MCP server. It holds a knowledge base about {{name}}: {{description}}.

Use Lore before you answer from memory. The knowledge base has the documentation for the versions
that this project uses.

## Sources

{{about}}

## Search the documentation

1. Call `docs_vectorSearch` with a question in plain words.
2. Call `docs_textSearch` for an exact term: a class name, an annotation, a property or an error message.
3. If a result is too short, call `docs_broadenChunk` with its chunk ID to get the chunks around it.
   Call `docs_zoomOut` with its ID to get its full section.
4. If a search finds nothing, search again with different words before you say that Lore has no answer.

## Read source code

1. Call `repo_list` to see the repositories and what each one holds.
2. Call `repo_findFiles` with a glob, for example `**/ProcessOptions.kt`.
3. Call `repo_readFile` with a path from the result.

## Cite the sources

Each `docs_` result shows the URL of its source. Give that URL, with its anchor, for each fact that
you take from Lore. Do not make or change a URL. A page that is not in the results may not exist.

## Rules from this server

{{tool-guidance}}
