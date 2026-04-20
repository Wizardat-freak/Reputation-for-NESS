const { SlashCommandBuilder, EmbedBuilder } = require('discord.js');
const { changeReputation, getLastGiven } = require('../database');

const COOLDOWN_MS = 24 * 60 * 60 * 1000; // 24 часа

module.exports = {
    data: new SlashCommandBuilder()
        .setName('derep')
        .setDescription('Снять -1 репутации у пользователя')
        .addUserOption(option =>
            option
                .setName('пользователь')
                .setDescription('У кого снять репутацию')
                .setRequired(true)
        )
        .addStringOption(option =>
            option
                .setName('причина')
                .setDescription('Причина (необязательно)')
                .setRequired(false)
        ),

    async execute(interaction) {
        const target = interaction.options.getUser('пользователь');
        const reason = interaction.options.getString('причина');
        const author = interaction.user;
        const guildId = interaction.guildId;

        // Проверка: нельзя себе
        if (target.id === author.id) {
            return interaction.reply({
                content: '❌ Нельзя снимать репутацию самому себе!',
                ephemeral: true,
            });
        }

        // Проверка: нельзя ботам
        if (target.bot) {
            return interaction.reply({
                content: '❌ Нельзя снимать репутацию ботам!',
                ephemeral: true,
            });
        }

        // Проверка кулдауна
        const lastGiven = getLastGiven(guildId, author.id, target.id);
        if (lastGiven) {
            const lastTime = new Date(lastGiven + 'Z').getTime();
            const elapsed = Date.now() - lastTime;
            if (elapsed < COOLDOWN_MS) {
                const remaining = COOLDOWN_MS - elapsed;
                const hours = Math.floor(remaining / (1000 * 60 * 60));
                const minutes = Math.floor((remaining % (1000 * 60 * 60)) / (1000 * 60));
                return interaction.reply({
                    content: `⏳ Вы уже меняли репутацию этому пользователю. Подождите **${hours}ч ${minutes}мин**.`,
                    ephemeral: true,
                });
            }
        }

        // Изменяем репутацию
        const newScore = changeReputation(guildId, target.id, author.id, -5, reason);

        const embed = new EmbedBuilder()
            .setColor(0xED4245)
            .setTitle('⬇️ Репутация понижена (-5)')
            .setThumbnail(target.displayAvatarURL({ size: 64 }))
            .addFields(
                { name: '👤 Кому', value: `${target}`, inline: true },
                { name: '📊 Новая репутация', value: `**${newScore}**`, inline: true },
                { name: '✍️ От', value: `${author}`, inline: true },
            )
            .setTimestamp();

        if (reason) {
            embed.addFields({ name: '💬 Причина', value: reason });
        }

        return interaction.reply({ embeds: [embed] });
    },
};
