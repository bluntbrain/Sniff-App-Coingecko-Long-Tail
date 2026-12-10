// Local checks for the proxy. Runs the handler with a fake fetch, no network.
//   node proxy/test.mjs
import { createRequire } from 'node:module';
import assert from 'node:assert/strict';

const require = createRequire(import.meta.url);

process.env.COINGECKO_API_KEY = 'test-coingecko-value';
delete process.env.OPENROUTER_API_KEY;
delete process.env.APP_SHARED_SECRET;

const { handler, _reset, _parseNetworks, _slimIncluded } = require('./netlify/functions/api.js');

const ADDR = 'So11111111111111111111111111111111111111112';
const POOL = '58oQChx4yWmvKdwLLZzBi4ChoCc2fqCUWBkwMihLYQo2';

// What the fake CoinGecko says its networks are. Tests can change it or make it fail.
const NETWORKS = {
  data: [
    { id: 'eth', type: 'network', attributes: { name: 'Ethereum', coingecko_asset_platform_id: 'ethereum' } },
    { id: 'bsc', type: 'network', attributes: { name: 'BNB Chain', coingecko_asset_platform_id: 'binance-smart-chain' } },
    { id: 'solana', type: 'network', attributes: { name: 'Solana', coingecko_asset_platform_id: 'solana' } },
    { id: 'sui-network', type: 'network', attributes: { name: 'Sui Network', coingecko_asset_platform_id: 'sui' } },
  ],
};
let networksStatus = 200;
let networkCalls = 0;

let calls = [];
let nextResponse = null;
globalThis.fetch = async (url, options) => {
  if (String(url).includes('/onchain/networks?page=')) {
    networkCalls++;
    return new Response(JSON.stringify(NETWORKS), { status: networksStatus });
  }
  calls.push({ url: String(url), options });
  if (nextResponse) return nextResponse;
  return new Response(JSON.stringify({ data: { id: 'fake' } }), { status: 200 });
};

let ipCounter = 0;
function req(path, opts = {}) {
  return handler({
    httpMethod: opts.method || 'GET',
    path,
    headers: { 'x-nf-client-connection-ip': opts.ip || `10.0.0.${++ipCounter}`, ...(opts.headers || {}) },
    queryStringParameters: opts.query || {},
    body: opts.body || null,
  });
}

const tests = [];
const test = (name, fn) => tests.push([name, fn]);

test('ping returns ok', async () => {
  const r = await req('/api/ping');
  assert.equal(r.statusCode, 200);
  assert.deepEqual(JSON.parse(r.body), { ok: true });
  assert.equal(r.headers['Access-Control-Allow-Origin'], '*');
  assert.ok(r.headers['x-sniff-plan']);
  assert.equal(calls.length, 0);
});

test('every allow-listed route forwards to CoinGecko with the key header', async () => {
  const S = '/onchain/networks/solana';
  const paths = [
    `${S}/tokens/${ADDR}/info`,
    `${S}/tokens/${ADDR}`,
    `${S}/tokens/${ADDR}/pools`,
    `${S}/tokens/${ADDR}/top_holders`,
    `${S}/pools/${POOL}`,
    `${S}/pools/${POOL}/ohlcv/hour`,
    `${S}/pools/${POOL}/trades`,
    `${S}/trending_pools`,
    '/onchain/search/pools',
    '/onchain/pools/megafilter',
  ];
  for (const p of paths) {
    calls = [];
    const r = await req('/api' + p);
    assert.equal(r.statusCode, 200, p);
    assert.equal(calls.length, 1, p);
    assert.ok(calls[0].url.startsWith('https://pro-api.coingecko.com/api/v3' + p), calls[0].url);
    assert.equal(calls[0].options.headers['x-cg-pro-api-key'], 'test-coingecko-value');
    assert.equal(calls[0].options.method, 'GET');
  }
});

test('function path prefix also works', async () => {
  const r = await req('/.netlify/functions/api/ping');
  assert.equal(r.statusCode, 200);
});

