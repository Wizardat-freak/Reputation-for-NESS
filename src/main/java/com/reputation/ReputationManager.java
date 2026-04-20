package com.reputation;

import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;

import java.awt.Color;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Менеджер репутации — бизнес-логика управления репутацией.
 * <p>
 * Отвечает за:
 * <ul>
 *   <li>Добавление и снятие репутации</li>
 *   <li>Сброс репутации до 10000</li>
 *   <li>Обновление сообщения-таблицы в канале репутации</li>
 * </ul>
 * </p>
 *
 * @author Reputation Bot
 * @version 1.0.0
 */
public class ReputationManager {

    private final Database database;
    private final JDA jda;
    private final Set<String> lockingGuilds = Collections.synchronizedSet(new HashSet<>());

    private static final int DEFAULT_REPUTATION = 10000;
    private static final int MIN_REPUTATION = 0;
    private static final int MAX_REPUTATION = 10000;

    /**
     * Создаёт менеджер репутации.
     *
     * @param database объект базы данных
     * @param jda      JDA-клиент
     */
    public ReputationManager(Database database, JDA jda) {
        this.database = database;
        this.jda = jda;
    }

    /**
     * Добавить репутацию пользователю.
     *
     * @param guildId  ID сервера
     * @param targetId ID получателя
     * @param authorId ID того, кто добавляет
     * @param amount   количество (положительное)
     * @param reason   причина (может быть null)
     * @return новое значение репутации
     */
    public int addReputation(String guildId, String targetId, String authorId,
                             int amount, String reason) {
        return database.changeReputation(guildId, targetId, authorId, amount, reason);
    }

    /**
     * Снять репутацию у пользователя.
     *
     * @param guildId  ID сервера
     * @param targetId ID цели
     * @param authorId ID того, кто снимает
     * @param amount   количество (положительное, будет вычтено)
     * @param reason   причина (может быть null)
     * @return новое значение репутации
     */
    public int removeReputation(String guildId, String targetId, String authorId,
                                int amount, String reason) {
        return database.changeReputation(guildId, targetId, authorId, -amount, reason);
    }

    /**
     * Сбросить репутацию пользователя до значения по умолчанию (10000).
     *
     * @param guildId  ID сервера
     * @param targetId ID пользователя
     * @param authorId ID того, кто сбрасывает
     * @return значение после сброса (10000)
     */
    public int resetReputation(String guildId, String targetId, String authorId) {
        int current = database.getReputation(guildId, targetId);
        int delta = DEFAULT_REPUTATION - current;
        // Устанавливаем ровно 10000 и логируем изменение
        database.setReputation(guildId, targetId, DEFAULT_REPUTATION);
        if (delta != 0) {
            // Записываем в лог через changeReputation с нулевым эффектом,
            // но лог будет создан. Проще записать лог напрямую:
            database.changeReputation(guildId, targetId, authorId, 0,
                    "Сброс репутации: " + current + " → " + DEFAULT_REPUTATION);
        }
        return DEFAULT_REPUTATION;
    }

    /**
     * Получить репутацию пользователя.
     *
     * @param guildId ID сервера
     * @param userId  ID пользователя
     * @return текущая репутация
     */
    public int getReputation(String guildId, String userId) {
        return database.getReputation(guildId, userId);
    }

    /**
     * Обновить сообщение-таблицу репутации в выделенном канале.
     * <p>
     * Если канал настроен, бот ищет существующее сообщение и редактирует его.
     * Если сообщения нет — создаёт новое.
     * </p>
     *
     * @param guildId ID сервера
     */
    public void updateReputationChannel(String guildId) {
        String channelId = database.getRepChannelId(guildId);
        if (channelId == null) return;

        TextChannel channel = jda.getTextChannelById(channelId);
        if (channel == null) return;

        try {
            MessageEmbed embed = buildLeaderboardEmbed(guildId);
            String messageId = database.getLeaderboardMessageId(guildId);

            if (messageId != null) {
                // Пытаемся отредактировать существующее сообщение
                channel.editMessageEmbedsById(messageId, embed).queue(
                    success -> {},
                    error -> {
                        // Сообщение удалено или недоступно — пытаемся создать новое
                        if (lockingGuilds.add(guildId)) {
                            try {
                                channel.sendMessageEmbeds(embed).queue(
                                    msg -> {
                                        database.setLeaderboardMessageId(guildId, msg.getId());
                                        lockingGuilds.remove(guildId);
                                    },
                                    err -> lockingGuilds.remove(guildId)
                                );
                            } catch (Exception ignored) {
                                lockingGuilds.remove(guildId);
                            }
                        }
                    }
                );
            } else {
                // Первое сообщение — создаём с блокировкой, чтобы не было дублей
                if (lockingGuilds.add(guildId)) {
                    try {
                        channel.sendMessageEmbeds(embed).queue(
                            msg -> {
                                database.setLeaderboardMessageId(guildId, msg.getId());
                                lockingGuilds.remove(guildId);
                            },
                            err -> lockingGuilds.remove(guildId)
                        );
                    } catch (Exception e) {
                        lockingGuilds.remove(guildId);
                        throw e; // Пробрасываем в общий catch
                    }
                }
            }
        } catch (Exception e) {
            System.err.println("[✗] Не удалось обновить канал репутации: " + e.getMessage());
        }
    }

    /**
     * Построить embed-сообщение с таблицей лидеров.
     *
     * @param guildId ID сервера
     * @return готовый embed
     */
    private MessageEmbed buildLeaderboardEmbed(String guildId) {
        List<Database.ReputationEntry> leaderboard = database.getLeaderboard(guildId, 50);

        StringBuilder description = new StringBuilder();
        if (leaderboard.isEmpty()) {
            description.append("*Пока нет данных о репутации*");
        } else {
            for (int i = 0; i < leaderboard.size(); i++) {
                Database.ReputationEntry entry = leaderboard.get(i);
                description.append("**").append(i + 1).append(".** ")
                        .append("<@").append(entry.userId()).append("> — **")
                        .append(entry.score()).append("**\n");
            }
        }

        String updateTime = LocalDateTime.now()
                .format(DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm:ss"));

        return new EmbedBuilder()
                .setColor(new Color(0xFEE75C))
                .setTitle("📊 Репутация участников сервера")
                .setDescription(description.toString())
                .setFooter("Последнее обновление: " + updateTime)
                .setTimestamp(Instant.now())
                .build();
    }
}
