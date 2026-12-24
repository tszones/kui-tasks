# Deployment and validation

Recorded on **2026-12-24 UTC**, against the implementation in this branch.

## Deployed service

- Landing page: https://tasks.tszones.com/
- Health: https://tasks.tszones.com/api/v1/health
- Worker: `kui-tasks-api`
- Worker version: `11194a8d-c83e-457e-88b7-8894d757f575`
- D1: `kui-tasks-db`, ID `73a49489-562a-42d4-8613-86b0b47e8cff`
- Custom domain provisioned by Wrangler, including its DNS binding.
- Wrangler `4.177.0`; compatibility date `2026-12-24`; Bun `1.5.0`; TypeScript `5.9.3`; Workers types `5.20261217.1`.
- Migration `0001_init.sql` applied successfully to local and remote D1 using `wrangler d1 migrations apply`.

Actual `curl --fail-with-body -i https://tasks.tszones.com/api/v1/health` output, with transport-specific headers omitted:

```text
HTTP/2 200
content-type: application/json
access-control-allow-origin: *
cache-control: no-store
access-control-allow-headers: content-type, x-sync-key
access-control-allow-methods: GET,POST,OPTIONS
access-control-max-age: 86400

{"ok":true,"time":1798077250166}
```

The production D1 was queried after redeploying the Worker: earlier smoke data remained present (3 accounts, 2,018 entities including one tombstone), and all account credential digest lengths were 64 hex characters. No key/hash values were printed. This confirms data persistence across Worker deployments; the subsequent final smoke suite added its own disposable accounts.

## Production end-to-end run

Command from the repository root:

```sh
node server/test.mjs https://tasks.tszones.com
```

Final deployment output (exit 0):

```text
PASS health and root landing page
PASS CORS preflight
PASS create independent 120-bit sync keys
PASS missing, malformed, and unknown keys return 401
PASS push list and complete task JSON, preserve extension fields
PASS account isolation and identical entity IDs in another account
PASS missing arrays, grouped lowercase key, no-op incremental pull
PASS incremental update returns only the new task version
PASS older and equal timestamps never overwrite or create changes
PASS tombstones remain durable and stale resurrection is ignored
PASS late offline writes older than the cursor are still delivered
PASS duplicate IDs resolve strictly by the highest updatedAt
PASS concurrent push/pull cannot lose an unread write behind its cursor
PASS concurrent conflicts converge to maximum updatedAt
PASS invalid JSON, timestamps, entities, and array types return 400 atomically
PASS request entity and byte limits return 413
PASS maximum 2000-entity push is accepted in one transaction

17 tests passed against https://tasks.tszones.com
```

The unread-write test races a pull with 12 uploads whose timestamps are older than the cursor, then follows that pull's returned cursor and checks that the combined responses include all 12 writes. Another test races eight versions of one task and verifies that the largest timestamp wins. Both oversized Content-Length requests and chunked bodies are checked.

## Local capacity and rollback run

With `bunx wrangler dev --port 8787` running against migrated local D1:

```sh
KUI_TEST_QUOTA=1 node server/test.mjs http://localhost:8787
```

All of the same 17 tests passed, followed by:

```text
PASS 20000-entity quota, transactional rollback, updates at capacity

18 tests passed against http://localhost:8787
```

The quota test inserts ten batches of 2,000 rows, attempts a transaction that updates an existing row and then exceeds capacity, verifies that the earlier update rolled back, verifies an existing row can still be updated, and finally reads exactly 20,000 entities. The capacity test was intentionally run locally rather than adding 20,000 orphan production rows.

## Static/build validation

All exited 0:

```sh
cd server
bun install --frozen-lockfile
bun run check
bunx wrangler types src/env.d.ts --include-runtime false --check
bunx wrangler deploy --dry-run --outdir dist
```

Wrangler dry-run bundle: **8.52 KiB**, **3.31 KiB gzip**. Config/schema validation and the real deployment both succeeded. Generated dependencies, local D1 state, and bundles are ignored by the repository's existing `.gitignore`; this change only adds files under `server/`.

## Integration notes and remaining scope

Clients can use the deployed API immediately. Persist the exact response `now` only after merging the response; use it as the next `since`, and merge incoming entities by `id`/`updatedAt`. The server adds internal monotonic change timestamps so old offline uploads and concurrent writes cannot disappear behind that cursor, while preserving client timestamps and the original request/response format.

No backend deployment blocker remains. Client integration/real-device sync is owned by the client workstream. Code recovery/rotation, automatic tombstone expiry, per-IP abuse limits, and pagination remain outside this release's implemented backend scope. The landing page deliberately says Android and desktop releases are coming soon until their download artifacts are available.
