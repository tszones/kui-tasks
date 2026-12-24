const MAX_BODY_BYTES = 1024 * 1024;
const MAX_PUSH_ENTITIES = 2000;
const MAX_ENTITY_TIMESTAMP = 8_640_000_000_000_000; // JavaScript Date range; leave clock headroom.
const SYNC_ALPHABET = '0123456789ABCDEFGHJKMNPQRSTVWXYZ';
const CORS_HEADERS = {
  'Access-Control-Allow-Origin': '*',
  'Access-Control-Allow-Headers': 'content-type, x-sync-key',
  'Access-Control-Allow-Methods': 'GET,POST,OPTIONS',
  'Access-Control-Max-Age': '86400',
};

const HOME = `<!doctype html>
<html lang="en"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Kui Tasks</title><style>
:root{color-scheme:light dark;font:18px/1.6 system-ui,sans-serif}
body{max-width:640px;margin:15vh auto;padding:24px}h1{font-size:48px;letter-spacing:-2px;margin:0}
p{max-width:540px}a{color:inherit}small{opacity:.65}
</style><main><h1>Kui Tasks</h1>
<p>A calm home for your tasks, lists, and plans. Built with Kotlin Multiplatform and Kui, with private sync across your devices.</p>
<p>Android APK and desktop releases are coming soon.</p>
<p><a href="/api/v1/health">API health</a> · <a href="https://github.com/tszones/kui-tasks">Source and releases</a></p>
<small>Your sync code is your account key. Keep it somewhere safe.</small></main></html>`;

type Entity = Record<string, unknown> & {
  id: string;
  updatedAt: number;
  deleted: boolean;
};
type Incoming = { kind: 'list' | 'task'; entity: Entity };
type StoredRow = { kind: 'list' | 'task'; json: string };

class HttpError extends Error {
  constructor(public status: number, public code: string) {
    super(code);
  }
}

function json(value: unknown, status = 200): Response {
  return Response.json(value, {
    status,
    headers: { ...CORS_HEADERS, 'Cache-Control': 'no-store' },
  });
}

function isObject(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function isTimestamp(value: unknown): value is number {
  return typeof value === 'number' && Number.isSafeInteger(value) && value >= 0 && value < Number.MAX_SAFE_INTEGER;
}

async function hashSyncKey(key: string): Promise<string> {
  const hash = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(key));
  return Array.from(new Uint8Array(hash), byte => byte.toString(16).padStart(2, '0')).join('');
}

function normalizeSyncKey(value: string | null): string {
  return (value ?? '').replace(/[\s-]/g, '').toUpperCase().replace(/O/g, '0').replace(/[IL]/g, '1');
}

async function createAccount(env: Env): Promise<Response> {
  // 24 independent uniform base32 symbols = 120 bits of entropy.
  const syncKey = Array.from(crypto.getRandomValues(new Uint8Array(24)), byte => SYNC_ALPHABET[byte & 31]).join('');
  await env.DB.prepare('INSERT INTO accounts (id, sync_key_hash, created_at) VALUES (?, ?, ?)')
    .bind(crypto.randomUUID(), await hashSyncKey(syncKey), Date.now()).run();
  return json({ syncKey }, 201);
}

async function readBody(request: Request): Promise<unknown> {
  const declared = request.headers.get('content-length');
  if (declared !== null && Number(declared) > MAX_BODY_BYTES) throw new HttpError(413, 'body_too_large');
  if (!request.body) throw new HttpError(400, 'invalid_json');

  const reader = request.body.getReader();
  const chunks: Uint8Array[] = [];
  let size = 0;
  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      size += value.byteLength;
      if (size > MAX_BODY_BYTES) {
        await reader.cancel();
        throw new HttpError(413, 'body_too_large');
      }
      chunks.push(value);
    }
  } finally {
    reader.releaseLock();
  }

  const bytes = new Uint8Array(size);
  let offset = 0;
  for (const chunk of chunks) {
    bytes.set(chunk, offset);
    offset += chunk.byteLength;
  }
  try {
    return JSON.parse(new TextDecoder('utf-8', { fatal: true }).decode(bytes));
  } catch {
    throw new HttpError(400, 'invalid_json');
  }
}

function parseSync(body: unknown): { since: number; incoming: Incoming[]; maxUpdatedAt: number } {
  if (!isObject(body)) throw new HttpError(400, 'invalid_body');
  const since = body.since ?? 0;
  if (!isTimestamp(since)) throw new HttpError(400, 'invalid_since');
  const lists: unknown = body.lists ?? [];
  const tasks: unknown = body.tasks ?? [];
  if (!Array.isArray(lists) || !Array.isArray(tasks)) throw new HttpError(400, 'invalid_entities');
  if (lists.length + tasks.length > MAX_PUSH_ENTITIES) throw new HttpError(413, 'too_many_entities');

  const incoming: Incoming[] = [];
  let maxUpdatedAt = 0;
  for (const [kind, values] of [['list', lists], ['task', tasks]] as const) {
    for (const value of values) {
      if (!isObject(value) || typeof value.id !== 'string' || value.id.trim().length === 0 || !isTimestamp(value.updatedAt) || value.updatedAt > MAX_ENTITY_TIMESTAMP) {
        throw new HttpError(400, 'invalid_entity');
      }
      const entity: Entity = { ...value, id: value.id, updatedAt: value.updatedAt, deleted: value.deleted === true };
      incoming.push({ kind, entity });
      maxUpdatedAt = Math.max(maxUpdatedAt, entity.updatedAt);
    }
  }
  return { since, incoming, maxUpdatedAt };
}

