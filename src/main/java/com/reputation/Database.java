package com.reputation;

import java.io.File;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Слой доступа к данным — управление SQLite базой.
 * <p>
 * Содержит три таблицы:
 * <ul>
 *   <li><b>reputation</b> — текущая репутация (guild_id, user_id, score)</li>
 *   <li><b>reputation_log</b> — история изменений</li>
 *   <li><b>guild_config</b> — настройки сервера (канал репутации, ID сообщения)</li>
 * </ul>
 * Все методы синхронизированы для потокобезопасности.
 * </p>
 *
 * @author Reputation Bot
 * @version 1.0.0
 */
public class Database {

    private static final String DB_URL = "jdbc:sqlite:data/reputation.db";
    private Connection connection;

    /**
     * Инициализирует базу данных: создаёт папку data/ и таблицы.
     *
     * @throws SQLException если не удалось создать таблицы
     */
    public void init() throws SQLException {
        new File("data").mkdirs();
        connection = DriverManager.getConnection(DB_URL);

        try (Statement stmt = connection.createStatement()) {
            stmt.execute("PRAGMA journal_mode=WAL");

            stmt.execute("""
                CREATE TABLE IF NOT EXISTS reputation (
                    guild_id TEXT NOT NULL,
                    user_id  TEXT NOT NULL,
                    score    INTEGER NOT NULL DEFAULT 10000,
                    status   TEXT,
                    PRIMARY KEY (guild_id, user_id)
                )
            """);

            stmt.execute("""
                CREATE TABLE IF NOT EXISTS reputation_log (
                    id         INTEGER PRIMARY KEY AUTOINCREMENT,
                    guild_id   TEXT NOT NULL,
                    target_id  TEXT NOT NULL,
                    author_id  TEXT NOT NULL,
                    delta      INTEGER NOT NULL,
                    reason     TEXT,
                    created_at TEXT NOT NULL DEFAULT (datetime('now'))
                )
            """);

            stmt.execute("""
                CREATE TABLE IF NOT EXISTS guild_config (
                    guild_id   TEXT PRIMARY KEY,
                    channel_id TEXT,
                    message_id TEXT
                )
            """);

            stmt.execute("CREATE INDEX IF NOT EXISTS idx_rep_guild ON reputation (guild_id)");
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_log_guild_target ON reputation_log (guild_id, target_id)");
        }
    }

    // ========================== REPUTATION ==========================

