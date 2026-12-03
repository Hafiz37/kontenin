const path = require('node:path');
const { createApp } = require('./app');
const { loadCatalog } = require('./catalog');

function startServer({ port = process.env.PORT || 3000, catalogPath } = {}) {
  const dataPath = catalogPath || process.env.EVENT_TYPES_FILE || path.join(__dirname, '..', 'data', 'event-types.json');
  let catalog;
  try {
    catalog = loadCatalog(dataPath);
  } catch (error) {
    throw new Error(`Gagal memuat katalog acara dari ${dataPath}: ${error.message}`);
  }

  const app = createApp({ catalog });
  return app.listen(port, '0.0.0.0', () => {
    console.log(`Kontenin catalog server listening on 0.0.0.0:${port}`);
  });
}

if (require.main === module) {
  try {
    startServer();
  } catch (error) {
    console.error(`Startup gagal: ${error.message}`);
    process.exitCode = 1;
  }
}

module.exports = { startServer };
