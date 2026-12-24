import assert from 'node:assert/strict';

const base = (process.argv[2] ?? 'http://localhost:8787').replace(/\/$/, '');
let passed = 0;
async function test(name, run) {
  await run();
  passed++;
  console.log(`PASS ${name}`);
}
async function api(path, { key, body, raw, status = 200, method = 'POST', headers = {} } = {}) {
  const response = await fetch(`${base}${path}`, {
    method,
    headers: { 'Content-Type': 'application/json', ...(key ? { 'X-Sync-Key': key } : {}), ...headers },
    body: raw ?? (body === undefined ? undefined : JSON.stringify(body)),
    signal: AbortSignal.timeout(60_000),
  });
  const text = await response.text();
  assert.equal(response.status, status, `${method} ${path}: expected ${status}, got ${response.status}: ${text.slice(0, 300)}`);
  assert.equal(response.headers.get('access-control-allow-origin'), '*');
  return text ? JSON.parse(text) : null;
}
const sync = (key, body = {}, status = 200) => api('/api/v1/sync', { key, body, status });
const createAccount = async () => {
  const { syncKey } = await api('/api/v1/account', { status: 201 });
  assert.match(syncKey, /^[0-9A-HJKMNP-TV-Z]{24}$/);
  return syncKey;
};
const sorted = entities => entities.map(entity => entity.id).sort();
const future = offset => Date.now() + offset;
let key;
let otherKey;
let cursor;
let list;
let task;

