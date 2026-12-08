import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.telegram.telegrambots.client.okhttp.OkHttpTelegramClient;
import org.telegram.telegrambots.longpolling.util.LongPollingSingleThreadUpdateConsumer;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardRow;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.meta.generics.TelegramClient;

public class TgBot implements LongPollingSingleThreadUpdateConsumer {

    //кнопки
    private static final ZoneId MSK_ZONE = ZoneId.of("Europe/Moscow");
    private static final String BTN_TODAY = "Сегодня";
    private static final String BTN_TOMORROW = "Завтра";
    private static final String BTN_CHANGE_GROUP = "Сменить группу";
    private static final String BTN_EXAMS = "Экзамены";

    private final TelegramClient telegramClient;
    private final UserDB userDb;
    private final LetiApi apiClient;
    private final BotService botService;
    private final Set<Long> awaitingGroup = ConcurrentHashMap.newKeySet();

    public TgBot(
        String botToken,
        UserDB userDb,
        LetiApi apiClient,
        BotService botService
    ) {
        this.telegramClient = new OkHttpTelegramClient(botToken);
        this.userDb = userDb;
        this.apiClient = apiClient;
        this.botService = botService;
    }

    @Override
    public void consume(Update update) {
        if (!update.hasMessage() || !update.getMessage().hasText()) {
            return;
        }

        long chatId = update.getMessage().getChatId();
        String text = update.getMessage().getText().trim();

        if (BTN_CHANGE_GROUP.equals(text) || "/group".equals(text)) {
            awaitingGroup.add(chatId);
            sendText(
                chatId,
                "Введи номер своей учебной группы (например, <b>2304</b>):",
                false
            );
            return;
        }

        var savedGroup = userDb.findGroupByChatId(chatId);

        if ("/start".equals(text)) {
            if (savedGroup.isPresent()) {
                awaitingGroup.remove(chatId);
                sendText(
                    chatId,
                    "Твоя группа: <b>" +
                        savedGroup.get() +
                        "</b>. Выбирай день:",
                    true
                );
            } else {
                awaitingGroup.add(chatId);
                sendText(
                    chatId,
                    "Привет! Введи номер своей учебной группы (например, <b>2304</b>):",
                    false
                );
            }
            return;
        }

        if (
            awaitingGroup.contains(chatId) ||
            userDb.findGroupByChatId(chatId).isEmpty()
        ) {
            handleGroupInput(chatId, text);
            return;
        }

        String group = userDb.findGroupByChatId(chatId).orElseThrow();
        LocalDate today = LocalDate.now(MSK_ZONE);

        try {
            switch (text) {
                case BTN_TODAY -> sendText(
                    chatId,
                    botService.getFormattedSchedule(group, today),
                    true
                );
                case BTN_TOMORROW -> sendText(
                    chatId,
                    botService.getFormattedSchedule(group, today.plusDays(1)),
                    true
                );
                case BTN_EXAMS -> sendText(
                    chatId,
                    botService.getFormattedExams(group),
                    true
                );
                default -> sendText(
                    chatId,
                    "Выбери действие на клавиатуре ниже",
                    true
                );
            }
        } catch (Exception e) {
            sendText(
                chatId,
                "Не удалось получить расписание от сервера ЛЭТИ. Попробуй позже.",
                true
            );
        }
    }

    private void handleGroupInput(long chatId, String groupInput) {
        try {
            if (!apiClient.groupExists(groupInput)) {
                sendText(
                    chatId,
                    "Группа <b>" +
                        groupInput +
                        "</b> не найдена. Проверь номер и попробуй ещё раз:",
                    false
                );
                return;
            }
            userDb.saveGroup(chatId, groupInput);
            awaitingGroup.remove(chatId);
            sendText(
                chatId,
                "Группа <b>" + groupInput + "</b> сохранена! Выбирай день:",
                true
            );
        } catch (Exception e) {
            sendText(
                chatId,
                "Ошибка при проверке группы в API ЛЭТИ. Попробуй ещё раз чуть позже.",
                false
            );
        }
    }

    private void sendText(long chatId, String text, boolean withMenu) {
        var builder = SendMessage.builder()
            .chatId(chatId)
            .text(text)
            .parseMode("HTML");

        if (withMenu) {
            builder.replyMarkup(mainMenuKeyboard());
        }

        try {
            telegramClient.execute(builder.build());
        } catch (TelegramApiException e) {
            e.printStackTrace();
        }
    }

    private ReplyKeyboardMarkup mainMenuKeyboard() {
        KeyboardRow row1 = new KeyboardRow();
        row1.add(BTN_TODAY);
        row1.add(BTN_TOMORROW);

        KeyboardRow row2 = new KeyboardRow();
        row2.add(BTN_EXAMS);
        row2.add(BTN_CHANGE_GROUP);

        return ReplyKeyboardMarkup.builder()
            .keyboard(List.of(row1, row2))
            .resizeKeyboard(true)
            .build();
    }
}
