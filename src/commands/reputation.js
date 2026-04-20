const { SlashCommandBuilder, EmbedBuilder } = require('discord.js');
const { getReputation } = require('../database');

module.exports = {
    data: new SlashCommandBuilder()
        .setName('reputation')
        .setDescription('Посмотреть репутацию пользователя')
        .addUserOption(option =>
            option
                .setName('пользователь')
                .setDescription('Чью репутацию посмотреть (по умолчанию — свою)')
                .setRequired(false)
        ),

    async execute(interaction) {
        const target = interaction.options.getUser('пользователь') || interaction.user;
        const guildId = interaction.guildId;
        const score = getReputation(guildId, target.id);

        // Определяем цвет по уровню репутации
        let color;
        if (score >= 1250) color = 0x57F287;      // Высокая — зелёный
        else if (score >= 1000) color = 0x5865F2;  // Средняя — синий
        else if (score >= 750) color = 0xFEE75C;   // Ниже среднего — жёлтый
        else color = 0xED4245;                      // Низкая — красный

        // Определяем статус
        let status;
        if (score >= 1500) status = '🌟 Легенда';
        else if (score >= 1250) status = '⭐ Уважаемый';
        else if (score >= 1000) status = '👤 Обычный';
        else if (score >= 750) status = '⚠️ Сомнительный';
        else status = '🚫 Неблагонадёжный';

        const embed = new EmbedBuilder()
            .setColor(color)
            .setTitle(`Репутация — ${target.displayName}`)
            .setThumbnail(target.displayAvatarURL({ size: 128 }))
            .addFields(
                { name: '📊 Репутация', value: `**${score}**`, inline: true },
                { name: '🏷️ Статус', value: status, inline: true },
            )
            .setFooter({ text: `ID: ${target.id}` })
            .setTimestamp();

        return interaction.reply({ embeds: [embed] });
    },
};
