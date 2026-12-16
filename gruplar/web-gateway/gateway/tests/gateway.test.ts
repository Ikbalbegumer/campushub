// Gateway'i gercek servisler olmadan test eder: arka servislerin yerine tek bir sahte HTTP sunucusu gecer.
import assert from 'node:assert/strict';
import { createServer, IncomingMessage, Server } from 'node:http';
import { AddressInfo } from 'node:net';
import { after, before, beforeEach, test } from 'node:test';
import type { FastifyInstance } from 'fastify';

interface Received {
  method?: string;
  url?: string;
  authorization?: string;
  body: string;
}

let upstream: Server;
let app: FastifyInstance;
let received: Received[] = [];
let answer: (req: IncomingMessage) => { status: number; body: string };

const ok = (data: unknown, status = 200) => () => ({ status, body: JSON.stringify(data) });

before(async () => {
  upstream = createServer((req, res) => {
    let body = '';
    req.on('data', (chunk) => (body += chunk));
    req.on('end', () => {
      received.push({ method: req.method, url: req.url, authorization: req.headers.authorization, body });
      const { status, body: data } = answer(req);
      res.writeHead(status, { 'Content-Type': 'application/json' }).end(data);
    });
  });
  await new Promise<void>((resolve) => upstream.listen(0, '127.0.0.1', resolve));
  const url = `http://127.0.0.1:${(upstream.address() as AddressInfo).port}`;

  // Ayarlar import sirasinda okunur: once ortam degiskenleri
  Object.assign(process.env, {
    JWT_SECRET: 'sadece-testlerde-kullanilan-anahtar-'.repeat(2),
    JWT_ALGORITHM: 'HS512',
    REQUEST_TIMEOUT_MS: '1000',
    AUTH_URL: url,
    EVENT_URL: url,
    REGISTRATION_URL: url,
    LIVE_DATA_URL: url,
    AI_URL: 'http://127.0.0.1:1',
  });
  const { buildApp } = await import('../src/app');
  app = await buildApp({ logger: false });
  await app.ready();
});

after(async () => {
  await app.close();
  upstream.close();
  upstream.closeAllConnections();
});

beforeEach(() => {
  received = [];
  answer = ok({});
});

function auth(userId = 42, role = 'STUDENT') {
  return { authorization: `Bearer ${app.jwt.sign({ userId, role })}` };
}

test('GET /health ortak bicimde cevap verir', async () => {
  const res = await app.inject('/health');
  assert.equal(res.statusCode, 200);
  assert.deepEqual(res.json(), { status: 'UP', service: 'api-gateway', version: '1.0.0' });
});

test('olmayan rota ortak hata biciminde 404 doner', async () => {
  const res = await app.inject('/api/yok');
  assert.equal(res.statusCode, 404);
  assert.equal(res.json().error, 'NOT_FOUND');
});

test('etkinlik listesi token istemez, filtreler servise iletilir', async () => {
  answer = ok([{ id: 1 }]);
  const res = await app.inject('/api/events?clubId=7&category=ART');
  assert.equal(res.statusCode, 200);
  assert.deepEqual(res.json(), [{ id: 1 }]);
  assert.equal(received[0].url, '/events?clubId=7&category=ART');
});

test('token yoksa veya gecersizse 401 doner ve servise istek gitmez', async () => {
  for (const headers of [{}, { authorization: 'Bearer bozuk' }]) {
    for (const url of ['/api/registrations', '/api/events', '/api/clubs', '/api/stream/start']) {
      const res = await app.inject({ method: 'POST', url, headers, payload: { eventId: 1 } });
      assert.equal(res.statusCode, 401, url);
      assert.equal(res.json().error, 'UNAUTHORIZED');
    }
  }
  assert.equal(received.length, 0);
});

test('kayitta userId token\'dan alinir ve token servise iletilir', async () => {
  answer = ok({ registrationId: 1 }, 201);
  const headers = auth(42);
  const res = await app.inject({ method: 'POST', url: '/api/registrations', headers, payload: { eventId: 31 } });
  assert.equal(res.statusCode, 201);
  assert.deepEqual(JSON.parse(received[0].body), { eventId: 31, userId: 42 });
  assert.equal(received[0].authorization, headers.authorization);
});

test('cikis yapilan token artik kabul edilmez, digerleri etkilenmez', async () => {
  const headers = auth(50);
  const me = (h: { authorization: string }) => app.inject({ url: '/api/registrations/me', headers: h });

  assert.equal((await me(headers)).statusCode, 200);
  const res = await app.inject({ method: 'POST', url: '/api/auth/logout', headers });
  assert.equal(res.statusCode, 200);
  assert.equal((await me(headers)).statusCode, 401);
  assert.equal((await me(auth(51))).statusCode, 200);
});

test('baskasi adina kayit yapilamaz', async () => {
  const res = await app.inject({
    method: 'POST', url: '/api/registrations', headers: auth(42), payload: { eventId: 31, userId: 7 },
  });
  assert.equal(res.statusCode, 403);
  assert.equal(received.length, 0);
});

test('baskasinin kaydi iptal edilemez, admin edebilir', async () => {
  answer = ok({ registrationId: 5, userId: 7 });
  const request = { method: 'DELETE', url: '/api/registrations/5' } as const;

  assert.equal((await app.inject({ ...request, headers: auth(42) })).statusCode, 403);
  assert.ok(received.every((r) => r.method === 'GET'));

  assert.equal((await app.inject({ ...request, headers: auth(1, 'SYSTEM_ADMIN') })).statusCode, 200);
  assert.equal(received.at(-1)?.method, 'DELETE');
});

test('servisin hata kodu ve mesaji kullaniciya aynen iletilir', async () => {
  answer = ok({ error: 'EVENT_FULL', message: 'dolu' }, 409);
  const res = await app.inject({ method: 'POST', url: '/api/registrations', headers: auth(), payload: { eventId: 1 } });
  assert.equal(res.statusCode, 409);
  assert.deepEqual(res.json(), { error: 'EVENT_FULL', message: 'dolu' });
});

test('servis JSON olmayan cevap verirse 502 doner', async () => {
  answer = () => ({ status: 200, body: '<html>' });
  const res = await app.inject('/api/clubs');
  assert.equal(res.statusCode, 502);
  assert.equal(res.json().error, 'BAD_GATEWAY');
});

test('kapali servis 503, cevap vermeyen servis 504 doner', async () => {
  const { forwardRequest } = await import('../src/clients/httpClient');
  assert.equal((await forwardRequest('http://127.0.0.1:1', '/health')).status, 503);

  const silent = createServer(() => {});
  await new Promise<void>((resolve) => silent.listen(0, '127.0.0.1', resolve));
  const port = (silent.address() as AddressInfo).port;
  assert.equal((await forwardRequest(`http://127.0.0.1:${port}`, '/')).status, 504);
  silent.closeAllConnections();
  silent.close();
});
