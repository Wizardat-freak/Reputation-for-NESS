const { REST, Routes } = require('discord.js');
const fs = require('fs');
const path = require('path');
const config = require('../config.json');

const commands = [];
const commandsPath = path.join(__dirname, 'commands');
const commandFiles = fs.readdirSync(commandsPath).filter(file => file.endsWith('.js'));

for (const file of commandFiles) {
    const command = require(path.join(commandsPath, file));
    if ('data' in command) {
        commands.push(command.data.toJSON());
        console.log(`[✓] Найдена команда: /${command.data.name}`);
    }
}

const rest = new REST({ version: '10' }).setToken(config.token);

(async () => {
    try {
        console.log(`\n🔄 Регистрация ${commands.length} команд(ы)...\n`);

        const data = await rest.put(
            Routes.applicationCommands(config.clientId),
            { body: commands },
        );

        console.log(`✅ Успешно зарегистрировано ${data.length} глобальных команд!`);
        console.log('⏳ Глобальные команды могут появиться в Discord в течение ~1 часа.');
        console.log('   Для мгновенного обновления используйте guild-specific команды.\n');
    } catch (error) {
        console.error('❌ Ошибка регистрации команд:', error);
    }
})();
