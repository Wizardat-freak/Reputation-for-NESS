const initSqlJs = require('sql.js');
const path = require('path');
const fs = require('fs');

// Путь к файлу БД
const dataDir = path.join(__dirname, '..', 'data');
const dbPath = path.join(dataDir, 'reputation.db');

let db = null;

/**
 * Сохранить БД на диск
 */
function saveDatabase() {
    if (!db) return;
    const data = db.export();
    fs.writeFileSync(dbPath, Buffer.from(data));
}

/**
 * Инициализация базы данных (async — вызывать при старте)
 */
async function initDatabase() {
    // Создаём папку data/ если не существует
    if (!fs.existsSync(dataDir)) {
        fs.mkdirSync(dataDir, { recursive: true });
    }

    const SQL = await initSqlJs();

    // Загружаем существующую БД или создаём новую
    if (fs.existsSync(dbPath)) {
        const fileBuffer = fs.readFileSync(dbPath);
        db = new SQL.Database(fileBuffer);
    } else {
        db = new SQL.Database();
    }

    // Создаём таблицы
    db.run(`
        CREATE TABLE IF NOT EXISTS reputation (
            guild_id TEXT NOT NULL,
            user_id  TEXT NOT NULL,
            score    INTEGER NOT NULL DEFAULT 1000,
            PRIMARY KEY (guild_id, user_id)
        )
    `);

    db.run(`
        CREATE TABLE IF NOT EXISTS reputation_log (
            id         INTEGER PRIMARY KEY AUTOINCREMENT,
            guild_id   TEXT NOT NULL,
            target_id  TEXT NOT NULL,
            author_id  TEXT NOT NULL,
            delta      INTEGER NOT NULL,
            reason     TEXT,
            created_at TEXT NOT NULL DEFAULT (datetime('now'))
        )
    `);

    db.run(`CREATE INDEX IF NOT EXISTS idx_log_guild_target
            ON reputation_log (guild_id, target_id)`);

    db.run(`CREATE INDEX IF NOT EXISTS idx_log_guild_author_target
            ON reputation_log (guild_id, author_id, target_id)`);

    saveDatabase();
    console.log('[✓] База данных инициализирована');
}

/**
 * Получить текущую репутацию пользователя
 * @returns {number} Репутация (2000 если записи нет)
 */
function getReputation(guildId, userId) {
    const stmt = db.prepare(
        'SELECT score FROM reputation WHERE guild_id = ? AND user_id = ?'
    );
    stmt.bind([guildId, userId]);
    if (stmt.step()) {
        const row = stmt.getAsObject();
        stmt.free();
        return row.score;
    }
    stmt.free();
    return 1000;
}

/**
 * Изменить репутацию пользователя
 * @param {string} guildId - ID сервера
 * @param {string} targetId - ID получателя
 * @param {string} authorId - ID того, кто меняет
 * @param {number} delta - +1 или -1
 * @param {string|null} reason - Причина
 * @returns {number} Новое значение репутации
 */
function changeReputation(guildId, targetId, authorId, delta, reason = null) {
    // Upsert: вставить или обновить репутацию
    db.run(
        `INSERT INTO reputation (guild_id, user_id, score)
         VALUES (?, ?, 1000 + ?)
         ON CONFLICT(guild_id, user_id)
         DO UPDATE SET score = score + ?`,
        [guildId, targetId, delta, delta]
    );

    // Записать лог
    db.run(
        `INSERT INTO reputation_log (guild_id, target_id, author_id, delta, reason)
         VALUES (?, ?, ?, ?, ?)`,
        [guildId, targetId, authorId, delta, reason]
    );

    // Получить новое значение
    const newScore = getReputation(guildId, targetId);

    // Сохранить на диск
    saveDatabase();

    return newScore;
}

/**
 * Получить таблицу лидеров
 * @param {string} guildId - ID сервера
 * @param {number} limit - Количество записей
 * @returns {Array<{user_id: string, score: number}>}
 */
function getLeaderboard(guildId, limit = 10) {
    const results = [];
    const stmt = db.prepare(
        'SELECT user_id, score FROM reputation WHERE guild_id = ? ORDER BY score DESC LIMIT ?'
    );
    stmt.bind([guildId, limit]);
    while (stmt.step()) {
        results.push(stmt.getAsObject());
    }
    stmt.free();
    return results;
}

/**
 * Получить историю изменений репутации пользователя
 * @param {string} guildId - ID сервера
 * @param {string} userId - ID пользователя
 * @param {number} limit - Количество записей
 * @returns {Array}
 */
function getHistory(guildId, userId, limit = 10) {
    const results = [];
    const stmt = db.prepare(
        `SELECT author_id, delta, reason, created_at
         FROM reputation_log
         WHERE guild_id = ? AND target_id = ?
         ORDER BY created_at DESC
         LIMIT ?`
    );
    stmt.bind([guildId, userId, limit]);
    while (stmt.step()) {
        results.push(stmt.getAsObject());
    }
    stmt.free();
    return results;
}

/**
 * Получить время последнего изменения репутации от автора к цели
 * @returns {string|null} ISO timestamp или null
 */
function getLastGiven(guildId, authorId, targetId) {
    const stmt = db.prepare(
        `SELECT created_at FROM reputation_log
         WHERE guild_id = ? AND author_id = ? AND target_id = ?
         ORDER BY created_at DESC
         LIMIT 1`
    );
    stmt.bind([guildId, authorId, targetId]);
    if (stmt.step()) {
        const row = stmt.getAsObject();
        stmt.free();
        return row.created_at;
    }
    stmt.free();
    return null;
}

module.exports = {
    initDatabase,
    getReputation,
    changeReputation,
    getLeaderboard,
    getHistory,
    getLastGiven,
};
