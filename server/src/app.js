const express = require('express');
const { createDatabase } = require('./db');

function parseId(rawId) {
  const id = Number(rawId);
  return Number.isInteger(id) && id > 0 ? id : null;
}

function createApp({ catalog, getCatalog, db: providedDb } = {}) {
  const app = express();
  const readCatalog = getCatalog || (() => catalog);
  const db = providedDb || createDatabase(':memory:');

  app.disable('x-powered-by');
  app.use(express.json());
  app.get('/api/v1/health', (_request, response) => {
    response.status(200).json({ status: 'ok' });
  });
  app.get('/api/v1/event-types', (_request, response, next) => {
    try {
      const data = (catalog || getCatalog)
        ? readCatalog()
        : db.prepare('SELECT id, name, description FROM event_types ORDER BY id ASC').all();
      response.status(200).json({ data });
    } catch (error) {
      next(error);
    }
  });
  app.get('/api/v1/event-types/:id', (request, response, next) => {
    try {
      const eventType = (catalog || getCatalog)
        ? readCatalog().find((item) => item.id === request.params.id)
        : db.prepare('SELECT id, name, description FROM event_types WHERE id = ?').get(request.params.id);
      if (!eventType) {
        return response.status(404).json({
          error: { code: 'NOT_FOUND', message: 'Acara tidak ditemukan' },
        });
      }
      return response.status(200).json({ data: eventType });
    } catch (error) {
      return next(error);
    }
  });

  app.get('/api/v1/settings', (_request, response, next) => {
    try {
      const rows = db.prepare('SELECT key, value, updatedAt FROM settings ORDER BY key ASC').all();
      const data = Object.fromEntries(rows.map((r) => [r.key, r.value]));
      response.status(200).json({ data });
    } catch (error) {
      next(error);
    }
  });

  app.put('/api/v1/settings', (request, response, next) => {
    try {
      const body = request.body || {};
      if (typeof body !== 'object' || Array.isArray(body)) {
        return response.status(400).json({ error: { code: 'VALIDATION_ERROR', message: 'Format settings tidak valid' } });
      }
      const now = Date.now();
      const upsert = db.prepare(`
        INSERT INTO settings (key, value, updatedAt) VALUES (?, ?, ?)
        ON CONFLICT(key) DO UPDATE SET value = excluded.value, updatedAt = excluded.updatedAt
      `);
      const saveAll = db.transaction((entries) => {
        for (const [k, v] of entries) {
          upsert.run(String(k), String(v ?? ''), now);
        }
      });
      saveAll(Object.entries(body));
      const rows = db.prepare('SELECT key, value FROM settings ORDER BY key ASC').all();
      return response.status(200).json({ data: Object.fromEntries(rows.map((r) => [r.key, r.value])) });
    } catch (error) {
      return next(error);
    }
  });

  app.get('/api/v1/jobs', (_request, response, next) => {
    try {
      const rows = db.prepare('SELECT * FROM jobs ORDER BY tanggal ASC, jamMulaiMenit ASC, id ASC').all();
      response.status(200).json({ data: rows });
    } catch (error) {
      next(error);
    }
  });

  app.get('/api/v1/jobs/:id', (request, response, next) => {
    try {
      const id = parseId(request.params.id);
      if (!id) {
        return response.status(400).json({ error: { code: 'INVALID_ID', message: 'ID job tidak valid' } });
      }
      const row = db.prepare('SELECT * FROM jobs WHERE id = ?').get(id);
      if (!row) {
        return response.status(404).json({ error: { code: 'NOT_FOUND', message: 'Job tidak ditemukan' } });
      }
      return response.status(200).json({ data: row });
    } catch (error) {
      return next(error);
    }
  });

  app.post('/api/v1/jobs', (request, response, next) => {
    try {
      const body = request.body || {};
      if (!body.namaPengantin1 || typeof body.tanggal !== 'number' || typeof body.jamMulaiMenit !== 'number' || typeof body.durasiMenit !== 'number') {
        return response.status(400).json({ error: { code: 'VALIDATION_ERROR', message: 'Data job tidak lengkap' } });
      }
      const now = Date.now();
      const info = db.prepare(`
        INSERT INTO jobs (
          namaPengantin1, namaPengantin2, tanggal, jamMulaiMenit, durasiMenit,
          acara, alamat, shareloc, sumberJob, fee, dibayar, catatan, createdAt, updatedAt
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
      `).run(
        String(body.namaPengantin1),
        String(body.namaPengantin2 ?? ''),
        body.tanggal,
        body.jamMulaiMenit,
        body.durasiMenit,
        String(body.acara ?? ''),
        String(body.alamat ?? ''),
        String(body.shareloc ?? ''),
        String(body.sumberJob ?? ''),
        Number(body.fee ?? 0),
        Number(body.dibayar ?? 0),
        String(body.catatan ?? ''),
        now,
        now
      );
      const created = db.prepare('SELECT * FROM jobs WHERE id = ?').get(info.lastInsertRowid);
      return response.status(201).json({ data: created });
    } catch (error) {
      return next(error);
    }
  });

  app.put('/api/v1/jobs/:id', (request, response, next) => {
    try {
      const id = parseId(request.params.id);
      if (!id) {
        return response.status(400).json({ error: { code: 'INVALID_ID', message: 'ID job tidak valid' } });
      }
      const existing = db.prepare('SELECT * FROM jobs WHERE id = ?').get(id);
      if (!existing) {
        return response.status(404).json({ error: { code: 'NOT_FOUND', message: 'Job tidak ditemukan' } });
      }
      const body = request.body || {};
      if (!body.namaPengantin1 || typeof body.tanggal !== 'number' || typeof body.jamMulaiMenit !== 'number' || typeof body.durasiMenit !== 'number') {
        return response.status(400).json({ error: { code: 'VALIDATION_ERROR', message: 'Data job tidak lengkap' } });
      }
      const now = Date.now();
      db.prepare(`
        UPDATE jobs SET
          namaPengantin1 = ?, namaPengantin2 = ?, tanggal = ?, jamMulaiMenit = ?, durasiMenit = ?,
          acara = ?, alamat = ?, shareloc = ?, sumberJob = ?, fee = ?, dibayar = ?, catatan = ?, updatedAt = ?
        WHERE id = ?
      `).run(
        String(body.namaPengantin1),
        String(body.namaPengantin2 ?? ''),
        body.tanggal,
        body.jamMulaiMenit,
        body.durasiMenit,
        String(body.acara ?? ''),
        String(body.alamat ?? ''),
        String(body.shareloc ?? ''),
        String(body.sumberJob ?? ''),
        Number(body.fee ?? 0),
        Number(body.dibayar ?? 0),
        String(body.catatan ?? ''),
        now,
        id
      );
      const updated = db.prepare('SELECT * FROM jobs WHERE id = ?').get(id);
      return response.status(200).json({ data: updated });
    } catch (error) {
      return next(error);
    }
  });

  app.patch('/api/v1/jobs/:id/payment', (request, response, next) => {
    try {
      const id = parseId(request.params.id);
      if (!id) {
        return response.status(400).json({ error: { code: 'INVALID_ID', message: 'ID job tidak valid' } });
      }
      const existing = db.prepare('SELECT * FROM jobs WHERE id = ?').get(id);
      if (!existing) {
        return response.status(404).json({ error: { code: 'NOT_FOUND', message: 'Job tidak ditemukan' } });
      }
      const dibayar = Number(request.body?.dibayar);
      if (!Number.isFinite(dibayar) || dibayar < 0 || dibayar > existing.fee) {
        return response.status(400).json({ error: { code: 'VALIDATION_ERROR', message: 'Nominal dibayar tidak valid' } });
      }
      db.prepare('UPDATE jobs SET dibayar = ?, updatedAt = ? WHERE id = ?').run(dibayar, Date.now(), id);
      const updated = db.prepare('SELECT * FROM jobs WHERE id = ?').get(id);
      return response.status(200).json({ data: updated });
    } catch (error) {
      return next(error);
    }
  });

  app.delete('/api/v1/jobs/:id', (request, response, next) => {
    try {
      const id = parseId(request.params.id);
      if (!id) {
        return response.status(400).json({ error: { code: 'INVALID_ID', message: 'ID job tidak valid' } });
      }
      const result = db.prepare('DELETE FROM jobs WHERE id = ?').run(id);
      if (result.changes === 0) {
        return response.status(404).json({ error: { code: 'NOT_FOUND', message: 'Job tidak ditemukan' } });
      }
      return response.status(200).json({ data: { deleted: true } });
    } catch (error) {
      return next(error);
    }
  });
  app.use((_request, response) => {
    response.status(404).json({
      error: { code: 'NOT_FOUND', message: 'Rute tidak ditemukan' },
    });
  });
  app.use((error, _request, response, _next) => {
    // Keep operational logs free of request bodies and customer job data.
    console.error('Catalog request failed (internal error).');
    if (response.headersSent) return;
    response.status(500).json({
      error: { code: 'INTERNAL_ERROR', message: 'Terjadi kesalahan internal' },
    });
  });

  return app;
}

module.exports = { createApp };
