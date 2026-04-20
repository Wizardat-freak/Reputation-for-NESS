const { SlashCommandBuilder, EmbedBuilder } = require('discord.js');
const { getLeaderboard } = require('../database');

module.exports = {
    data: new SlashCommandBuilder()
        .setName('leaderboard')
        .setDescription('Топ-10 по репутации на сервере'),

    async execute(interaction) {
        const guildId = interaction.guildId;
        const top = getLeaderboard(guildId, 10);

        if (top.length === 0) {
            return interaction.reply({
                content: '📭 Пока никто не получал репутацию на этом сервере.',
                ephemeral: true,
            });
        }

        const medals = ['🥇', '🥈', '🥉'];
        const lines = top.map((entry, i) => {
            const medal = medals[i] || `**${i + 1}.**`;
            return `${medal} <@${entry.user_id}> — **${entry.score}** очков`;
        });

        const embed = new EmbedBuilder()
            .setColor(0xFEE75C)
            .setTitle('🏆 Таблица лидеров по репутации')
            .setDescription(lines.join('\n'))
            .setFooter({ text: `Сервер: ${interaction.guild.name}` })
            .setTimestamp();

        return interaction.reply({ embeds: [embed] });
    },
};