try {
  await test('health and root landing page', async () => {
    const health = await api('/api/v1/health', { method: 'GET' });
    assert.equal(health.ok, true);
    assert(Number.isSafeInteger(health.time));
    const root = await fetch(base, { signal: AbortSignal.timeout(20_000) });
    assert.equal(root.status, 200);
    assert.match(root.headers.get('content-type'), /text\/html/);
    assert.match(await root.text(), /Kui Tasks/);
    assert.deepEqual(await api('/api/v1/missing', { method: 'GET', status: 404 }), { error: 'not_found' });
  });

  await test('CORS preflight', async () => {
    const response = await fetch(`${base}/api/v1/sync`, {
      method: 'OPTIONS',
      headers: { Origin: 'https://example.com', 'Access-Control-Request-Headers': 'content-type,x-sync-key' },
    });
    assert.equal(response.status, 204);
    assert.equal(response.headers.get('access-control-allow-origin'), '*');
    assert.equal(response.headers.get('access-control-allow-headers'), 'content-type, x-sync-key');
    assert.equal(response.headers.get('access-control-allow-methods'), 'GET,POST,OPTIONS');
  });

  await test('create independent 120-bit sync keys', async () => {
    key = await createAccount();
    otherKey = await createAccount();
    assert.notEqual(key, otherKey);
  });

  await test('missing, malformed, and unknown keys return 401', async () => {
    for (const candidate of [undefined, 'invalid', '000000000000000000000000']) {
      assert.deepEqual(await sync(candidate, {}, 401), { error: 'unauthorized' });
    }
  });

  await test('push list and complete task JSON, preserve extension fields', async () => {
    const stamp = Date.now() - 10_000;
    list = { id: 'list-1', name: '工作', color: '#5B6EF5', icon: 'briefcase', order: 2, updatedAt: stamp, extra: { nested: ['保留', 1] } };
    task = {
      id: 'task-1', listId: list.id, title: '明天提交计划', notes: 'Details\n第二行', dueAt: stamp + 86_400_000,
      remindAt: stamp + 80_000_000, priority: 3, tags: ['工作', '计划'], completed: false, completedAt: null,
      parentId: null, order: 1, repeat: { frequency: 'weekly' }, createdAt: stamp - 1_000, updatedAt: stamp + 1,
      extension: { untouched: true },
    };
    const result = await sync(key, { since: 0, lists: [list], tasks: [task] });
    assert.deepEqual(result.lists, [{ ...list, deleted: false }]);
    assert.deepEqual(result.tasks, [{ ...task, deleted: false }]);
    assert(result.now > task.updatedAt);
    cursor = result.now;
  });

  await test('account isolation and identical entity IDs in another account', async () => {
    const empty = await sync(otherKey);
    assert.deepEqual(empty.lists, []);
    assert.deepEqual(empty.tasks, []);
    const separate = await sync(otherKey, { tasks: [{ id: task.id, title: 'Other account only', updatedAt: 1 }] });
    assert.equal(separate.tasks[0].title, 'Other account only');
    const own = await sync(key);
    assert.equal(own.tasks[0].title, task.title);
  });

  await test('missing arrays, grouped lowercase key, no-op incremental pull', async () => {
    const grouped = key.toLowerCase().match(/.{1,6}/g).join('-');
    const result = await sync(grouped, { since: cursor });
    assert.deepEqual(result.lists, []);
    assert.deepEqual(result.tasks, []);
    assert(result.now > cursor);
    cursor = result.now;
  });

  await test('incremental update returns only the new task version', async () => {
    task = { ...task, title: 'Updated on device B', completed: true, completedAt: cursor + 1, updatedAt: cursor + 1 };
    const result = await sync(key, { since: cursor, tasks: [task] });
    assert.deepEqual(result.lists, []);
    assert.deepEqual(result.tasks, [{ ...task, deleted: false }]);
    assert(result.now > task.updatedAt);
    cursor = result.now;
  });

  await test('older and equal timestamps never overwrite or create changes', async () => {
    for (const updatedAt of [task.updatedAt - 1, task.updatedAt]) {
      const result = await sync(key, { since: cursor, tasks: [{ ...task, title: 'Must not win', updatedAt }] });
      assert.deepEqual(result.tasks, []);
      cursor = result.now;
    }
    const result = await sync(key);
    assert.equal(result.tasks.find(item => item.id === task.id).title, task.title);
  });

  await test('tombstones remain durable and stale resurrection is ignored', async () => {
    task = { ...task, deleted: true, updatedAt: cursor + 1 };
    const result = await sync(key, { since: cursor, tasks: [task] });
    assert.deepEqual(result.tasks, [task]);
    cursor = result.now;
    const stale = await sync(key, { since: cursor, tasks: [{ ...task, deleted: false, updatedAt: task.updatedAt - 1 }] });
    assert.deepEqual(stale.tasks, []);
    assert.equal((await sync(key)).tasks.find(item => item.id === task.id).deleted, true);
  });

  await test('late offline writes older than the cursor are still delivered', async () => {
    const before = await sync(key);
    const offline = { id: 'offline-old', title: 'Written while offline', updatedAt: 1 };
    await sync(key, { since: before.now, tasks: [offline] });
    const unread = await sync(key, { since: before.now });
    assert.deepEqual(unread.tasks, [{ ...offline, deleted: false }]);
  });

  await test('duplicate IDs resolve strictly by the highest updatedAt', async () => {
    const stamp = future(10_000);
    const result = await sync(key, { tasks: [
      { id: 'duplicate', title: 'Winner', updatedAt: stamp + 2 },
      { id: 'duplicate', title: 'Older', updatedAt: stamp },
      { id: 'duplicate', title: 'Equal ignored', updatedAt: stamp + 2 },
    ] });
    assert.equal(result.tasks.filter(item => item.id === 'duplicate').length, 1);
    assert.equal(result.tasks.find(item => item.id === 'duplicate').title, 'Winner');
  });

  await test('concurrent push/pull cannot lose an unread write behind its cursor', async () => {
    const baseline = await sync(key);
    const pushPromises = Array.from({ length: 12 }, (_, index) => sync(key, {
      since: baseline.now,
      tasks: [{ id: `concurrent-${index}`, title: `Device ${index}`, updatedAt: index + 1 }],
    }));
    const [snapshot, ...writes] = await Promise.all([sync(key, { since: baseline.now }), ...pushPromises]);
    const next = await sync(key, { since: snapshot.now });
    const observed = new Set([...snapshot.tasks, ...next.tasks].map(item => item.id));
    for (let index = 0; index < writes.length; index++) assert(observed.has(`concurrent-${index}`), `Lost concurrent-${index}`);
    const settled = await sync(key);
    const clean = await sync(key, { since: settled.now });
    assert.deepEqual(clean.tasks, []);
    assert.deepEqual(clean.lists, []);
  });

  await test('concurrent conflicts converge to maximum updatedAt', async () => {
    const stamp = future(20_000);
    await Promise.all(Array.from({ length: 8 }, (_, index) => sync(key, {
      tasks: [{ id: 'race', title: `Version ${index}`, updatedAt: stamp + index }],
    })));
    const result = await sync(key);
    assert.equal(result.tasks.find(item => item.id === 'race').title, 'Version 7');
    for (let index = 1; index < result.tasks.length; index++) {
      assert(result.tasks[index - 1].updatedAt <= result.tasks[index].updatedAt);
    }
    assert(result.now > stamp + 7);
  });

  await test('invalid JSON, timestamps, entities, and array types return 400 atomically', async () => {
    await api('/api/v1/sync', { key, raw: '{', status: 400 });
    for (const body of [null, [], { since: -1 }, { since: '0' }, { since: 0.5 }, { lists: {} },
      { tasks: [{ id: '', updatedAt: 1 }] }, { tasks: [{ id: 'x', updatedAt: '1' }] },
      { tasks: [{ id: 'x', updatedAt: Number.MAX_SAFE_INTEGER }] },
      { tasks: [{ id: 'x', updatedAt: Number.MAX_SAFE_INTEGER - 1 }] },
      { tasks: [{ id: 'invalid-batch', updatedAt: 1 }, { id: '', updatedAt: 2 }] }]) {
      await sync(key, body, 400);
    }
    assert(!(await sync(key)).tasks.some(item => item.id === 'invalid-batch'));
  });

  await test('request entity and byte limits return 413', async () => {
    await sync(key, { tasks: Array.from({ length: 2001 }, (_, index) => ({ id: `oversize-${index}`, updatedAt: 1 })) }, 413);
    const raw = JSON.stringify({ tasks: [{ id: 'large-body', updatedAt: 1, notes: 'x'.repeat(1024 * 1024) }] });
    await api('/api/v1/sync', { key, raw, status: 413 });
    // Streaming prevents Content-Length from being the only size protection.
    const chunked = new ReadableStream({ start(controller) {
      const chunk = new TextEncoder().encode(' '.repeat(65_536));
      for (let index = 0; index < 17; index++) controller.enqueue(chunk);
      controller.close();
    } });
    const response = await fetch(`${base}/api/v1/sync`, {
      method: 'POST', headers: { 'X-Sync-Key': key }, body: chunked, duplex: 'half', signal: AbortSignal.timeout(30_000),
    });
    assert.equal(response.status, 413);
  });

  await test('maximum 2000-entity push is accepted in one transaction', async () => {
    const bulkKey = await createAccount();
    const tasks = Array.from({ length: 2000 }, (_, index) => ({ id: `bulk-${index}`, updatedAt: index }));
    const result = await sync(bulkKey, { tasks });
    assert.equal(result.tasks.length, 2000);
    assert.deepEqual(sorted(result.tasks), sorted(tasks));
  });

  // Opt-in so routine smoke tests do not create 20,000 production rows.
  if (process.env.KUI_TEST_QUOTA === '1') {
    await test('20000-entity quota, transactional rollback, updates at capacity', async () => {
      const quotaKey = await createAccount();
      let now = 0;
      for (let batch = 0; batch < 10; batch++) {
        const tasks = Array.from({ length: 2000 }, (_, index) => ({ id: `quota-${batch * 2000 + index}`, updatedAt: 1 }));
        now = (await sync(quotaKey, { since: now, tasks })).now;
      }
      await sync(quotaKey, { since: now, tasks: [
        { id: 'quota-0', title: 'Must roll back', updatedAt: 2 },
        { id: 'over-quota', updatedAt: 2 },
      ] }, 413);
      const unchanged = await sync(quotaKey, { since: now });
      assert.deepEqual(unchanged.tasks, []);
      const updated = await sync(quotaKey, { since: now, tasks: [{ id: 'quota-0', title: 'Update at capacity', updatedAt: 3 }] });
      assert.equal(updated.tasks[0].title, 'Update at capacity');
      assert.equal((await sync(quotaKey)).tasks.length, 20_000);
    });
  }
  console.log(`\n${passed} tests passed against ${base}`);
} catch (error) {
  console.error(`FAIL after ${passed} tests:`, error);
  process.exitCode = 1;
}
