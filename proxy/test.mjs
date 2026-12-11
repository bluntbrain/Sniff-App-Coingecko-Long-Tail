// Local checks for the proxy. Runs the handler with a fake fetch, no network.
//   node proxy/test.mjs
import { createRequire } from 'node:module';
import assert from 'node:assert/strict';

const require = createRequire(import.meta.url);

process.env.COINGECKO_API_KEY = 'test-coingecko-value';
delete process.env.OPENROUTER_API_KEY;
delete process.env.APP_SHARED_SECRET;

const { handler, _reset, _parseNetworks, _slimIncluded, _xPostRef } = require('./netlify/functions/api.js');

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
// When set, answers every fetch. The resolve tests use it to play both the model and CoinGecko.
let router = null;
globalThis.fetch = async (url, options) => {
  if (String(url).includes('/onchain/networks?page=')) {
    networkCalls++;
    return new Response(JSON.stringify(NETWORKS), { status: networksStatus });
  }
  calls.push({ url: String(url), options });
  if (router) return router(String(url), options);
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

// ---- /api/resolve ----

const BONK = 'DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263';
const WIF = 'EKpQGSJtjMFqKZ9KQanSqYXRcF8fBopzLHYxdM65zcjm';
const PEPE = '0x6982508145454Ce325dDbE47a25d4ec3d2311933';
const resolveBody = (text) => JSON.stringify({ text });
const resolve = (text, opts = {}) => req('/api/resolve', { method: 'POST', body: resolveBody(text), ...opts });
const modelCalls = () => calls.filter((c) => c.url.includes('openrouter.ai'));
const searchCalls = () => calls.filter((c) => c.url.includes('/onchain/search/pools'));

function modelSays(reply) {
  return new Response(JSON.stringify({ choices: [{ message: { content: typeof reply === 'string' ? reply : JSON.stringify(reply) } }] }), { status: 200 });
}
const candidate = (over) => ({ symbol: '', name: '', chain: null, address: null, confidence: 'high', evidence: 'x', ...over });

// A fake search answer. Each pool: [network, base address, base symbol, reserve, quote symbol].
function searchSays(pools) {
  const included = new Map();
  const data = pools.map(([network, address, symbol, reserve, quote = 'SOL'], i) => {
    const base = `${network}_${address}`;
    const quoteId = `${network}_quote${quote}`;
    included.set(base, { id: base, type: 'token', attributes: { address, symbol, name: `${symbol} coin` } });
    included.set(quoteId, { id: quoteId, type: 'token', attributes: { address: `quote${quote}`, symbol: quote, name: quote } });
    return {
      id: `${network}_pool${i}`,
      type: 'pool',
      attributes: { name: `${symbol} / ${quote}`, reserve_in_usd: String(reserve) },
      relationships: { base_token: { data: { id: base, type: 'token' } }, quote_token: { data: { id: quoteId, type: 'token' } } },
    };
  });
  return new Response(JSON.stringify({ data, included: [...included.values()] }), { status: 200 });
}

// Each resolve test starts with empty caches, counters and call list.
function fresh() {
  _reset();
  calls = [];
  router = null;
  nextResponse = null;
}

// Plays the model and CoinGecko for one test.
function play(reply, pools) {
  router = (url) => (url.includes('openrouter.ai') ? modelSays(reply) : searchSays(pools || []));
}

test('resolve: needs both keys, POST only, and a small JSON body with text', async () => {
  fresh();
  delete process.env.OPENROUTER_API_KEY;
  assert.equal((await resolve('$WIF')).statusCode, 503);
  process.env.OPENROUTER_API_KEY = 'test-openrouter-value';
  assert.equal((await req('/api/resolve')).statusCode, 405);
  for (const body of ['', '{not json', '[]', JSON.stringify({ text: 5 }), JSON.stringify({ text: '   ' }), JSON.stringify({ text: 'x'.repeat(4097) })]) {
    const r = await req('/api/resolve', { method: 'POST', body });
    assert.equal(r.statusCode, 400, body.slice(0, 20));
  }
  assert.equal(calls.length, 0);
});

test('resolve: one model call, with a strict JSON schema, and the key never comes back', async () => {
  fresh();
  play({ post_about_a_token: true, tokens: [candidate({ symbol: 'WIF' })] }, [['solana', WIF, 'WIF', 1000]]);
  const r = await resolve('aping $WIF today ' + 'z'.repeat(3000));
  assert.equal(r.statusCode, 200);
  assert.equal(modelCalls().length, 1);
  const sent = JSON.parse(modelCalls()[0].options.body);
  assert.equal(sent.temperature, 0);
  assert.equal(sent.max_tokens, 300);
  assert.equal(sent.response_format.type, 'json_schema');
  assert.equal(sent.response_format.json_schema.strict, true);
  assert.equal(sent.response_format.json_schema.schema.additionalProperties, false);
  assert.deepEqual(sent.response_format.json_schema.schema.properties.tokens.items.required, ['symbol', 'name', 'chain', 'address', 'confidence', 'evidence']);
  assert.deepEqual(sent.provider, { require_parameters: true });
  // The text is cut to 2000 characters before it goes anywhere.
  assert.ok(sent.messages[1].content.length < 2100);
  assert.equal(modelCalls()[0].options.headers.Authorization, 'Bearer test-openrouter-value');
  assert.ok(!r.body.includes('test-openrouter-value') && !r.body.includes('test-coingecko-value'));
  const body = JSON.parse(r.body);
  assert.equal(body.status, 'resolved');
  assert.deepEqual(body.token, { network: 'solana', address: WIF, symbol: 'WIF', name: 'WIF coin', liquidity_usd: 1000, confidence: 'high' });
  assert.equal(body.reason, null);
});

test('resolve: an address that is not in the text is dropped and never looked up', async () => {
  fresh();
  // The model made the address up.
  play({ post_about_a_token: true, tokens: [candidate({ symbol: 'BONK', address: BONK })] }, [['solana', BONK, 'BONK', 5000]]);
  let body = JSON.parse((await resolve('BONK is flying')).body);
  assert.deepEqual(body, { status: 'none', token: null, candidates: [], reason: 'no_token' });
  assert.equal(searchCalls().length, 0);

  // The model "corrected" one character of an address that is in the text.
  const typo = BONK.slice(0, -1) + '4';
  play({ post_about_a_token: true, tokens: [candidate({ symbol: 'BONK', address: BONK })] }, [['solana', BONK, 'BONK', 5000]]);
  body = JSON.parse((await resolve(`buy ${typo} now`)).body);
  assert.equal(body.status, 'none');
  assert.equal(searchCalls().length, 0);

  // In the text, but not the shape of an address.
  play({ post_about_a_token: true, tokens: [candidate({ address: 'notanaddress' })] });
  body = JSON.parse((await resolve('notanaddress is the one')).body);
  assert.equal(body.status, 'none');
  assert.equal(searchCalls().length, 0);

  // A symbol the text never mentions is the model's guess. Also dropped.
  play({ post_about_a_token: true, tokens: [candidate({ symbol: 'WIF' })] }, [['solana', WIF, 'WIF', 1000]]);
  body = JSON.parse((await resolve('that dog with the hat is going places')).body);
  assert.equal(body.status, 'none');
  assert.equal(searchCalls().length, 0);
});

test('resolve: an address copied from the text must also be a token on CoinGecko', async () => {
  fresh();
  // A text this long with an address would normally be handled in the app. The proxy still checks it.
  play({ post_about_a_token: true, tokens: [candidate({ address: PEPE })] }, [['eth', PEPE.toLowerCase(), 'PEPE', 900], ['base', PEPE.toLowerCase(), 'PEPE', 40]]);
  let body = JSON.parse((await resolve(`ca: ${PEPE}`)).body);
  // The same address is a token on two networks, so the person picks.
  assert.equal(body.status, 'choose');
  assert.deepEqual(body.candidates.map((c) => c.network), ['eth', 'base']);
  assert.ok(searchCalls()[0].url.includes(`query=${PEPE}`));
  assert.ok(!searchCalls()[0].url.includes('network='));

  // CoinGecko knows no token at that address.
  play({ post_about_a_token: true, tokens: [candidate({ address: BONK })] }, [['solana', WIF, 'BONK', 900]]);
  body = JSON.parse((await resolve(`look ${BONK}`)).body);
  assert.deepEqual(body, { status: 'none', token: null, candidates: [], reason: 'no_token' });
  assert.ok(searchCalls().at(-1).url.includes('network=solana'));
});

test('resolve: a symbol is matched exactly and ranked by the money in its pools', async () => {
  fresh();
  const A = 'A'.repeat(43) + '1';
  const B = 'B'.repeat(43) + '1';
  const C = 'C'.repeat(43) + '1';
  const D = 'D'.repeat(43) + '1';
  play({ post_about_a_token: true, tokens: [candidate({ symbol: '$wif' })] }, [
    ['solana', A, 'WIF', 100],
    ['solana', D, 'WIFE', 99999], // a near name: not a match
    ['solana', B, 'wif', 500],
    ['solana', A, 'WIF', 50],
    ['base', C, 'WIF', 10],
    ['solana', 'E'.repeat(44), 'WIF', 5],
    ['solana', 'F'.repeat(44), 'SOL', 77777, 'WIF'], // WIF is only the other side of this pool
  ]);
  const r = await resolve('$WIF is the play');
  const body = JSON.parse(r.body);
  assert.equal(body.status, 'choose');
  assert.equal(body.token, null);
  assert.deepEqual(body.candidates.map((c) => [c.address, c.liquidity_usd]), [[B, 500], [A, 150], [C, 10]]);
  assert.ok(searchCalls()[0].url.includes('query=wif'));

  // The model named the chain, so only that chain is searched.
  play({ post_about_a_token: true, tokens: [candidate({ symbol: 'WIF', chain: 'Solana' })] }, [['solana', A, 'WIF', 100]]);
  assert.equal(JSON.parse((await resolve('WIF on solana!')).body).status, 'resolved');
  assert.ok(searchCalls().at(-1).url.includes('network=solana'));

  // One match, but the model was not sure: the person is asked, nothing is checked for them.
  play({ post_about_a_token: true, tokens: [candidate({ symbol: 'WIF', confidence: 'medium' })] }, [['solana', A, 'WIF', 100]]);
  const unsure = JSON.parse((await resolve('maybe WIF?')).body);
  assert.equal(unsure.status, 'choose');
  assert.equal(unsure.token, null);

  // Two tokens in one post: the most liquid match of each, in the model's order.
  router = (url) => {
    if (url.includes('openrouter.ai')) return modelSays({ post_about_a_token: true, tokens: [candidate({ symbol: 'WIF' }), candidate({ symbol: 'BONK' })] });
    return url.includes('query=BONK') ? searchSays([['solana', BONK, 'BONK', 9]]) : searchSays([['solana', A, 'WIF', 1], ['solana', B, 'WIF', 2]]);
  };
  const two = JSON.parse((await resolve('WIF or BONK')).body);
  assert.equal(two.status, 'choose');
  assert.deepEqual(two.candidates.map((c) => c.address), [B, BONK]);
});

// The four posts that came back wrong on the deploy preview, with the fake model and the fake
// search answering the way the real ones did then.
const REAL_WIF_ROWS = [
  ['solana', WIF, '$WIF', 3390223.2337], // dogwifhat. Its symbol on chain has the $ in it.
  ['solana', '6JrR1iqPdinYTNvNPWTR2P7' + 'x'.repeat(21), 'wifout', 19084.936],
  ['robinhood', '0x5173b8ea6923c2d402' + '0'.repeat(22), 'WIF', 52213.1309], // World is Flat
  ['robinhood', '0xe49a1c3033ecc6b804' + '0'.repeat(22), 'WIF', 21312.7401], // RobinWifHat
  ['solana', '21AErpiB8uSb94oQKRcwuHq' + 'y'.repeat(21), 'Wif', 19325.3435], // Dog wif hat
  ['solana', WIF, '$WIF', 86040.745],
  ['solana', '4y3oUrsJfSp431R3wJrWiaL' + 'z'.repeat(21), 'WIFE', 29490.0442],
];
const REAL_BONK_ROWS = [
  ['solana', BONK, 'Bonk', 190129.7126],
  ['solana', BONK, 'Bonk', 185253.869],
  ['bsc', '0x84dd2953de23408f8711c1a3' + '0'.repeat(16), 'BONK', 31079.3755], // BonkPopcat
  ['solana', '5Htub56zFC6gyp4UKKjEb21' + 'x'.repeat(21), 'SAVIOUR', 164677.2935],
];

test('resolve: a cashtag in a sentence is found even when the model reports nothing', async () => {
  fresh();
  // The real model answered these with an empty list.
  for (const text of ['aping $BONK lfg', '$BONK is pumping hard today, aping now']) {
    play({ post_about_a_token: false, tokens: [] }, REAL_BONK_ROWS);
    const body = JSON.parse((await resolve(text)).body);
    assert.equal(body.status, 'choose', text);
    assert.equal(body.candidates[0].address, BONK, text);
    // Found by the proxy, not vouched for by the model: offered, never checked unasked.
    assert.equal(body.token, null);
    assert.ok(body.candidates.every((c) => c.confidence === 'medium'));
  }

  play({ post_about_a_token: false, tokens: [] }, [['solana', 'So11111111111111111111111111111111111111112', 'SOL', 14555508.2831]]);
  const sol = JSON.parse((await resolve('$SOL to 500 by friday')).body);
  assert.equal(sol.status, 'choose');
  assert.equal(sol.candidates[0].symbol, 'SOL');
  // "$500" is a price, not a cashtag: one search, for SOL.
  assert.equal(searchCalls().filter((c) => c.url.includes('query=500')).length, 0);

  // The model sends "" where it means no address. That is no address, not a made-up one.
  play({ post_about_a_token: true, tokens: [candidate({ symbol: 'BONK', address: '' })] }, REAL_BONK_ROWS);
  const empty = JSON.parse((await resolve('BONK looks strong')).body);
  assert.equal(empty.status, 'choose');
  assert.equal(empty.candidates[0].address, BONK);

  // A cashtag the model did report is not added twice, and keeps the model's confidence.
  calls = [];
  play({ post_about_a_token: true, tokens: [candidate({ symbol: 'BONK' })] }, [['solana', BONK, 'Bonk', 5]]);
  const once = JSON.parse((await resolve('$BONK only')).body);
  assert.equal(once.status, 'resolved');
  assert.equal(searchCalls().length, 1);

  // No cashtag and nothing from the model is still nothing.
  play({ post_about_a_token: false, tokens: [] });
  assert.equal(JSON.parse((await resolve('gm, price is $500 today')).body).reason, 'no_token');
});

test('resolve: the real dogwifhat is offered for $WIF, though its symbol on chain is "$WIF"', async () => {
  fresh();
  for (const text of ['$WIF', '$WIF just flipped everything']) {
    play({ post_about_a_token: true, tokens: [candidate({ symbol: 'WIF' })] }, REAL_WIF_ROWS);
    const body = JSON.parse((await resolve(text)).body);
    assert.equal(body.status, 'choose', text);
    assert.deepEqual(body.candidates.map((c) => [c.network, c.symbol]), [['solana', '$WIF'], ['robinhood', 'WIF'], ['robinhood', 'WIF']]);
    assert.equal(body.candidates[0].address, WIF);
    assert.equal(body.candidates[0].liquidity_usd, 3390223.2337 + 86040.745);
  }
});

// The post the X tests read: its words as X's syndication endpoint gave them.
const PUMP_MINT = '8wbxHYCKbGimALpDvNkxcvzGm1tAG4GN69Jzfejtpump';
const X_LINK = 'https://x.com/paullegend_/status/1998765432109876543?s=20';
const xPostSays = (text, urls = []) =>
  new Response(JSON.stringify({ __typename: 'Tweet', text, user: { screen_name: 'paullegend_' }, entities: { urls } }), { status: 200 });
const xCalls = () => calls.filter((c) => c.url.includes('cdn.syndication.twimg.com'));
// Plays X, the model and CoinGecko for one test.
function playX(post, reply, pools) {
  router = (url) => {
    if (url.includes('cdn.syndication.twimg.com')) return typeof post === 'function' ? post() : post;
    if (url.includes('openrouter.ai')) return modelSays(reply);
    return searchSays(pools || []);
  };
}

test('resolve: an X link to a post carrying a pump.fun address resolves to that mint on solana, with no model', async () => {
  fresh();
  playX(xPostSays(`@Pumpfun Holy solana:${PUMP_MINT} https://t.co/AbCdEf1234`), null, [['solana', PUMP_MINT, 'HOLY', 42000]]);
  const r = await resolve(X_LINK);
  assert.equal(r.statusCode, 200);
  const body = JSON.parse(r.body);
  assert.equal(body.status, 'resolved');
  assert.equal(body.reason, null);
  assert.deepEqual(body.token, { network: 'solana', address: PUMP_MINT, symbol: 'HOLY', name: 'HOLY coin', liquidity_usd: 42000, confidence: 'high' });
  assert.equal(modelCalls().length, 0);
  // The post was asked for by its id, with a browser user agent and no key of ours.
  assert.equal(xCalls().length, 1);
  assert.equal(xCalls()[0].url, 'https://cdn.syndication.twimg.com/tweet-result?id=1998765432109876543&token=a');
  assert.ok(/Mozilla/.test(xCalls()[0].options.headers['user-agent']));
  assert.ok(!JSON.stringify(xCalls()[0].options.headers).includes('test-'));

  // Early posts have short ids. They are X posts too.
  assert.deepEqual(_xPostRef('https://x.com/jack/status/20'), { id: '20' });

  // The same post again, by its twitter.com link: read from memory, X is not asked twice.
  assert.equal(JSON.parse((await resolve('https://twitter.com/i/web/status/1998765432109876543')).body).token.address, PUMP_MINT);
  assert.equal(xCalls().length, 1);

  // A mint CoinGecko has no pool for yet is still the answer: the check itself says what is known.
  fresh();
  playX(xPostSays(`Holy solana:${PUMP_MINT}`), null, []);
  const fresh1 = JSON.parse((await resolve(X_LINK)).body);
  assert.equal(fresh1.status, 'resolved');
  assert.deepEqual(fresh1.token, { network: 'solana', address: PUMP_MINT, symbol: null, name: null, liquidity_usd: 0, confidence: 'high' });
  assert.equal(modelCalls().length, 0);

  // An address that sits only inside a link the post carries is found too.
  fresh();
  playX(xPostSays('look at this https://t.co/AbCdEf1234', [{ url: 'https://t.co/AbCdEf1234', expanded_url: `https://pump.fun/coin/${PUMP_MINT}` }]), null, [['solana', PUMP_MINT, 'HOLY', 42000]]);
  assert.equal(JSON.parse((await resolve(X_LINK)).body).token.address, PUMP_MINT);
});

test('resolve: a t.co link is followed one step, and only to an X post', async () => {
  fresh();
  router = (url) => {
    if (url.startsWith('https://t.co/')) return new Response('', { status: 301, headers: { location: 'https://x.com/paullegend_/status/1998765432109876543' } });
    if (url.includes('cdn.syndication.twimg.com')) return xPostSays(`Holy solana:${PUMP_MINT}`);
    return searchSays([['solana', PUMP_MINT, 'HOLY', 42000]]);
  };
  const r = await resolve('https://t.co/AbCdEf1234');
  assert.equal(JSON.parse(r.body).token.address, PUMP_MINT);
  assert.equal(calls.find((c) => c.url.startsWith('https://t.co/')).options.redirect, 'manual');

  // A short link that leads somewhere else is not followed any further and nothing there is read.
  fresh();
  router = (url) => (url.startsWith('https://t.co/') ? new Response('', { status: 301, headers: { location: 'https://evil.example/steal' } }) : searchSays([]));
  const other = await resolve('https://t.co/ZzZz999999');
  assert.equal(JSON.parse(other.body).reason, 'link_only');
  assert.equal(other.headers['x-sniff-source'], 'post_unavailable');
  assert.equal(calls.length, 1);
});

test('resolve: an X link to a post that names a token with no address goes through the model', async () => {
  fresh();
  playX(xPostSays('$WIF is going to melt faces this week https://t.co/AbCdEf1234'), { post_about_a_token: true, tokens: [candidate({ symbol: 'WIF', name: 'dogwifhat', chain: 'solana' })] }, [['solana', WIF, 'WIF', 9000000]]);
  const r = await resolve(X_LINK);
  const body = JSON.parse(r.body);
  assert.equal(body.status, 'resolved');
  assert.equal(body.token.address, WIF);
  assert.equal(body.token.network, 'solana');
  assert.equal(modelCalls().length, 1);
  // The model was given the post's words, not the bare link.
  assert.ok(modelCalls()[0].options.body.includes('melt faces'));

  // A post that was read and names no token is no_token, which is true this time.
  fresh();
  playX(xPostSays('good morning everyone, coffee first'), { post_about_a_token: false, tokens: [] });
  assert.deepEqual(JSON.parse((await resolve(X_LINK)).body), { status: 'none', token: null, candidates: [], reason: 'no_token' });

  // A post that is itself only a link or a picture is no_token too, and the model is not asked.
  fresh();
  playX(xPostSays('https://t.co/AbCdEf1234'), { post_about_a_token: false, tokens: [] });
  assert.equal(JSON.parse((await resolve(X_LINK)).body).reason, 'no_token');
  assert.equal(modelCalls().length, 0);
});

test('resolve: an X link whose post cannot be fetched is link_only, marked unavailable, never "no token"', async () => {
  const unavailable = { status: 'none', token: null, candidates: [], reason: 'link_only' };
  const failures = [
    () => new Response('{"error":"secret upstream detail"}', { status: 429 }),
    () => new Response('', { status: 404 }),
    () => new Response('<html>not json</html>', { status: 200 }),
    () => new Response(JSON.stringify({ __typename: 'TweetTombstone' }), { status: 200 }),
    () => {
      throw new Error('network down with secret detail');
    },
  ];
  for (const fail of failures) {
    fresh();
    playX(fail, { post_about_a_token: false, tokens: [] });
    const r = await resolve(X_LINK);
    assert.equal(r.statusCode, 200);
    assert.deepEqual(JSON.parse(r.body), unavailable);
    assert.equal(r.headers['x-sniff-source'], 'post_unavailable');
    assert.ok(!r.body.includes('secret'));
    assert.equal(modelCalls().length, 0);
    assert.equal(searchCalls().length, 0);
  }

  // A failed fetch is remembered only briefly, and never breaks shared text on the same route.
  playX(xPostSays('unused'), { post_about_a_token: true, tokens: [candidate({ symbol: 'WIF' })] }, [['solana', WIF, 'WIF', 9000000]]);
  assert.equal(JSON.parse((await resolve('is $WIF any good')).body).token.address, WIF);
});

test('resolve: a link that is not an X post is link_only and nothing is fetched', async () => {
  fresh();
  playX(xPostSays(`Holy solana:${PUMP_MINT}`), { post_about_a_token: false, tokens: [] });
  for (const text of [
    'https://example.com/some/page',
    'https://www.youtube.com/watch?v=dQw4w9WgXcQ',
    'https://x.com/paullegend_', // a profile, not a post
    'https://x.com.evil.example/a/status/1998765432109876543',
    'https://evil.example/x.com/a/status/1998765432109876543',
  ]) {
    const r = await resolve(text);
    assert.deepEqual(JSON.parse(r.body), { status: 'none', token: null, candidates: [], reason: 'link_only' }, text);
    assert.ok(!r.headers['x-sniff-source']);
  }
  assert.equal(calls.length, 0);
});

test('resolve: no token in the post', async () => {
  fresh();
  play({ post_about_a_token: false, tokens: [] });
  assert.equal(JSON.parse((await resolve('good morning everyone')).body).reason, 'no_token');
  // Says it is about a token but names none on CoinGecko.
  play({ post_about_a_token: true, tokens: [candidate({ symbol: 'ZZZ' })] }, []);
  assert.equal(JSON.parse((await resolve('ZZZ soon')).body).reason, 'no_token');
});

test('resolve: a model error becomes model_unavailable, with nothing passed on and nothing cached', async () => {
  fresh();
  const text = 'is $WIF any good';
  router = (url) => (url.includes('openrouter.ai') ? new Response('{"error":"secret upstream detail"}', { status: 500 }) : searchSays([]));
  let r = await resolve(text);
  assert.equal(r.statusCode, 200);
  assert.deepEqual(JSON.parse(r.body), { status: 'none', token: null, candidates: [], reason: 'model_unavailable' });
  assert.ok(!r.body.includes('secret'));

  router = () => {
    throw new Error('network down with secret detail');
  };
  r = await resolve(text);
  assert.deepEqual(JSON.parse(r.body).reason, 'model_unavailable');
  assert.ok(!r.body.includes('secret'));

  // Replies that are not the schema: free text, a wrong type, an unknown confidence.
  for (const reply of ['Sure! The token is WIF.', { post_about_a_token: 'yes', tokens: [] }, { post_about_a_token: true, tokens: [candidate({ symbol: 'WIF', confidence: 'certain' })] }]) {
    play(reply, [['solana', WIF, 'WIF', 1]]);
    assert.equal(JSON.parse((await resolve(text)).body).reason, 'model_unavailable');
    assert.equal(searchCalls().length, 0);
    calls = [];
  }

  // None of those were cached: a good reply now is used.
  play({ post_about_a_token: true, tokens: [candidate({ symbol: 'WIF' })] }, [['solana', WIF, 'WIF', 1]]);
  r = await resolve(text);
  assert.equal(r.headers['x-sniff-cache'], 'miss');
  assert.equal(JSON.parse(r.body).status, 'resolved');
});

test('resolve: the same text is answered from the cache for 10 minutes', async () => {
  fresh();
  play({ post_about_a_token: true, tokens: [candidate({ symbol: 'WIF' })] }, [['solana', WIF, 'WIF', 1]]);
  const first = await resolve('WIF  to the moon');
  assert.equal(first.headers['x-sniff-cache'], 'miss');
  // Same words with different spacing and capitals.
  const again = await resolve('  wif to the\nMOON ');
  assert.equal(again.headers['x-sniff-cache'], 'hit');
  assert.equal(again.body, first.body);
  assert.equal(modelCalls().length, 1);
  assert.equal(searchCalls().length, 1);
});

test('resolve has its own limit per IP and a shared one', async () => {
  fresh();
  play({ post_about_a_token: false, tokens: [] });
  const ip = '10.9.9.9';
  for (let i = 0; i < 6; i++) assert.equal((await resolve(`post number ${i}`, { ip })).statusCode, 200);
  const blocked = await resolve('post number 7', { ip });
  assert.equal(blocked.statusCode, 429);
  assert.ok(Number(blocked.headers['Retry-After']) >= 1);
  assert.equal(modelCalls().length, 6);

  // Cached answers and link-only posts do not use the shared budget. Fresh ones do.
  _reset();
  calls = [];
  for (let i = 0; i < 60; i++) assert.equal((await resolve(`fresh post ${i}`)).statusCode, 200);
  assert.equal((await resolve('fresh post 0')).headers['x-sniff-cache'], 'hit');
  assert.equal((await resolve('https://x.com/a/status/1')).statusCode, 200);
  assert.equal((await resolve('one post too many')).statusCode, 429);
  assert.equal(modelCalls().length, 60);
  delete process.env.OPENROUTER_API_KEY;
  fresh();
});

let failed = 0;
test('coin search: only the query is forwarded and only four coin fields come back', async () => {
  _reset();
  calls = [];
  nextResponse = new Response(
    JSON.stringify({
      coins: [
        { id: 'bonk', name: 'Bonk', api_symbol: 'bonk', symbol: 'BONK', market_cap_rank: 60, thumb: 'https://x/y.png', large: 'z' },
        { id: 'bonk-2', name: 'Other Bonk', symbol: 'BONK', market_cap_rank: null },
        { id: null, name: 'broken', symbol: 'B' },
      ],
      exchanges: [{ id: 'some-exchange' }],
      categories: [{ id: 1 }],
      nfts: [{ id: 'n' }],
    }),
    { status: 200 },
  );
  const r = await req('/api/search', { query: { query: 'BONK', vs: 'usd' } });
  nextResponse = null;
  assert.equal(r.statusCode, 200);
  assert.equal(calls[0].url, 'https://pro-api.coingecko.com/api/v3/search?query=BONK');
  assert.equal(calls[0].options.headers['x-cg-pro-api-key'], 'test-coingecko-value');
  assert.deepEqual(JSON.parse(r.body), {
    coins: [
      { id: 'bonk', name: 'Bonk', symbol: 'BONK', market_cap_rank: 60 },
      { id: 'bonk-2', name: 'Other Bonk', symbol: 'BONK', market_cap_rank: null },
    ],
  });
  // Nothing under /search is open: the path has to match exactly.
  assert.equal((await req('/api/search/trending')).statusCode, 404);
  assert.equal((await req('/api/search', { query: { query: 'x'.repeat(129) } })).statusCode, 400);
});

test('coin: only a plain coin id is taken, the heavy parts are off, and five fields come back', async () => {
  _reset();
  calls = [];
  nextResponse = new Response(
    JSON.stringify({
      id: 'usd-coin', symbol: 'usdc', name: 'USDC', market_cap_rank: 7,
      categories: ['Stablecoins', 'USD Stablecoin', 5, null],
      description: { en: 'long text' }, links: { homepage: ['https://x'] }, market_data: { secret: 1 }, platforms: { solana: 'x' },
    }),
    { status: 200 },
  );
  const r = await req('/api/coins/usd-coin', { query: { tickers: 'true', vs: 'usd' } });
  assert.equal(r.statusCode, 200);
  assert.equal(calls[0].url, 'https://pro-api.coingecko.com/api/v3/coins/usd-coin?community_data=false&developer_data=false&localization=false&market_data=false&sparkline=false&tickers=false');
  assert.deepEqual(JSON.parse(r.body), { id: 'usd-coin', symbol: 'usdc', name: 'USDC', market_cap_rank: 7, categories: ['Stablecoins', 'USD Stablecoin'] });
  calls = [];
  for (const bad of ['/api/coins/USD-Coin', '/api/coins/a.b', '/api/coins/usd-coin/ohlc', '/api/coins/usd-coin/history', '/api/coins/markets', '/api/coins/categories', '/api/coins/' + 'a'.repeat(101)]) {
    const res = await req(bad);
    assert.ok([400, 404].includes(res.statusCode), bad);
  }
  nextResponse = null;
  assert.equal(calls.length, 0);
});

const CG = 'https://pro-api.coingecko.com/api/v3';
const cgCalls = () => calls.filter((c) => c.url.startsWith(CG));

test('market chart: days from a short list, dollars and daily points fixed, volumes dropped, kept an hour', async () => {
  _reset();
  calls = [];
  nextResponse = new Response(
    JSON.stringify({ prices: [[1, 2.5], [2, 2.6], ['x', 1], [3]], market_caps: [[1, 100], [2, 110]], total_volumes: [[1, 9]] }),
    { status: 200 },
  );
  const r = await req('/api/coins/usd-coin/market_chart', { query: { days: '30', vs_currency: 'eur', interval: 'hourly' } });
  assert.equal(r.statusCode, 200);
  assert.equal(calls[0].url, `${CG}/coins/usd-coin/market_chart?days=30&interval=daily&vs_currency=usd`);
  assert.deepEqual(JSON.parse(r.body), { prices: [[1, 2.5], [2, 2.6]], market_caps: [[1, 100], [2, 110]] });
  assert.equal(r.headers['Cache-Control'], 'public, max-age=3600, s-maxage=3600');

  // The same question again is answered from memory.
  const again = await req('/api/coins/usd-coin/market_chart', { query: { days: '30' } });
  assert.equal(again.headers['x-sniff-cache'], 'hit');
  assert.equal(cgCalls().length, 1);

  // days must be given and must be on the list. A bad coin id never leaves.
  for (const query of [{}, { days: '365' }, { days: 'max' }, { days: '30&x=1' }]) {
    assert.equal((await req('/api/coins/usd-coin/market_chart', { query })).statusCode, 400);
  }
  assert.equal((await req('/api/coins/USD.Coin/market_chart', { query: { days: '30' } })).statusCode, 400);
  assert.equal(cgCalls().length, 1);
  nextResponse = null;
});

test('tickers: only order and the logo switch are forwarded, each ticker is cut down, kept 10 minutes', async () => {
  _reset();
  calls = [];
  const ticker = (over) => ({
    base: 'USDC', target: 'USDT', market: { name: 'Binance', identifier: 'binance', has_trading_incentive: false, logo: 'https://x/y.png' },
    last: 1.0, volume: 5, converted_last: { usd: 1 }, converted_volume: { btc: 1, eth: 2, usd: 12345.6 },
    trust_score: null, bid_ask_spread_percentage: 0.01, timestamp: 't', last_traded_at: '2026-12-11T04:00:00+00:00',
    last_fetch_at: 't', is_anomaly: false, is_stale: false, trade_url: 'https://evil.example/', token_info_url: null, coin_id: 'usd-coin',
    ...over,
  });
  nextResponse = new Response(JSON.stringify({ name: 'USDC', tickers: [ticker({}), ticker({ is_stale: 'yes', converted_volume: { usd: 'lots' }, market: null })] }), { status: 200 });
  const r = await req('/api/coins/usd-coin/tickers', { query: { order: 'volume_desc', include_exchange_logo: 'false', page: '7', exchange_ids: 'binance' } });
  assert.equal(r.statusCode, 200);
  assert.equal(calls[0].url, `${CG}/coins/usd-coin/tickers?dex_pair_format=contract_address&include_exchange_logo=false&order=volume_desc`);
  assert.deepEqual(JSON.parse(r.body), {
    tickers: [
      { base: 'USDC', target: 'USDT', market: { identifier: 'binance', name: 'Binance' }, converted_volume: { usd: 12345.6 }, trust_score: null, is_stale: false, is_anomaly: false, last_traded_at: '2026-12-11T04:00:00+00:00' },
      { base: 'USDC', target: 'USDT', market: { identifier: null, name: null }, converted_volume: { usd: null }, trust_score: null, is_stale: null, is_anomaly: false, last_traded_at: '2026-12-11T04:00:00+00:00' },
    ],
  });
  assert.ok(!r.body.includes('evil.example'));
  assert.equal(r.headers['Cache-Control'], 'public, max-age=600, s-maxage=600');
  assert.equal((await req('/api/coins/usd-coin/tickers', { query: { order: 'volume_desc', include_exchange_logo: 'false' } })).headers['x-sniff-cache'], 'hit');
  for (const query of [{ order: 'anything' }, { include_exchange_logo: 'true' }]) {
    assert.equal((await req('/api/coins/usd-coin/tickers', { query })).statusCode, 400);
  }
  assert.equal(cgCalls().length, 1);

  // No more than 100 tickers are passed on.
  _reset();
  nextResponse = new Response(JSON.stringify({ tickers: Array.from({ length: 130 }, () => ticker({})) }), { status: 200 });
  assert.equal(JSON.parse((await req('/api/coins/bonk/tickers')).body).tickers.length, 100);
  nextResponse = null;
});

test('coin list: status and include_platform only, ids only, kept a day and asked upstream once', async () => {
  _reset();
  calls = [];
  nextResponse = new Response(
    JSON.stringify([{ id: 'dead-coin', symbol: 'dead', name: 'Dead Coin', platforms: { ethereum: '0xabc' } }, { id: 'gone-2', symbol: 'g', name: 'G' }, { id: 'Bad Id' }, { symbol: 'x' }, null]),
    { status: 200 },
  );
  const r = await req('/api/coins/list', { query: { status: 'inactive', include_platform: 'false', page: '2' } });
  assert.equal(r.statusCode, 200);
  assert.equal(calls[0].url, `${CG}/coins/list?include_platform=false&status=inactive`);
  assert.deepEqual(JSON.parse(r.body), { ids: ['dead-coin', 'gone-2'] });
  assert.equal(r.headers['Cache-Control'], 'public, max-age=86400, s-maxage=86400');
  for (let i = 0; i < 5; i++) {
    assert.equal((await req('/api/coins/list', { query: { status: 'inactive', include_platform: 'false' } })).headers['x-sniff-cache'], 'hit');
  }
  assert.equal(cgCalls().length, 1);
  for (const query of [{ status: 'deleted' }, { include_platform: 'yes' }]) {
    assert.equal((await req('/api/coins/list', { query })).statusCode, 400);
  }
  assert.equal(cgCalls().length, 1);
  nextResponse = null;
});

test('exchanges: 250 a page, a page number from 1 to 8, four fields each, kept a day and asked upstream once', async () => {
  _reset();
  calls = [];
  nextResponse = new Response(
    JSON.stringify([
      { id: 'binance', name: 'Binance', year_established: 2017, url: 'https://evil.example/', image: 'i', trust_score: 10, trust_score_rank: 1, trade_volume_24h_btc: 5 },
      { id: 'tiny-ex', name: 'Tiny', trust_score: null, trust_score_rank: null },
      { name: 'no id' },
    ]),
    { status: 200 },
  );
  const r = await req('/api/exchanges', { query: { per_page: '10' } });
  assert.equal(r.statusCode, 200);
  assert.equal(calls[0].url, `${CG}/exchanges?per_page=250`);
  assert.deepEqual(JSON.parse(r.body), {
    exchanges: [
      { id: 'binance', name: 'Binance', trust_score: 10, trust_score_rank: 1 },
      { id: 'tiny-ex', name: 'Tiny', trust_score: null, trust_score_rank: null },
    ],
  });
  assert.ok(!r.body.includes('evil.example'));
  assert.equal(r.headers['Cache-Control'], 'public, max-age=86400, s-maxage=86400');
  assert.equal((await req('/api/exchanges')).headers['x-sniff-cache'], 'hit');
  nextResponse = new Response('[]', { status: 200 });
  await req('/api/exchanges', { query: { page: '2' } });
  assert.equal(calls.at(-1).url, `${CG}/exchanges?page=2&per_page=250`);
  assert.equal((await req('/api/exchanges', { query: { page: '2' } })).headers['x-sniff-cache'], 'hit');
  assert.equal(cgCalls().length, 2);
  for (const page of ['0', '9', '-1', 'x']) assert.equal((await req('/api/exchanges', { query: { page } })).statusCode, 400);
  for (const closed of ['/api/exchanges/binance', '/api/exchanges/list', '/api/exchanges/binance/tickers']) assert.equal((await req(closed)).statusCode, 404);
  assert.equal(cgCalls().length, 2);
  nextResponse = null;
});

test('the new routes pass on an upstream error as a status only, and cache nothing from it', async () => {
  _reset();
  calls = [];
  for (const path of ['/api/coins/list', '/api/exchanges', '/api/coins/bonk/tickers']) {
    nextResponse = new Response('{"error":"secret upstream detail"}', { status: 429 });
    const r = await req(path);
    assert.equal(r.statusCode, 429);
    assert.ok(!r.body.includes('secret'));
    nextResponse = new Response('[]', { status: 200 });
    assert.equal((await req(path)).headers['x-sniff-cache'], 'miss');
  }
  nextResponse = null;
});

test('explain accepts the new verdict words and still takes the old ones', async () => {
  _reset();
  process.env.OPENROUTER_API_KEY = 'test-openrouter-value';
  for (const [word, label] of [['pass', 'Pass'], ['caution', 'Caution'], ['danger', 'Danger'], ['normal', 'Looks normal'], ['careful', 'Careful']]) {
    calls = [];
    nextResponse = new Response(JSON.stringify({ choices: [{ message: { content: 'One plain sentence about it.' } }] }), { status: 200 });
    const r = await req('/api/explain', { method: 'POST', body: JSON.stringify({ verdict: word, reasons: [`reason for ${word}`] }) });
    nextResponse = null;
    assert.equal(r.statusCode, 200);
    assert.equal(JSON.parse(r.body).verdict, word);
    assert.ok(JSON.parse(calls[0].options.body).messages[1].content.startsWith(`Verdict: ${label}\n`));
  }
  delete process.env.OPENROUTER_API_KEY;
});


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
