package com.reputation;

import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;

import java.awt.Color;
import java.time.Instant;
import java.util.List;

/**
 * Обработчик всех slash-команд бота.
 * <p>
 * Команды:
 * <ul>
 *   <li><b>/rep</b> — добавить репутацию</li>
 *   <li><b>/derep</b> — снять репутацию</li>
 *   <li><b>/reputation</b> — посмотреть репутацию</li>
 *   <li><b>/resetrep</b> — сбросить репутацию до 10000</li>
 *   <li><b>/setstatus</b> — установить статус бота</li>
 *   <li><b>/setchannel</b> — назначить канал для репутации</li>
 * </ul>
 * Все команды (кроме /reputation) требуют право {@link Permission#MANAGE_ROLES}.
 * </p>
 *
 * @author Reputation Bot
 * @version 1.0.0
 */
public class CommandListener extends ListenerAdapter {

    private final ReputationManager repManager;
    private final StatusManager statusManager;
    private final Database database;

    /**
     * Создаёт обработчик команд.
     *
     * @param repManager    менеджер репутации
     * @param statusManager менеджер статуса
     * @param database      объект базы данных
     */
    public CommandListener(ReputationManager repManager, StatusManager statusManager, Database database) {
        this.repManager = repManager;
        this.statusManager = statusManager;
        this.database = database;
    }

    /**
     * Регистрирует все slash-команды в Discord API.
     *
     * @param jda JDA-клиент
     */
    public void registerCommands(JDA jda) {
        jda.updateCommands().addCommands(
            Commands.slash("rep", "Добавить репутацию пользователю")
                .addOption(OptionType.USER, "user", "Кому добавить репутацию", true)
                .addOptions(new OptionData(OptionType.INTEGER, "amount", "Количество", true)
                        .setMinValue(1))
                .addOption(OptionType.STRING, "reason", "Причина изменения", false),

            Commands.slash("derep", "Снять репутацию у пользователя")
                .addOption(OptionType.USER, "user", "У кого снять репутацию", true)
                .addOptions(new OptionData(OptionType.INTEGER, "amount", "Количество", true)
                        .setMinValue(1))
                .addOption(OptionType.STRING, "reason", "Причина изменения", false),

            Commands.slash("reputation", "Посмотреть репутацию пользователя")
                .addOption(OptionType.USER, "user", "Чью репутацию посмотреть (по умолчанию — свою)", false),

            Commands.slash("resetrep", "Сбросить репутацию пользователя до 10000")
                .addOption(OptionType.USER, "user", "Кому сбросить репутацию", true),

            Commands.slash("setstatus", "Установить статус (звание) пользователю")
                .addOption(OptionType.USER, "user", "Кому установить статус", true)
                .addOptions(new OptionData(OptionType.STRING, "description", "Текст статуса (до 200 символов)", true)
                        .setMaxLength(200)),

            Commands.slash("setchannel", "Назначить текущий канал для отображения репутации")
        ).queue(
            cmds -> System.out.println("[✓] Зарегистрировано " + cmds.size() + " команд"),
            err -> System.err.println("[✗] Ошибка регистрации команд: " + err.getMessage())
        );
    }

    /**
     * Обработка входящих slash-команд.
     *
     * @param event событие взаимодействия
     */
    @Override
    public void onSlashCommandInteraction(SlashCommandInteractionEvent event) {
        if (event.getGuild() == null) {
            event.reply("❌ Команды работают только на сервере.")
                    .setEphemeral(true).queue();
            return;
        }

        // Проверка прав: /reputation доступна всем, остальные — только с MANAGE_ROLES
        String commandName = event.getName();
        if (!commandName.equals("reputation")) {
            if (event.getMember() == null ||
                !event.getMember().hasPermission(Permission.MANAGE_ROLES)) {
                event.reply("❌ У вас нет прав для этой команды.\nНеобходимо: **Управление ролями**")
                        .setEphemeral(true).queue();
                return;
            }
        }

        switch (commandName) {
            case "rep"        -> handleRep(event);
            case "derep"      -> handleDerep(event);
            case "reputation" -> handleReputation(event);
            case "resetrep"   -> handleResetRep(event);
            case "setstatus"  -> handleSetStatus(event);
            case "setchannel" -> handleSetChannel(event);
        }
    }

