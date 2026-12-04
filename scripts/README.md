# Shell scripts

| Script | Purpose |
|---|---|
| `fresh-ingest.sh` | Wipes Neo4j RAG data and re-ingests everything from scratch. Use for first-time setup or when you want a clean slate. |
| `append-ingest.sh` | Re-ingests without clearing existing data. Use when you've added new URLs or directories. Comment out already-ingested items in your profile to avoid re-processing them. |

Both ingestion scripts start Neo4j in Docker, load your personal profile, and print an **INGESTION COMPLETE** banner when done.

## Apps and personal packs

Both scripts read `GUIDE_PROFILE` from `.env` (default: `bpmner`): the app to run, optionally followed
by personal packs, for example `GUIDE_PROFILE=bpmner,yourname`. See `scripts/user-config/README.md`.
