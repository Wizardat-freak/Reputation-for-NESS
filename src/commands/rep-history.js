const { SlashCommandBuilder, EmbedBuilder } = require('discord.js');
const { getHistory } = require('../database');

module.exports = {
    data: new SlashCommandBuilder()
        .setName('rep-history')
        .setDescription('История изменений репутации')
        .addUserOption(option =>
            option
                .setName('пользователь')
                .setDescription('Чью историю посмотреть (по умолчанию — свою)')
                .setRequired(false)
        ),

    async execute(interaction) {
        const target = interaction.options.getUser('пользователь') || interaction.user;
        const guildId = interaction.guildId;
        const history = getHistory(guildId, target.id, 10);

        if (history.length === 0) {
            return interaction.reply({
                content: `📭 История репутации для ${target} пуста.`,
                ephemeral: true,
            });
        }

        const lines = history.map(entry => {
            const sign = entry.delta > 0 ? '⬆️ +5' : '⬇️ -5';
            const date = new Date(entry.created_at + 'Z');
            const dateStr = date.toLocaleDateString('ru-RU', {
                day: '2-digit',
                month: '2-digit',
                year: 'numeric',
                hour: '2-digit',
                minute: '2-digit',
            });
            const reason = entry.reason ? ` — *${entry.reason}*` : '';
            return `${sign} от <@${entry.author_id}> (${dateStr})${reason}`;
        });

        const embed = new EmbedBuilder()
            .setColor(0x95A5A6)
            .setTitle(`📜 История репутации — ${target.displayName}`)
            .setThumbnail(target.displayAvatarURL({ size: 64 }))
            .setDescription(lines.join('\n'))
            .setFooter({ text: 'Последние 10 записей' })
            .setTimestamp();

        return interaction.reply({ embeds: [embed] });
    },
};
