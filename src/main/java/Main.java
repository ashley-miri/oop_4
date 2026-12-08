import org.telegram.telegrambots.longpolling.TelegramBotsLongPollingApplication;

public class Main {

    public static void main(String[] args) throws Exception {
        String token = "9163056923:AAHwJuqLvZKw1ij1Q1S3dcw7T3NhQRjOmrw";
        if (token == null || token.isBlank()) {
            throw new IllegalStateException(
                "Задай переменную окружения BOT_TOKEN"
            );
        }

        UserDB userRepository = new UserDB("bot.json");
        LetiApi apiClient = new LetiApi();
        BotService scheduleService = new BotService(apiClient);
        TgBot bot = new TgBot(
            token,
            userRepository,
            apiClient,
            scheduleService
        );

        try (
            TelegramBotsLongPollingApplication app =
                new TelegramBotsLongPollingApplication()
        ) {
            app.registerBot(token, bot);
            System.out.println("Бот запущен!");
            Thread.currentThread().join();
        }
    }
}