    // ======================== COMMAND HANDLERS ========================

    /**
     * /rep user amount [reason] — добавить репутацию.
     */
    private void handleRep(SlashCommandInteractionEvent event) {
        User target = event.getOption("user", OptionMapping::getAsUser);
        long amount = event.getOption("amount", OptionMapping::getAsLong);
        String reason = event.getOption("reason") != null
                ? event.getOption("reason").getAsString() : null;
        String guildId = event.getGuild().getId();

        // Проверка: репутация уже максимальная
        int current = repManager.getReputation(guildId, target.getId());
        if (current >= 10000) {
            event.reply("⛔ **" + target.getEffectiveName() + "** — идеальный член партии! Репутация и так на максимуме. Повышать некуда.")
                    .setEphemeral(true).queue();
            return;
        }

        int newScore = repManager.addReputation(guildId, target.getId(),
                event.getUser().getId(), (int) amount, reason);

        EmbedBuilder embed = new EmbedBuilder()
                .setColor(new Color(0x57F287))
                .setTitle("⬆️ Репутация повышена (+" + amount + ")")
                .setThumbnail(target.getEffectiveAvatarUrl())
                .addField("👤 Кому", target.getAsMention(), true)
                .addField("📊 Новая репутация", "**" + newScore + "**", true)
                .addField("✍️ Кем", event.getUser().getAsMention(), true)
                .setTimestamp(Instant.now());

        if (reason != null) {
            embed.addField("💬 Причина", reason, false);
        }

        event.replyEmbeds(embed.build()).queue();
        repManager.updateReputationChannel(guildId);
    }

    /**
     * /derep user amount [reason] — снять репутацию.
     */
    private void handleDerep(SlashCommandInteractionEvent event) {
        User target = event.getOption("user", OptionMapping::getAsUser);
        long amount = event.getOption("amount", OptionMapping::getAsLong);
        String reason = event.getOption("reason") != null
                ? event.getOption("reason").getAsString() : null;
        String guildId = event.getGuild().getId();

        // Проверка: репутация уже на нуле
        int current = repManager.getReputation(guildId, target.getId());
        if (current <= 0) {
            event.reply("⛔ У этого отброса **" + target.getEffectiveName() + "** репутация и так на дне. Ниже падать некуда.")
                    .setEphemeral(true).queue();
            return;
        }

        int newScore = repManager.removeReputation(guildId, target.getId(),
                event.getUser().getId(), (int) amount, reason);

        EmbedBuilder embed = new EmbedBuilder()
                .setColor(new Color(0xED4245))
                .setTitle("⬇️ Репутация понижена (-" + amount + ")")
                .setThumbnail(target.getEffectiveAvatarUrl())
                .addField("👤 Кому", target.getAsMention(), true)
                .addField("📊 Новая репутация", "**" + newScore + "**", true)
                .addField("✍️ Кем", event.getUser().getAsMention(), true)
                .setTimestamp(Instant.now());

        if (reason != null) {
            embed.addField("💬 Причина", reason, false);
        }

        event.replyEmbeds(embed.build()).queue();
        repManager.updateReputationChannel(guildId);
    }

