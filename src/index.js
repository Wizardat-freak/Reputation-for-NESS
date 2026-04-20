const { Client, GatewayIntentBits, Collection } = require('discord.js');
const fs = require('fs');
const path = require('path');
const { initDatabase } = require('./database');
const config = require('../config.json');

// Создаём клиент Discord
const client = new Client({
    intents: [GatewayIntentBits.Guilds],
});

// Загружаем все команды из папки commands/
client.commands = new Collection();
const commandsPath = path.join(__dirname, 'commands');
const commandFiles = fs.readdirSync(commandsPath).filter(file => file.endsWith('.js'));

for (const file of commandFiles) {
    const command = require(path.join(commandsPath, file));
    if ('data' in command && 'execute' in command) {
        client.commands.set(command.data.name, command);
        console.log(`[✓] Команда загружена: /${command.data.name}`);
    } else {
        console.warn(`[✗] Команда ${file} пропущена — отсутствует data или execute`);
    }
}

// Обработка slash-команд
client.on('interactionCreate', async (interaction) => {
    if (!interaction.isChatInputCommand()) return;

    const command = client.commands.get(interaction.commandName);
    if (!command) {
        console.warn(`Неизвестная команда: ${interaction.commandName}`);
        return;
    }

    try {
        await command.execute(interaction);
    } catch (error) {
        console.error(`Ошибка при выполнении /${interaction.commandName}:`, error);

        const errorMessage = {
            content: '❌ Произошла ошибка при выполнении команды. Попробуйте позже.',
            ephemeral: true,
        };

        if (interaction.replied || interaction.deferred) {
            await interaction.followUp(errorMessage);
        } else {
            await interaction.reply(errorMessage);
        }
    }
});

// Готовность бота
client.once('ready', (c) => {
    console.log(`\n🤖 Бот запущен как ${c.user.tag}`);
    console.log(`📡 Серверов: ${c.guilds.cache.size}`);
    console.log(`⏰ ${new Date().toLocaleString('ru-RU')}\n`);
});

// Запуск: инициализируем БД, затем логинимся
(async () => {
    try {
        await initDatabase();
        await client.login(config.token);
    } catch (error) {
        console.error('❌ Ошибка запуска бота:', error);
        process.exit(1);
    }
})();
