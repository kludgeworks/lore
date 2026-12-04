# Shell scripts

| Script | Purpose |
|---|---|
| `fresh-ingest.sh` | Wipes Neo4j RAG data and re-ingests everything from scratch. Use for first-time setup or when you want a clean slate. |
| `append-ingest.sh` | Keeps existing data and ingests the app's packs that are not in the store yet. |

Both ingestion scripts start Neo4j in Docker, run the app named by `GUIDE_PROFILE`, and print an **INGESTION COMPLETE** banner when done.

## Apps and personal packs

Both scripts read `GUIDE_PROFILE` from `.env` (default: `bpmner`): the app to run, optionally followed
by personal packs, for example `GUIDE_PROFILE=bpmner,yourname`. See `scripts/user-config/README.md`.

## Using append-ingest.sh

`append-ingest.sh` keeps the store and ingests only the app's packs that have no chunks yet: use it
after adding a pack or switching to an app with new packs. To pick up changes to a pack that is
already stored, use `fresh-ingest.sh`.
