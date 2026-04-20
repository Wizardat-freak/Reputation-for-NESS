package com.reputation;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.Activity;

/**
 * Менеджер статуса бота.
 * <p>
 * Класс принимает текстовое описание и устанавливает его
 * в качестве статуса (Activity) Discord-бота.
 * </p>
 *
 * <h3>Пример использования:</h3>
 * <pre>{@code
 * StatusManager manager = new StatusManager(jda);
 * manager.setStatus("Слежу за репутацией");
 * }</pre>
 *
 * @author Reputation Bot
 * @version 1.0.0
 */
public class StatusManager {

    private final JDA jda;

    /**
     * Создаёт менеджер статуса.
     *
     * @param jda JDA-клиент для управления присутствием
     */
    public StatusManager(JDA jda) {
        this.jda = jda;
    }

    /**
     * Устанавливает статус бота с указанным описанием.
     * <p>
     * Статус отображается как «Смотрит: {description}» в Discord.
     * </p>
     *
     * @param description текст статуса для отображения
     */
    public void setStatus(String description) {
        if (description == null || description.isBlank()) {
            jda.getPresence().setActivity(null);
        } else {
            jda.getPresence().setActivity(Activity.customStatus(description));
        }
    }

    /**
     * Устанавливает статус бота типа "Playing" (Играет в...).
     *
     * @param description текст
     */
    public void setPlayingStatus(String description) {
        jda.getPresence().setActivity(Activity.playing(description));
    }

    /**
     * Устанавливает статус бота типа "Watching" (Смотрит...).
     *
     * @param description текст
     */
    public void setWatchingStatus(String description) {
        jda.getPresence().setActivity(Activity.watching(description));
    }

    /**
     * Убирает статус бота.
     */
    public void clearStatus() {
        jda.getPresence().setActivity(null);
    }
}