async function sync(request: Request, env: Env): Promise<Response> {
  const key = normalizeSyncKey(request.headers.get('X-Sync-Key'));
  if (!/^[0-9A-HJKMNP-TV-Z]{24}$/.test(key)) throw new HttpError(401, 'unauthorized');

  // Always start on the primary so newly created accounts are immediately visible,
  // including when D1 read replication is enabled in the future.
  const db = env.DB.withSession('first-primary');
  const account = await db.prepare('SELECT id FROM accounts WHERE sync_key_hash = ?')
    .bind(await hashSyncKey(key)).first<{ id: string }>();
  if (!account) throw new HttpError(401, 'unauthorized');
  const { since, incoming, maxUpdatedAt } = parseSync(await readBody(request));
  const serverNow = Date.now();

  // D1 batches are atomic: the clock, all upserts, and the pull snapshot either
  // commit together or roll back together. No concurrent write can slip between
  // selecting the response watermark and selecting its entities.
  const results = await db.batch([
    db.prepare(`UPDATE accounts
      SET sync_clock = MAX(sync_clock + 1, ?, ?), last_seen_at = ?
      WHERE id = ? RETURNING sync_clock AS now`)
      .bind(serverNow, maxUpdatedAt + 1, serverNow, account.id),
    db.prepare(`INSERT INTO entities (account_id, kind, id, updated_at, deleted, json, changed_at)
      SELECT ?1, json_extract(value, '$.kind'), json_extract(value, '$.entity.id'),
        json_extract(value, '$.entity.updatedAt'), json_extract(value, '$.entity.deleted'),
        json_extract(value, '$.entity'), (SELECT sync_clock FROM accounts WHERE id = ?1)
      FROM json_each(?2) WHERE 1
      ON CONFLICT (account_id, kind, id) DO UPDATE SET
        updated_at = excluded.updated_at, deleted = excluded.deleted,
        json = excluded.json, changed_at = excluded.changed_at
      WHERE excluded.updated_at > entities.updated_at`)
      .bind(account.id, JSON.stringify(incoming)),
    db.prepare(`SELECT kind, json FROM entities
      WHERE account_id = ?1 AND changed_at <= (SELECT sync_clock FROM accounts WHERE id = ?1)
        AND (?2 = 0 OR changed_at > ?2 OR updated_at > ?2)
      ORDER BY updated_at ASC, kind ASC, id ASC`)
      .bind(account.id, since),
  ]);

  const clock = results[0]?.results[0] as { now: number } | undefined;
  if (!clock) throw new Error('missing_sync_clock');
  const lists: Entity[] = [];
  const tasks: Entity[] = [];
  for (const row of (results[2]?.results ?? []) as StoredRow[]) {
    (row.kind === 'list' ? lists : tasks).push(JSON.parse(row.json) as Entity);
  }
  return json({ now: clock.now, lists, tasks });
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    try {
      if (request.method === 'OPTIONS') return new Response(null, { status: 204, headers: CORS_HEADERS });
      const { pathname } = new URL(request.url);
      if (pathname === '/api/v1/health' && request.method === 'GET') return json({ ok: true, time: Date.now() });
      if (pathname === '/api/v1/account' && request.method === 'POST') return await createAccount(env);
      if (pathname === '/api/v1/sync' && request.method === 'POST') return await sync(request, env);
      if (pathname === '/' && request.method === 'GET') {
        return new Response(HOME, {
          headers: {
            ...CORS_HEADERS,
            'Content-Type': 'text/html; charset=utf-8',
            'Content-Security-Policy': "default-src 'none'; style-src 'unsafe-inline'; base-uri 'none'; frame-ancestors 'none'",
            'X-Content-Type-Options': 'nosniff',
          },
        });
      }
      return json({ error: 'not_found' }, 404);
    } catch (error) {
      if (error instanceof HttpError) return json({ error: error.code }, error.status);
      // Do not log request headers, keys, account hashes, or entity contents.
      const message = error instanceof Error ? error.message : '';
      const cause = error instanceof Error && error.cause instanceof Error ? error.cause.message : '';
      if (`${message} ${cause}`.includes('account_entity_limit')) return json({ error: 'account_entity_limit' }, 413);
      console.error(JSON.stringify({ event: 'request_failed', code: 'internal_error' }));
      return json({ error: 'internal_error' }, 500);
    }
  },
} satisfies ExportedHandler<Env>;