    /**
     * /reputation [user] — посмотреть репутацию.
     */
    private void handleReputation(SlashCommandInteractionEvent event) {
        User target = event.getOption("user") != null
                ? event.getOption("user").getAsUser()
                : event.getUser();
        String guildId = event.getGuild().getId();
        int score = repManager.getReputation(guildId, target.getId());
        String customStatus = database.getUserStatus(guildId, target.getId());

        // Цвет и статус по уровню
        Color color;
        String tierStatus;
        if (score >= 8000) {
            color = new Color(0x57F287);
            tierStatus = "🌟 Легенда";
        } else if (score >= 6000) {
            color = new Color(0x5865F2);
            tierStatus = "⭐ Уважаемый";
        } else if (score >= 4000) {
            color = new Color(0xFEE75C);
            tierStatus = "👤 Обычный";
        } else if (score >= 2000) {
            color = new Color(0xE67E22);
            tierStatus = "⚠️ Сомнительный";
        } else {
            color = new Color(0xED4245);
            tierStatus = "🚫 Неблагонадёжный";
        }

        EmbedBuilder embed = new EmbedBuilder()
                .setColor(color)
                .setTitle("Репутация — " + target.getEffectiveName())
                .setThumbnail(target.getEffectiveAvatarUrl())
                .addField("📊 Репутация", "**" + score + "** / 10000", true)
                .addField("🏷️ Уровень", tierStatus, true);

        if (customStatus != null) {
            embed.addField("📛 Статус", "**" + customStatus + "**", false);
        }

        embed.setFooter("ID: " + target.getId())
             .setTimestamp(Instant.now());

        event.replyEmbeds(embed.build()).queue();
    }

    /**
     * /resetrep user — сбросить репутацию до 10000.
     */
    private void handleResetRep(SlashCommandInteractionEvent event) {
        User target = event.getOption("user", OptionMapping::getAsUser);
        String guildId = event.getGuild().getId();

        int newScore = repManager.resetReputation(guildId, target.getId(), event.getUser().getId());

        EmbedBuilder embed = new EmbedBuilder()
                .setColor(new Color(0x5865F2))
                .setTitle("🔄 Репутация сброшена")
                .setThumbnail(target.getEffectiveAvatarUrl())
                .addField("👤 Кому", target.getAsMention(), true)
                .addField("📊 Репутация", "**" + newScore + "**", true)
                .addField("✍️ Кем", event.getUser().getAsMention(), true)
                .setTimestamp(Instant.now());

        event.replyEmbeds(embed.build()).queue();
        repManager.updateReputationChannel(guildId);
    }

    /**
     * /setstatus user description — установить статус (звание) пользователю.
     */
    private void handleSetStatus(SlashCommandInteractionEvent event) {
        User target = event.getOption("user", OptionMapping::getAsUser);
        String description = event.getOption("description", OptionMapping::getAsString);
        String guildId = event.getGuild().getId();

        database.setUserStatus(guildId, target.getId(), description);

        EmbedBuilder embed = new EmbedBuilder()
                .setColor(new Color(0x5865F2))
                .setTitle("📛 Статус установлен")
                .setThumbnail(target.getEffectiveAvatarUrl())
                .addField("👤 Кому", target.getAsMention(), true)
                .addField("📛 Статус", "**" + description + "**", true)
                .addField("✍️ Кем", event.getUser().getAsMention(), true)
                .setTimestamp(Instant.now());

        event.replyEmbeds(embed.build()).queue();
        repManager.updateReputationChannel(guildId);
    }

    /**
     * /setchannel — назначить текущий канал для отображения репутации.
     */
    private void handleSetChannel(SlashCommandInteractionEvent event) {
        String guildId = event.getGuild().getId();
        String channelId = event.getChannel().getId();

        database.setRepChannel(guildId, channelId);

        EmbedBuilder embed = new EmbedBuilder()
                .setColor(new Color(0x57F287))
                .setTitle("✅ Канал репутации установлен")
                .setDescription("Этот канал теперь используется для отображения таблицы репутации.")
                .setTimestamp(Instant.now());

        event.replyEmbeds(embed.build()).queue();

        // Сразу публикуем таблицу
        repManager.updateReputationChannel(guildId);
    }
}