test('anything off the allow-list is 404 and never reaches upstream', async () => {
  for (const p of [
    '/api/coins/markets',
    '/api/simple/price',
    '/api/key',
    '/api/onchain/networks',
    '/api/onchain/networks/eth',
    '/api/onchain/networks/eth/tokens',
    '/api/onchain/networks/eth/dexes',
    '/api/onchain/networks/solana/tokens/' + ADDR + '/info/extra',
    '/api/onchain/networks/solana/pools/' + POOL + '/../../../key',
    '/api/',
  ]) {
    calls = [];
    const r = await req(p);
    assert.equal(r.statusCode, 404, p);
    assert.equal(calls.length, 0, p);
  }
});

test('bad address and timeframe are rejected', async () => {
  calls = [];
  for (const bad of ['abc', '0OIl' + 'a'.repeat(40), 'a'.repeat(45), '%2e%2e', ADDR.slice(0, 31)]) {
    const r = await req(`/api/onchain/networks/solana/tokens/${bad}/info`);
    assert.equal(r.statusCode, 400, bad);
    assert.equal(JSON.parse(r.body).error, 'invalid_address');
  }
  const r = await req(`/api/onchain/networks/solana/pools/${POOL}/ohlcv/week`);
  assert.equal(r.statusCode, 400);
  assert.equal(JSON.parse(r.body).error, 'invalid_timeframe');
  assert.equal(calls.length, 0);
});

test('only allow-listed query params are forwarded', async () => {
  calls = [];
  const r = await req(`/api/onchain/networks/solana/pools/${POOL}/ohlcv/day`, {
    query: { limit: '30', aggregate: '1', x_cg_pro_api_key: 'nope', evil: '1' },
  });
  assert.equal(r.statusCode, 200);
  const u = new URL(calls[0].url);
  assert.deepEqual([...u.searchParams.keys()].sort(), ['aggregate', 'limit']);

  calls = [];
  const bad = await req(`/api/onchain/networks/solana/pools/${POOL}/ohlcv/day`, { query: { limit: '30&x=1' } });
  assert.equal(bad.statusCode, 400);
  assert.equal(calls.length, 0);

  calls = [];
  await req('/api/onchain/search/pools', { query: { query: 'bonk' } });
  assert.equal(new URL(calls[0].url).searchParams.get('network'), 'solana');

  calls = [];
  await req('/api/onchain/pools/megafilter', { query: { reserve_in_usd_min: '50000', nope: '1' } });
  const mega = new URL(calls[0].url);
  assert.equal(mega.searchParams.get('networks'), 'solana');
  assert.equal(mega.searchParams.get('reserve_in_usd_min'), '50000');
  assert.equal(mega.searchParams.get('nope'), null);
});

test('cache headers: 60s for token data, 1 hour for OHLCV, and memory cache hits', async () => {
  _reset();
  calls = [];
  const a = await req(`/api/onchain/networks/solana/tokens/${ADDR}`);
  assert.match(a.headers['Cache-Control'], /s-maxage=60\b/);
  assert.equal(a.headers['x-sniff-cache'], 'miss');
  const b = await req(`/api/onchain/networks/solana/tokens/${ADDR}`);
  assert.equal(b.headers['x-sniff-cache'], 'hit');
  assert.equal(calls.length, 1);
  const c = await req(`/api/onchain/networks/solana/pools/${POOL}/ohlcv/hour`);
  assert.match(c.headers['Cache-Control'], /s-maxage=3600\b/);
});

test('upstream error bodies are never echoed', async () => {
  _reset();
  nextResponse = new Response('{"error":"bad key test-coingecko-value"}', { status: 401 });
  const r = await req(`/api/onchain/networks/solana/tokens/${ADDR}/info`);
  nextResponse = null;
  assert.equal(r.statusCode, 502);
  assert.ok(!r.body.includes('test-coingecko-value'));
  assert.equal(r.headers['Cache-Control'], 'no-store');
});

test('bodies and other methods are rejected', async () => {
  assert.equal((await req('/api/ping', { body: '{"a":1}' })).statusCode, 400);
  assert.equal((await req('/api/ping', { method: 'POST' })).statusCode, 405);
  assert.equal((await req('/api/ping', { method: 'DELETE' })).statusCode, 405);
  assert.equal((await req('/api/ping', { method: 'OPTIONS' })).statusCode, 204);
});

