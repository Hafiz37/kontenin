const test = require('node:test');
const assert = require('node:assert/strict');
const request = require('supertest');
const { createApp } = require('../src/app');
const { createDatabase } = require('../src/db');

test('Jobs CRUD lifecycle with SQLite', async () => {
  const db = createDatabase(':memory:');
  const app = createApp({ catalog: [], db });

  // 1. Create
  const createRes = await request(app)
    .post('/api/v1/jobs')
    .send({
      namaPengantin1: 'Budi',
      namaPengantin2: 'Sari',
      tanggal: 20261210,
      jamMulaiMenit: 540,
      durasiMenit: 180,
      acara: 'Akad',
      alamat: 'Jl. Merdeka 1',
      shareloc: '',
      sumberJob: 'IG',
      fee: 2000000,
      dibayar: 500000,
      catatan: 'Catatan awal',
    });
  assert.equal(createRes.status, 201);
  const jobId = createRes.body.data.id;
  assert.ok(jobId > 0);
  assert.equal(createRes.body.data.namaPengantin1, 'Budi');

  // 2. Read all
  const listRes = await request(app).get('/api/v1/jobs');
  assert.equal(listRes.status, 200);
  assert.equal(listRes.body.data.length, 1);

  // 3. Read one
  const getRes = await request(app).get(`/api/v1/jobs/${jobId}`);
  assert.equal(getRes.status, 200);
  assert.equal(getRes.body.data.acara, 'Akad');

  // 4. Update
  const updateRes = await request(app)
    .put(`/api/v1/jobs/${jobId}`)
    .send({
      namaPengantin1: 'Budi Santoso',
      namaPengantin2: 'Sari',
      tanggal: 20261210,
      jamMulaiMenit: 600,
      durasiMenit: 240,
      acara: 'Resepsi',
      alamat: 'Jl. Merdeka 2',
      shareloc: '',
      sumberJob: 'IG',
      fee: 2500000,
      dibayar: 500000,
      catatan: 'Updated',
    });
  assert.equal(updateRes.status, 200);
  assert.equal(updateRes.body.data.acara, 'Resepsi');

  // 5. Patch payment
  const payRes = await request(app)
    .patch(`/api/v1/jobs/${jobId}/payment`)
    .send({ dibayar: 2500000 });
  assert.equal(payRes.status, 200);
  assert.equal(payRes.body.data.dibayar, 2500000);

  // 6. Delete
  const delRes = await request(app).delete(`/api/v1/jobs/${jobId}`);
  assert.equal(delRes.status, 200);
  assert.equal(delRes.body.data.deleted, true);

  const afterDelRes = await request(app).get(`/api/v1/jobs/${jobId}`);
  assert.equal(afterDelRes.status, 404);
  db.close();
});

test('Event types seeded and settings CRUD in SQLite', async () => {
  const db = createDatabase(':memory:');
  const app = createApp({ db });

  const eventsRes = await request(app).get('/api/v1/event-types');
  assert.equal(eventsRes.status, 200);
  assert.ok(eventsRes.body.data.length >= 3);

  const putSettings = await request(app)
    .put('/api/v1/settings')
    .send({ reminderMinutesBefore: '60', theme: 'light' });
  assert.equal(putSettings.status, 200);
  assert.equal(putSettings.body.data.reminderMinutesBefore, '60');

  const getSettings = await request(app).get('/api/v1/settings');
  assert.equal(getSettings.status, 200);
  assert.equal(getSettings.body.data.theme, 'light');
  db.close();
});

