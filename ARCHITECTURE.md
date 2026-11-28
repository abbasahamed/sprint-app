# Architecture

Kotlin and Jetpack Compose present Classic Glass. UI state lives in ViewModels, with the protected model store retained only across recreation under the same account scope.

## Identity and storage

AccountRuntime owns authentication and the process-wide account coordinator. A ready account publishes its database and repositories together. AccountLease binds work to a generation. Sign-out and account switching revoke that generation, cancel protected collectors and wait for lease cleanup before database closure. Guest storage has an independent ownership domain.

Room v6 records local data and durable outbox order. Profile changes persist separately from fitness Cloud Sync consent. Profile delivery uses compare-and-set revisions and preserves independent edits during reconciliation.

## Synchronization

```mermaid
sequenceDiagram
    participant UI as Compose
    participant Room as Account Room
    participant Worker as Account-bound sync
    participant DB as PostgreSQL
    UI->>Room: Commit record and outbox together
    Worker->>Room: Read eligible queued mutation
    Worker->>DB: Send under current account token
    DB-->>Worker: Return canonical acknowledgment
    Worker->>Room: Settle acknowledged mutation transactionally
```

PostgreSQL RLS and same-owner parent constraints enforce account isolation. Graph writes use authoritative revisions, immutable retries and receipts that record the committed operation. Tombstones and terminal deletion receipts protect deleted identities. The client validates remote material before settling local work. Bounded WorkManager retries preserve pending edits.

The current client replays stable ID-paginated history. A separate applied-graph fingerprint avoids redundant detail fetches. Scalar server ordering and incremental history replay remain partial.

## Device providers and privacy

Health Connect permission and provider availability are distinct from Sprint's health ownership grants. Recording work binds its owner and generation. Provider-derived history does not enter the fitness outbox. Legacy guest adoption requires an explicit action and durable source and destination receipts.

A deletion journal fences the account during remote confirmation and local erase. An uncertain remote outcome remains pending. Export files use temporary, generation-bound FileProvider grants. Retention by another app after a user shares a file is outside Sprint's control.