test('rate limit: 30 per minute per IP', async () => {
  _reset();
  for (let i = 0; i < 30; i++) {
    assert.equal((await req('/api/ping', { ip: '9.9.9.9' })).statusCode, 200, `request ${i + 1}`);
  }
  const blocked = await req('/api/ping', { ip: '9.9.9.9' });
  assert.equal(blocked.statusCode, 429);
  assert.ok(Number(blocked.headers['Retry-After']) > 0);
  assert.equal((await req('/api/ping', { ip: '9.9.9.10' })).statusCode, 200);
});

test('shared secret is enforced when set', async () => {
  _reset();
  process.env.APP_SHARED_SECRET = 'test-shared-value';
  assert.equal((await req('/api/ping')).statusCode, 401);
  assert.equal((await req('/api/ping', { headers: { 'x-sniff-key': 'wrong' } })).statusCode, 401);
  assert.equal((await req('/api/ping', { headers: { 'x-sniff-key': 'test-shared-value' } })).statusCode, 200);
  delete process.env.APP_SHARED_SECRET;
});

test('missing CoinGecko key gives 503', async () => {
  _reset();
  const saved = process.env.COINGECKO_API_KEY;
  delete process.env.COINGECKO_API_KEY;
  const r = await req(`/api/onchain/networks/solana/tokens/${ADDR}/info`);
  process.env.COINGECKO_API_KEY = saved;
  assert.equal(r.statusCode, 503);
});

test('explain: 503 without key, validates input, returns one sentence', async () => {
  _reset();
  const body = JSON.stringify({ verdict: 'danger', reasons: ['Top 10 wallets hold 80%', 'Liquidity is tiny'] });
  assert.equal((await req('/api/explain', { method: 'POST', body })).statusCode, 503);
  assert.equal((await req('/api/explain')).statusCode, 405);

  process.env.OPENROUTER_API_KEY = 'test-openrouter-value';
  assert.equal((await req('/api/explain', { method: 'POST', body: 'x'.repeat(1025) })).statusCode, 413);
  assert.equal((await req('/api/explain', { method: 'POST', body: '{not json' })).statusCode, 400);
  assert.equal(
    (await req('/api/explain', { method: 'POST', body: JSON.stringify({ verdict: 'moon', reasons: ['x'] }) })).statusCode,
    400,
  );
  assert.equal(
    (await req('/api/explain', { method: 'POST', body: JSON.stringify({ verdict: 'danger', reasons: [] }) })).statusCode,
    400,
  );

  calls = [];
  nextResponse = new Response(
    JSON.stringify({ choices: [{ message: { content: 'Looks dangerous: a few wallets hold most of it.\nExtra line' } }] }),
    { status: 200 },
  );
  const ok = await req('/api/explain', { method: 'POST', body });
  nextResponse = null;
  assert.equal(ok.statusCode, 200);
  const out = JSON.parse(ok.body);
  assert.equal(out.verdict, 'danger');
  assert.equal(out.sentence, 'Looks dangerous: a few wallets hold most of it.');
  assert.equal(calls[0].url, 'https://openrouter.ai/api/v1/chat/completions');
  assert.equal(calls[0].options.headers.Authorization, 'Bearer test-openrouter-value');
  assert.ok(!ok.body.includes('test-openrouter-value'));
  assert.equal(calls[0].options.body.includes('"max_tokens":48'), true);

  // The same verdict and reasons are answered from memory, without asking the model again.
  const again = await req('/api/explain', { method: 'POST', body });
  assert.equal(again.statusCode, 200);
  assert.equal(again.headers['x-sniff-cache'], 'hit');
  assert.equal(again.body, ok.body);
  assert.equal(calls.length, 1);

  const five = JSON.stringify({ verdict: 'danger', reasons: ['a', 'b', 'c', 'd', 'e'] });
  assert.equal((await req('/api/explain', { method: 'POST', body: five })).statusCode, 400);
  const long = JSON.stringify({ verdict: 'danger', reasons: ['x'.repeat(201)] });
  assert.equal((await req('/api/explain', { method: 'POST', body: long })).statusCode, 400);
  delete process.env.OPENROUTER_API_KEY;
});

