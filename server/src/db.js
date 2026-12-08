const path = require('node:path');
const fs = require('node:fs');
const Database = require('better-sqlite3');

const DEFAULT_DB_PATH = path.join(__dirname, '..', 'data', 'kontenin.db');

function createDatabase(dbPath = process.env.DB_FILE || DEFAULT_DB_PATH) {
  if (dbPath !== ':memory:') {
    fs.mkdirSync(path.dirname(dbPath), { recursive: true });
  }
  const db = new Database(dbPath);
  db.pragma('journal_mode = WAL');
  db.exec(`
    CREATE TABLE IF NOT EXISTS jobs (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      namaPengantin1 TEXT NOT NULL,
      namaPengantin2 TEXT NOT NULL DEFAULT '',
      tanggal INTEGER NOT NULL,
      jamMulaiMenit INTEGER NOT NULL,
      durasiMenit INTEGER NOT NULL,
      acara TEXT NOT NULL DEFAULT '',
      alamat TEXT NOT NULL DEFAULT '',
      shareloc TEXT NOT NULL DEFAULT '',
      sumberJob TEXT NOT NULL DEFAULT '',
      fee INTEGER NOT NULL DEFAULT 0,
      dibayar INTEGER NOT NULL DEFAULT 0,
      catatan TEXT NOT NULL DEFAULT '',
      createdAt INTEGER NOT NULL,
      updatedAt INTEGER NOT NULL
    );
    CREATE INDEX IF NOT EXISTS index_jobs_tanggal ON jobs(tanggal);

    CREATE TABLE IF NOT EXISTS event_types (
      id TEXT PRIMARY KEY,
      name TEXT NOT NULL,
      description TEXT NOT NULL DEFAULT ''
    );

    CREATE TABLE IF NOT EXISTS settings (
      key TEXT PRIMARY KEY,
      value TEXT NOT NULL,
      updatedAt INTEGER NOT NULL
    );
  `);

  const count = db.prepare('SELECT COUNT(*) AS count FROM event_types').get().count;
  if (count === 0) {
    const seedPath = path.join(__dirname, '..', 'data', 'event-types.json');
    if (fs.existsSync(seedPath)) {
      const items = JSON.parse(fs.readFileSync(seedPath, 'utf8'));
      const insert = db.prepare('INSERT OR IGNORE INTO event_types (id, name, description) VALUES (?, ?, ?)');
      const insertMany = db.transaction((rows) => {
        for (const item of rows) {
          insert.run(String(item.id), String(item.name), String(item.description ?? ''));
        }
      });
      insertMany(items);
    }
  }
  return db;
}

module.exports = { createDatabase };

