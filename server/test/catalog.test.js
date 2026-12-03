const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const test = require('node:test');
const request = require('supertest');
const { createApp } = require('../src/app');
const { loadCatalog, validateCatalog } = require('../src/catalog');
const { startServer } = require('../src/server');

const catalog = [
  { id: 'akad', name: 'Akad', description: 'Pelaksanaan akad nikah.' },
  { id: 'resepsi', name: 'Resepsi', description: 'Perayaan pernikahan.' },
  { id: 'lamaran', name: 'Lamaran', description: 'Prosesi lamaran.' },
];

test('health, catalog list, and catalog detail follow the v1 response contract', async () => {
  const app = createApp({ catalog });

  const health = await request(app).get('/api/v1/health').expect(200).expect('Content-Type', /application\/json/);
  assert.deepEqual(health.body, { status: 'ok' });

  const list = await request(app).get('/api/v1/event-types').expect(200).expect('Content-Type', /application\/json/);
  assert.deepEqual(list.body, { data: catalog });

  const detail = await request(app).get('/api/v1/event-types/akad').expect(200).expect('Content-Type', /application\/json/);
  assert.deepEqual(detail.body, { data: catalog[0] });
});

test('missing event and unknown route return the consistent 404 envelope', async () => {
  const app = createApp({ catalog });
  const missing = await request(app).get('/api/v1/event-types/tidak-ada').expect(404).expect('Content-Type', /application\/json/);
  assert.deepEqual(missing.body, {
    error: { code: 'NOT_FOUND', message: 'Acara tidak ditemukan' },
  });
  const unknownRoute = await request(app).get('/unknown').expect(404).expect('Content-Type', /application\/json/);
  assert.deepEqual(unknownRoute.body, {
    error: { code: 'NOT_FOUND', message: 'Rute tidak ditemukan' },
  });
  const mutation = await request(app).post('/api/v1/event-types').send({ job: { customerName: 'private' } })
    .expect(404).expect('Content-Type', /application\/json/);
  assert.deepEqual(mutation.body, {
    error: { code: 'NOT_FOUND', message: 'Rute tidak ditemukan' },
  });
});

test('internal failure returns 500 JSON without exposing an exception', async () => {
  const app = createApp({ getCatalog: () => { throw new Error('sensitive internal detail'); } });
  const response = await request(app).get('/api/v1/event-types').expect(500).expect('Content-Type', /application\/json/);
  assert.deepEqual(response.body, {
    error: { code: 'INTERNAL_ERROR', message: 'Terjadi kesalahan internal' },
  });
  assert.equal(JSON.stringify(response.body).includes('sensitive'), false);
});

test('catalog validation rejects malformed fields and duplicate IDs', () => {
  assert.throws(() => validateCatalog({}), /array/);
  assert.throws(() => validateCatalog([{ id: 'a', name: '', description: '' }]), /name/);
  assert.throws(() => validateCatalog([
    { id: 'a', name: 'Akad', description: '' },
    { id: 'a', name: 'Resepsi', description: '' },
  ]), /duplikat/);
  assert.throws(() => validateCatalog([{ id: 'a', name: 'Akad', description: 'x'.repeat(501) }]), /description/);
});

test('invalid source data fails startup with an operational message', () => {
  const directory = fs.mkdtempSync(path.join(os.tmpdir(), 'kontenin-catalog-'));
  const filePath = path.join(directory, 'invalid.json');
  fs.writeFileSync(filePath, '[{"id":"akad","name":"","description":"bad"}]');
  try {
    assert.throws(
      () => startServer({ catalogPath: filePath }),
      (error) => error.message.includes('Gagal memuat katalog acara') && error.message.includes('name harus berisi'),
    );
  } finally {
    fs.rmSync(directory, { recursive: true, force: true });
  }
});

test('a catalog edit is visible after server restart without rebuilding an app', async () => {
  const directory = fs.mkdtempSync(path.join(os.tmpdir(), 'kontenin-catalog-'));
  const filePath = path.join(directory, 'event-types.json');
  const firstCatalog = [catalog[0]];
  fs.writeFileSync(filePath, JSON.stringify(firstCatalog));
  let server;

  try {
    server = startServer({ port: 0, catalogPath: filePath });
    await new Promise((resolve) => server.once('listening', resolve));
    const port = server.address().port;
    const beforeRestart = await request(`http://127.0.0.1:${port}`).get('/api/v1/event-types').expect(200);
    assert.deepEqual(beforeRestart.body.data, firstCatalog);
    await new Promise((resolve, reject) => server.close((error) => error ? reject(error) : resolve()));

    const updatedCatalog = [...firstCatalog, catalog[1]];
    fs.writeFileSync(filePath, JSON.stringify(updatedCatalog));
    server = startServer({ port: 0, catalogPath: filePath });
    await new Promise((resolve) => server.once('listening', resolve));
    const afterRestart = await request(`http://127.0.0.1:${server.address().port}`).get('/api/v1/event-types').expect(200);
    assert.deepEqual(afterRestart.body.data, updatedCatalog);
  } finally {
    if (server?.listening) {
      await new Promise((resolve, reject) => server.close((error) => error ? reject(error) : resolve()));
    }
    fs.rmSync(directory, { recursive: true, force: true });
  }
});

test('catalog loader reads a JSON array from disk', () => {
  const directory = fs.mkdtempSync(path.join(os.tmpdir(), 'kontenin-catalog-'));
  const filePath = path.join(directory, 'catalog.json');
  fs.writeFileSync(filePath, JSON.stringify(catalog));
  try {
    assert.deepEqual(loadCatalog(filePath), catalog);
  } finally {
    fs.rmSync(directory, { recursive: true, force: true });
  }
});