test('explain has its own stricter limit per IP and a shared one', async () => {
  _reset();
  process.env.OPENROUTER_API_KEY = 'test-openrouter-value';
  nextResponse = null;
  const answer = () => new Response(JSON.stringify({ choices: [{ message: { content: 'Careful: it is very new.' } }] }), { status: 200 });
  const body = (i) => JSON.stringify({ verdict: 'careful', reasons: [`Reason number ${i}`] });
  const post = async (i, ip) => {
    nextResponse = answer();
    const r = await req('/api/explain', { method: 'POST', body: body(i), ip });
    nextResponse = null;
    return r;
  };
  for (let i = 0; i < 6; i++) assert.equal((await post(i, '7.7.7.7')).statusCode, 200);
  const blocked = await post(99, '7.7.7.7');
  assert.equal(blocked.statusCode, 429);
  assert.deepEqual(JSON.parse(blocked.body), { error: 'rate_limited' });
  assert.ok(Number(blocked.headers['Retry-After']) > 0);
  // The same IP can still use the other routes, and another IP can still ask.
  assert.equal((await req('/api/ping', { ip: '7.7.7.7' })).statusCode, 200);
  assert.equal((await post(100, '7.7.7.8')).statusCode, 200);

  // Many different callers together are capped too (60 fresh questions a minute).
  _reset();
  calls = [];
  let ok = 0;
  let limited = 0;
  for (let i = 0; i < 70; i++) {
    const r = await post(i, `8.8.${i}.1`);
    if (r.statusCode === 200) ok++;
    if (r.statusCode === 429) limited++;
  }
  assert.equal(ok, 60);
  assert.equal(limited, 10);
  assert.equal(calls.length, 60);
  delete process.env.OPENROUTER_API_KEY;
});

test('oversized paths, queries and bad addresses are refused before any upstream call', async () => {
  _reset();
  calls = [];
  assert.equal((await req('/api/' + 'a'.repeat(300))).statusCode, 400);
  assert.equal((await req(`/api/onchain/networks/solana/tokens/${'1'.repeat(45)}/info`)).statusCode, 400);
  assert.equal((await req('/api/onchain/networks/solana/tokens/0OIl0OIl0OIl0OIl0OIl0OIl0OIl0OIl0OIl/info')).statusCode, 400);
  assert.equal((await req('/api/onchain/search/pools', { query: { query: 'x'.repeat(129) } })).statusCode, 400);
  assert.equal((await req('/api/onchain/search/pools', { query: { query: 'bonk' } })).statusCode, 200);
  const fat = {};
  for (const k of ['sort', 'include', 'dexes', 'checks', 'reserve_in_usd_min', 'reserve_in_usd_max', 'fdv_usd_min']) fat[k] = 'a'.repeat(100);
  assert.equal((await req('/api/onchain/pools/megafilter', { query: fat })).statusCode, 400);
  assert.equal(calls.length, 1);
  assert.equal((await req(`/api/onchain/networks/solana/tokens/${ADDR}/info`, { method: 'GET', body: '{}' })).statusCode, 400);
});

const EVM = '0xdac17f958d2ee523a2206206994597c13d831ec7';

test('networks: the allowlist is parsed from CoinGecko and served at /api/networks', async () => {
  _reset();
  networkCalls = 0;
  const r = await req('/api/networks');
  assert.equal(r.statusCode, 200);
  assert.deepEqual(JSON.parse(r.body).data, [
    { id: 'eth', name: 'Ethereum' },
    { id: 'bsc', name: 'BNB Chain' },
    { id: 'solana', name: 'Solana' },
    { id: 'sui-network', name: 'Sui Network' },
  ]);
  assert.equal(r.headers['Cache-Control'], 'public, max-age=3600, s-maxage=3600');
  // Kept for an hour: a second call does not ask CoinGecko again.
  await req('/api/networks');
  assert.equal(networkCalls, 1);

  // Parsing drops anything that is not a plain network id, and survives junk.
  assert.deepEqual(
    _parseNetworks(JSON.stringify({ data: [{ id: 'base', attributes: { name: ' Base ' } }, { id: '../x' }, { id: 'UPPER' }, null, { id: 'ton' }] })),
    [{ id: 'base', name: 'Base' }, { id: 'ton', name: 'ton' }],
  );
  assert.equal(_parseNetworks('not json'), null);
  assert.equal(_parseNetworks('{"data":{}}'), null);
});

