const express = require('express');

function createApp({ catalog, getCatalog } = {}) {
  const app = express();
  const readCatalog = getCatalog || (() => catalog);

  app.disable('x-powered-by');
  app.get('/api/v1/health', (_request, response) => {
    response.status(200).json({ status: 'ok' });
  });
  app.get('/api/v1/event-types', (_request, response, next) => {
    try {
      response.status(200).json({ data: readCatalog() });
    } catch (error) {
      next(error);
    }
  });
  app.get('/api/v1/event-types/:id', (request, response, next) => {
    try {
      const eventType = readCatalog().find((item) => item.id === request.params.id);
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
