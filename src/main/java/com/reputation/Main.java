package com.reputation;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.entities.Activity;
import net.dv8tion.jda.api.requests.GatewayIntent;
import net.dv8tion.jda.api.utils.MemberCachePolicy;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/**
 * Точка входа Discord-бота репутации.
 * <p>
 * Загружает конфигурацию, инициализирует базу данных,
 * подключается к Discord и регистрирует обработчики команд.
 * </p>
 *
 * @author Reputation Bot
 * @version 1.0.0
 */
public class Main {

    /**
     * Запуск бота.
     *
     * @param args аргументы командной строки (не используются)
     * @throws Exception если не удалось запустить бота
     */
    public static void main(String[] args) throws Exception {
        // Загружаем конфигурацию
        Properties config = loadConfig();
        String token = config.getProperty("token");

        if (token == null || token.isBlank() || token.startsWith("ВСТАВЬТЕ")) {
            System.err.println("❌ Токен не задан! Отредактируйте config.properties");
            System.exit(1);
        }

        // Инициализируем базу данных
        Database database = new Database();
        database.init();
        System.out.println("[✓] База данных инициализирована");

        // Строим JDA-клиент
        JDA jda = JDABuilder.createDefault(token)
                .setActivity(Activity.watching("за репутацией"))
                .build();

        jda.awaitReady();

        // Инициализируем менеджеры
        ReputationManager repManager = new ReputationManager(database, jda);
        StatusManager statusManager = new StatusManager(jda);

        // Регистрация обработчика команд
        CommandListener listener = new CommandListener(repManager, statusManager, database);
        jda.addEventListener(listener);
        listener.registerCommands(jda);

        System.out.println();
        System.out.println("🤖 Бот запущен как " + jda.getSelfUser().getName());
        System.out.println("📡 Серверов: " + jda.getGuilds().size());
        System.out.println("⏰ " + java.time.LocalDateTime.now()
                .format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm:ss")));
        System.out.println();
    }

    /**
     * Загружает конфигурацию из файла config.properties.
     *
     * @return объект Properties с настройками
     * @throws IOException если файл не найден или не читается
     */
    private static Properties loadConfig() throws IOException {
        Properties props = new Properties();
        try (InputStream is = new FileInputStream("config.properties")) {
            props.load(is);
        }
        return props;
    }
}