test('networks: a listed network is forwarded, an unknown one is a 400 and never reaches upstream', async () => {
  _reset();
  calls = [];
  const ok = await req(`/api/onchain/networks/eth/tokens/${EVM}/info`);
  assert.equal(ok.statusCode, 200);
  assert.equal(calls[0].url, `https://pro-api.coingecko.com/api/v3/onchain/networks/eth/tokens/${EVM}/info`);
  assert.equal((await req(`/api/onchain/networks/eth/tokens/${EVM}/top_holders`)).statusCode, 200);
  assert.equal((await req(`/api/onchain/networks/bsc/trending_pools`)).statusCode, 200);

  calls = [];
  for (const bad of ['notachain', 'ETH', 'eth%2F..', '..', 'a'.repeat(60)]) {
    const r = await req(`/api/onchain/networks/${bad}/tokens/${EVM}/info`);
    assert.equal(r.statusCode, 400, bad);
    assert.equal(JSON.parse(r.body).error, 'invalid_network', bad);
  }
  // An address can never smuggle in a path or a query.
  for (const bad of ['..', 'a/b', 'x?y=1', '%2e%2e%2fkey', 'a'.repeat(201)]) {
    const r = await req(`/api/onchain/networks/eth/tokens/${bad}/info`);
    assert.ok(r.statusCode === 400 || r.statusCode === 404, bad);
  }
  assert.equal(calls.length, 0);
});

test('networks: Solana behaves as before and never needs the list', async () => {
  _reset();
  calls = [];
  networkCalls = 0;
  networksStatus = 500;
  const r = await req(`/api/onchain/networks/solana/tokens/${ADDR}/info`);
  assert.equal(r.statusCode, 200);
  assert.equal(calls[0].url, `https://pro-api.coingecko.com/api/v3/onchain/networks/solana/tokens/${ADDR}/info`);
  // Solana still insists on a Solana-shaped address.
  assert.equal((await req(`/api/onchain/networks/solana/tokens/${EVM}/info`)).statusCode, 400);
  assert.equal(networkCalls, 0);
  // With the list unavailable, other networks are refused, not waved through.
  const other = await req(`/api/onchain/networks/eth/tokens/${EVM}/info`);
  assert.equal(other.statusCode, 503);
  assert.equal(JSON.parse(other.body).error, 'networks_unavailable');
  assert.equal((await req('/api/networks')).statusCode, 503);
  networksStatus = 200;
});

test('networks: search and megafilter take a network, default to Solana, and search can look everywhere', async () => {
  _reset();
  const param = async (path, query, name) => {
    calls = [];
    const r = await req(path, { query });
    return { status: r.statusCode, value: calls.length ? new URL(calls[0].url).searchParams.get(name) : undefined };
  };
  assert.deepEqual(await param('/api/onchain/search/pools', { query: 'x' }, 'network'), { status: 200, value: 'solana' });
  assert.deepEqual(await param('/api/onchain/search/pools', { query: 'x', network: 'eth' }, 'network'), { status: 200, value: 'eth' });
  assert.deepEqual(await param('/api/onchain/search/pools', { query: EVM, network: 'all' }, 'network'), { status: 200, value: null });
  assert.deepEqual(await param('/api/onchain/search/pools', { query: 'x', network: 'nope' }, 'network'), { status: 400, value: undefined });
  assert.deepEqual(await param('/api/onchain/pools/megafilter', {}, 'networks'), { status: 200, value: 'solana' });
  assert.deepEqual(await param('/api/onchain/pools/megafilter', { networks: 'eth,bsc' }, 'networks'), { status: 200, value: 'eth,bsc' });
  assert.deepEqual(await param('/api/onchain/pools/megafilter', { networks: 'eth,nope' }, 'networks'), { status: 400, value: undefined });
  assert.deepEqual(await param('/api/onchain/pools/megafilter', { networks: 'all' }, 'networks'), { status: 400, value: undefined });
});

test('networks: the memory cache is kept per network', async () => {
  _reset();
  calls = [];
  const a = await req('/api/onchain/networks/eth/trending_pools');
  const b = await req('/api/onchain/networks/bsc/trending_pools');
  const c = await req('/api/onchain/networks/eth/trending_pools');
  assert.equal(a.headers['x-sniff-cache'], 'miss');
  assert.equal(b.headers['x-sniff-cache'], 'miss');
  assert.equal(c.headers['x-sniff-cache'], 'hit');
  assert.equal(calls.length, 2);
  calls = [];
  await req('/api/onchain/search/pools', { query: { query: 'x' } });
  await req('/api/onchain/search/pools', { query: { query: 'x', network: 'eth' } });
  await req('/api/onchain/search/pools', { query: { query: 'x', network: 'all' } });
  assert.equal(calls.length, 3);
});