    /**
     * Получить текущую репутацию пользователя.
     *
     * @param guildId ID сервера
     * @param userId  ID пользователя
     * @return текущая репутация (10000 если записи нет)
     */
    public synchronized int getReputation(String guildId, String userId) {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT score FROM reputation WHERE guild_id = ? AND user_id = ?")) {
            ps.setString(1, guildId);
            ps.setString(2, userId);
            ResultSet rs = ps.executeQuery();
            if (rs.next()) {
                return rs.getInt("score");
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return 10000;
    }

    /**
     * Установить репутацию пользователя напрямую (с кламированием 0–10000).
     *
     * @param guildId  ID сервера
     * @param userId   ID пользователя
     * @param newScore новое значение репутации
     * @return итоговое значение после кламирования
     */
    public synchronized int setReputation(String guildId, String userId, int newScore) {
        newScore = Math.max(0, Math.min(10000, newScore));
        try (PreparedStatement ps = connection.prepareStatement("""
                INSERT INTO reputation (guild_id, user_id, score)
                VALUES (?, ?, ?)
                ON CONFLICT(guild_id, user_id)
                DO UPDATE SET score = ?
            """)) {
            ps.setString(1, guildId);
            ps.setString(2, userId);
            ps.setInt(3, newScore);
            ps.setInt(4, newScore);
            ps.executeUpdate();
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return newScore;
    }

    /**
     * Изменить репутацию пользователя на delta.
     *
     * @param guildId  ID сервера
     * @param targetId ID получателя
     * @param authorId ID того, кто меняет
     * @param delta    изменение (может быть отрицательным)
     * @param reason   причина (может быть null)
     * @return новое значение репутации после изменения
     */
    public synchronized int changeReputation(String guildId, String targetId,
                                             String authorId, int delta, String reason) {
        int current = getReputation(guildId, targetId);
        int newScore = setReputation(guildId, targetId, current + delta);

        // Логируем изменение
        try (PreparedStatement ps = connection.prepareStatement("""
                INSERT INTO reputation_log (guild_id, target_id, author_id, delta, reason)
                VALUES (?, ?, ?, ?, ?)
            """)) {
            ps.setString(1, guildId);
            ps.setString(2, targetId);
            ps.setString(3, authorId);
            ps.setInt(4, delta);
            ps.setString(5, reason);
            ps.executeUpdate();
        } catch (SQLException e) {
            e.printStackTrace();
        }

        return newScore;
    }

    /**
     * Получить таблицу лидеров сервера.
     *
     * @param guildId ID сервера
     * @param limit   максимальное количество записей
     * @return список записей формата {userId, score}
     */
    public synchronized List<ReputationEntry> getLeaderboard(String guildId, int limit) {
        List<ReputationEntry> result = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT user_id, score, status FROM reputation WHERE guild_id = ? ORDER BY score DESC LIMIT ?")) {
            ps.setString(1, guildId);
            ps.setInt(2, limit);
            ResultSet rs = ps.executeQuery();
            while (rs.next()) {
                result.add(new ReputationEntry(rs.getString("user_id"), rs.getInt("score"), rs.getString("status")));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return result;
    }

    /**
     * Получить историю изменений репутации пользователя.
     *
     * @param guildId ID сервера
     * @param userId  ID пользователя
     * @param limit   максимальное количество записей
     * @return список записей лога
     */
    public synchronized List<LogEntry> getHistory(String guildId, String userId, int limit) {
        List<LogEntry> result = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement("""
                SELECT author_id, delta, reason, created_at
                FROM reputation_log
                WHERE guild_id = ? AND target_id = ?
                ORDER BY created_at DESC
                LIMIT ?
            """)) {
            ps.setString(1, guildId);
            ps.setString(2, userId);
            ps.setInt(3, limit);
            ResultSet rs = ps.executeQuery();
            while (rs.next()) {
                result.add(new LogEntry(
                    rs.getString("author_id"),
                    rs.getInt("delta"),
                    rs.getString("reason"),
                    rs.getString("created_at")
                ));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return result;
    }

    // ========================== GUILD CONFIG ==========================

    /**
     * Установить канал репутации для сервера.
     *
     * @param guildId   ID сервера
     * @param channelId ID канала
     */
    public synchronized void setRepChannel(String guildId, String channelId) {
        String oldChannelId = getRepChannelId(guildId);
        if (channelId.equals(oldChannelId)) {
            return; // Канал не изменился, не сбрасываем message_id
        }

        try (PreparedStatement ps = connection.prepareStatement("""
                INSERT INTO guild_config (guild_id, channel_id, message_id)
                VALUES (?, ?, NULL)
                ON CONFLICT(guild_id)
                DO UPDATE SET channel_id = ?, message_id = NULL
            """)) {
            ps.setString(1, guildId);
            ps.setString(2, channelId);
            ps.setString(3, channelId);
            ps.executeUpdate();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    /**
     * Получить ID канала репутации.
     *
     * @param guildId ID сервера
     * @return ID канала или null
     */
    public synchronized String getRepChannelId(String guildId) {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT channel_id FROM guild_config WHERE guild_id = ?")) {
            ps.setString(1, guildId);
            ResultSet rs = ps.executeQuery();
            if (rs.next()) {
                return rs.getString("channel_id");
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return null;
    }

    /**
     * Установить ID сообщения-таблицы в канале репутации.
     *
     * @param guildId   ID сервера
     * @param messageId ID сообщения
     */
    public synchronized void setLeaderboardMessageId(String guildId, String messageId) {
        try (PreparedStatement ps = connection.prepareStatement("""
                UPDATE guild_config SET message_id = ? WHERE guild_id = ?
            """)) {
            ps.setString(1, messageId);
            ps.setString(2, guildId);
            ps.executeUpdate();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    /**
     * Получить ID сообщения-таблицы.
     *
     * @param guildId ID сервера
     * @return ID сообщения или null
     */
    public synchronized String getLeaderboardMessageId(String guildId) {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT message_id FROM guild_config WHERE guild_id = ?")) {
            ps.setString(1, guildId);
            ResultSet rs = ps.executeQuery();
            if (rs.next()) {
                return rs.getString("message_id");
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return null;
    }

    // ========================== USER STATUS ==========================

    /**
     * Установить пользовательский статус (звание) участника сервера.
     *
     * @param guildId ID сервера
     * @param userId  ID пользователя
     * @param status  текст статуса (например, "Помощник", "VIP")
     */
    public synchronized void setUserStatus(String guildId, String userId, String status) {
        try (PreparedStatement ps = connection.prepareStatement("""
                INSERT INTO reputation (guild_id, user_id, score, status)
                VALUES (?, ?, 10000, ?)
                ON CONFLICT(guild_id, user_id)
                DO UPDATE SET status = ?
            """)) {
            ps.setString(1, guildId);
            ps.setString(2, userId);
            ps.setString(3, status);
            ps.setString(4, status);
            ps.executeUpdate();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    /**
     * Получить пользовательский статус участника.
     *
     * @param guildId ID сервера
     * @param userId  ID пользователя
     * @return статус или null если не задан
     */
    public synchronized String getUserStatus(String guildId, String userId) {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT status FROM reputation WHERE guild_id = ? AND user_id = ?")) {
            ps.setString(1, guildId);
            ps.setString(2, userId);
            ResultSet rs = ps.executeQuery();
            if (rs.next()) {
                return rs.getString("status");
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return null;
    }

    // ========================== RECORD CLASSES ==========================

    /**
     * Запись о репутации пользователя.
     *
     * @param userId ID пользователя
     * @param score  текущая репутация
     * @param status пользовательский статус (может быть null)
     */
    public record ReputationEntry(String userId, int score, String status) {}

    /**
     * Запись лога изменения репутации.
     *
     * @param authorId  ID того, кто изменил
     * @param delta     величина изменения
     * @param reason    причина (может быть null)
     * @param createdAt дата и время изменения
     */
    public record LogEntry(String authorId, int delta, String reason, String createdAt) {}
}
