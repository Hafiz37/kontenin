const fs = require('node:fs');

function validateCatalog(value) {
  if (!Array.isArray(value)) {
    throw new Error('akar file katalog harus berupa array');
  }

  const ids = new Set();
  return value.map((item, index) => {
    const label = `item katalog ke-${index + 1}`;
    if (item === null || typeof item !== 'object' || Array.isArray(item)) {
      throw new Error(`${label} harus berupa objek`);
    }
    if (typeof item.id !== 'string' || item.id.trim().length === 0) {
      throw new Error(`${label}: id wajib berupa teks yang tidak kosong`);
    }
    if (ids.has(item.id)) {
      throw new Error(`${label}: id "${item.id}" duplikat`);
    }
    if (typeof item.name !== 'string' || item.name.trim().length < 1 || item.name.trim().length > 50) {
      throw new Error(`${label}: name harus berisi 1–50 karakter`);
    }
    if (typeof item.description !== 'string' || item.description.length > 500) {
      throw new Error(`${label}: description wajib berupa teks maksimal 500 karakter`);
    }

    ids.add(item.id);
    return Object.freeze({
      id: item.id,
      name: item.name.trim(),
      description: item.description,
    });
  });
}

function loadCatalog(filePath) {
  let parsed;
  try {
    parsed = JSON.parse(fs.readFileSync(filePath, 'utf8'));
  } catch (error) {
    if (error instanceof SyntaxError) {
      throw new Error(`JSON tidak valid (${error.message})`);
    }
    throw new Error(`file tidak dapat dibaca (${error.message})`);
  }
  return Object.freeze(validateCatalog(parsed));
}

module.exports = { loadCatalog, validateCatalog };