test('images: included tokens are cut down to id, name, symbol and image, and kept in the cache', async () => {
  _reset();
  calls = [];
  const upstream = {
    data: [{ id: 'solana_pool', type: 'pool', attributes: { name: 'TWO / SOL' } }],
    included: [
      {
        id: 'solana_7jHGjfwer6d7eMjvPuHJdxpRxsQk7TDZ7BxVyHEFpump',
        type: 'token',
        attributes: {
          address: '7jHGjfwer6d7eMjvPuHJdxpRxsQk7TDZ7BxVyHEFpump',
          name: 'TwoStrangers',
          symbol: 'TWO',
          decimals: 6,
          image_url: 'https://assets.geckoterminal.com/sje2wjw2pf30losm0bzis3h7mwup',
          coingecko_coin_id: null,
        },
      },
      { id: 'solana_noimage', type: 'token', attributes: { address: 'noimage', name: 'Plain', symbol: 'PLN', image_url: 'missing.png' } },
      { id: 'solana_http', type: 'token', attributes: { name: 'Http', symbol: 'HTP', image_url: 'http://example.com/a.png' } },
      { id: 'solana_script', type: 'token', attributes: { name: 'Js', symbol: 'JS', image_url: 'javascript:alert(1)' } },
      { id: 'raydium', type: 'dex', attributes: { name: 'Raydium' } },
    ],
  };
  nextResponse = new Response(JSON.stringify(upstream), { status: 200 });
  const res = await req('/api/onchain/networks/solana/trending_pools', { query: { include: 'base_token' } });
  nextResponse = null;
  assert.equal(res.statusCode, 200);
  assert.ok(calls[0].url.includes('include=base_token'));
  const body = JSON.parse(res.body);
  assert.deepEqual(body.data, upstream.data);
  assert.equal(body.included.length, 4);
  assert.deepEqual(body.included[0], {
    id: 'solana_7jHGjfwer6d7eMjvPuHJdxpRxsQk7TDZ7BxVyHEFpump',
    type: 'token',
    attributes: {
      address: '7jHGjfwer6d7eMjvPuHJdxpRxsQk7TDZ7BxVyHEFpump',
      name: 'TwoStrangers',
      symbol: 'TWO',
      image_url: 'https://assets.geckoterminal.com/sje2wjw2pf30losm0bzis3h7mwup',
    },
  });
  // No image, or one that is not a plain https link: the field is left out, never invented.
  for (const item of body.included.slice(1)) assert.equal('image_url' in item.attributes, false);

  const again = await req('/api/onchain/networks/solana/trending_pools', { query: { include: 'base_token' } });
  assert.equal(again.headers['x-sniff-cache'], 'hit');
  assert.equal(again.body, res.body);
  assert.equal(calls.length, 1);

  // Search and megafilter are slimmed the same way. A token's own page is passed on as it is.
  for (const path of ['/api/onchain/search/pools', '/api/onchain/pools/megafilter']) {
    nextResponse = new Response(JSON.stringify(upstream), { status: 200 });
    const r = await req(path, { query: { query: 'x', include: 'base_token' } });
    assert.equal(JSON.parse(r.body).included.length, 4);
  }
  nextResponse = new Response(JSON.stringify(upstream), { status: 200 });
  const info = await req(`/api/onchain/networks/solana/tokens/${ADDR}/info`);
  nextResponse = null;
  assert.equal(JSON.parse(info.body).included.length, 5);
  assert.deepEqual(_slimIncluded([null, 3, { type: 'token' }]), []);
});

let failed = 0;
for (const [name, fn] of tests) {
  try {
    await fn();
    console.log(`ok    ${name}`);
  } catch (e) {
    failed++;
    console.log(`FAIL  ${name}\n      ${e.message}`);
  }
}
console.log(`\n${tests.length - failed}/${tests.length} passed`);
process.exit(failed ? 1 : 0);
