package com.reputation;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.Activity;
import okhttp3.*;

import java.io.IOException;

/**
 * Менеджер статуса и описания бота.
 * <p>
 * Класс принимает текстовое описание и записывает его
 * в профиль бота (раздел «О себе» / Description).
 * Использует Discord REST API ({@code PATCH /applications/@me}).
 * </p>
 *
 * <h3>Пример использования:</h3>
 * <pre>{@code
 * StatusManager manager = new StatusManager(jda);
 * manager.setDescription("Слежу за репутацией на сервере");
 * }</pre>
 *
 * @author Reputation Bot
 * @version 1.0.0
 */
public class StatusManager {

    private final JDA jda;
    private final OkHttpClient httpClient;

    /**
     * Создаёт менеджер статуса.
     *
     * @param jda JDA-клиент для управления присутствием и получения токена
     */
    public StatusManager(JDA jda) {
        this.jda = jda;
        this.httpClient = new OkHttpClient();
    }

    /**
     * Устанавливает описание профиля бота (раздел «О себе»).
     * <p>
     * Отправляет PATCH-запрос к Discord API для обновления
     * поля {@code description} приложения.
     * </p>
     *
     * @param description текст описания для профиля бота
     * @param callback    обратный вызов с результатом (true — успех, false — ошибка)
     */
    public void setDescription(String description, DescriptionCallback callback) {
        // Экранируем спецсимволы для JSON
        String escaped = description
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n");

        String json = "{\"description\":\"" + escaped + "\"}";

        RequestBody body = RequestBody.create(json, MediaType.parse("application/json"));

        Request request = new Request.Builder()
                .url("https://discord.com/api/v10/applications/@me")
                .patch(body)
                .addHeader("Authorization", jda.getToken())
                .build();

        httpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                System.err.println("[✗] Ошибка установки описания: " + e.getMessage());
                if (callback != null) callback.onResult(false);
            }

            @Override
            public void onResponse(Call call, Response response) {
                boolean success = response.isSuccessful();
                if (!success) {
                    try {
                        System.err.println("[✗] Discord API вернул " + response.code()
                                + ": " + response.body().string());
                    } catch (IOException ignored) {}
                }
                response.close();
                if (callback != null) callback.onResult(success);
            }
        });
    }

    /**
     * Устанавливает статус активности бота (видимый в списке участников).
     *
     * @param text текст статуса
     */
    public void setActivity(String text) {
        if (text == null || text.isBlank()) {
            jda.getPresence().setActivity(null);
        } else {
            jda.getPresence().setActivity(Activity.customStatus(text));
        }
    }

    /**
     * Убирает статус активности бота.
     */
    public void clearActivity() {
        jda.getPresence().setActivity(null);
    }

    /**
     * Функциональный интерфейс для обратного вызова установки описания.
     */
    @FunctionalInterface
    public interface DescriptionCallback {
        /**
         * Вызывается после завершения запроса.
         *
         * @param success true если описание успешно обновлено
         */
        void onResult(boolean success);
    }
}
