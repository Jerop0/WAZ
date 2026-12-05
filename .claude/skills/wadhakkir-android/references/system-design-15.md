# The 15 System Design Concepts from the Supplied Reel

This guide records the user's supplied Facebook reel extraction and connects each concept to responsible future WADHAKKIR growth. It is not a claim that the app currently needs all of these components.

## The 15 concepts

| # | Concept | What it does | WAZ / future backend relevance |
|---|---|---|---|
| 1 | Load Balancing | Distributes incoming requests across healthy servers. | Needed only when API traffic needs multiple service instances. Use managed load balancing before custom routing. |
| 2 | CDN | Serves static assets close to users. | Useful for public images, thumbnails, audio and video segments. Static Quran/text should remain locally available. |
| 3 | Caching | Reuses previously fetched results. | Room is the Android local database/cache. Add HTTP/CDN caching and versioned content only when remote publishing exists. |
| 4 | Rate Limiting | Caps request volume per user/IP/token. | Protect future content APIs, search and admin endpoints from abuse. Enforce server-side, not only in the client. |
| 5 | Horizontal Scaling | Adds instances instead of only enlarging one server. | Use only after metrics show a single backend instance is a bottleneck. Keep stateless API instances. |
| 6 | Indexing | Speeds database lookups by indexing query fields. | Index stable topic IDs, publication state and sort order. Review Room and backend query plans; don't index every field blindly. |
| 7 | Replication | Keeps copies of data for availability/read scale. | Consider managed database replicas when traffic and recovery needs justify them. Define consistency and failover behavior. |
| 8 | Sharding | Partitions data across multiple database nodes. | Premature for V1. Introduce only when measured scale or data isolation requires it; shard keys are hard to change later. |
| 9 | Consistent Hashing | Distributes keys while minimizing remapping when nodes change. | Advanced cache/partition technique. Do not implement in the Android client. |
| 10 | Eventual Consistency | Allows replicas to converge after a delay. | Appropriate for counters/analytics or content cache sync where slight delay is acceptable; not for prayer settings or critical user preferences. |
| 11 | Message Queues | Decouples producers from workers. | Useful for fan-out notifications, scheduled content dispatch, media processing and offline admin imports. Use idempotent consumers. |
| 12 | Idempotency | Makes retries safe and prevents duplicate side effects. | Essential for seeders, purchase-like actions, push sends, write APIs and retryable jobs. Stable IDs and unique constraints help. |
| 13 | Microservices | Splits a system into independently deployed services. | Do not start here. A modular monolith with clean boundaries is better until teams, scale or deployment needs justify services. |
| 14 | Circuit Breakers | Temporarily stops calls to an unhealthy dependency. | Future remote content APIs should fail fast and fall back to cached local content. Use timeouts and retry budgets. |
| 15 | Observability | Measures logs, metrics and traces. | Add privacy-safe crash/error reporting and backend latency/error metrics before scaling. Never log sensitive user content. |

## Source domains named in the reel extraction

The user-provided extraction listed these domains on screen:

- Cloudflare — CDN and rate limiting: https://www.cloudflare.com/ and https://developers.cloudflare.com/
- AWS — caching and queues: https://aws.amazon.com/
- Wikipedia — horizontal scaling and consistent hashing: https://en.wikipedia.org/
- PostgreSQL — indexes: https://www.postgresql.org/
- MongoDB — replication and sharding: https://www.mongodb.com/
- All Things Distributed — eventual consistency: https://www.allthingsdistributed.com/
- Stripe — idempotency: https://docs.stripe.com/
- Martin Fowler — microservices and circuit breakers: https://martinfowler.com/
- OpenTelemetry — observability: https://opentelemetry.io/

The reel caption said sources were in the first comment; the comments were not inspected in the supplied transcript. These are the domains reportedly shown in the video; an agent should check the specific primary documentation before implementation.

## Scaling rules for WADHAKKIR

1. Millions of users is not a checkbox or a one-time architecture. It is a capacity result measured under expected traffic, data volume and availability targets.
2. The current Android app is an offline-first client, not a backend. Keep it modular and efficient; do not add microservices to solve a Compose/Room bug.
3. Start with static offline content + Room and local schedules. Add a remote content API only when owners need to publish content without releasing a new APK or sync across devices.
4. For future backend work, begin with a modular monolith, managed database, CDN/object storage, rate limits, observability and a queue for asynchronous fan-out.
5. Use database indexes based on actual queries. Measure slow queries before partitioning or sharding.
6. Use idempotency at every retry boundary: seed imports, admin content publishing, scheduled push, webhook handling and background jobs.
7. Cache public content with versions/ETags; keep personal preferences and user state separate from shared public article content.
8. Design APIs to degrade gracefully: remote unavailable → local cached content remains readable; push unavailable → scheduled local reminders remain available.
9. Avoid high-frequency remote polling from millions of phones. Use conditional fetch, push invalidation, batching and cache TTLs.
10. Do not call third-party APIs from each Compose card or during composition. Fetch via repositories, batch and cache.
11. Plan observability with user privacy: redact tokens, message body, precise location and personal religious progress from logs.
12. Establish capacity targets and load tests before claiming the system handles millions.
