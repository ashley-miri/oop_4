import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class UserDB {

    private final Path filePath;
    private final ObjectMapper mapper = new ObjectMapper();
    private final Map<Long, String> users = new ConcurrentHashMap<>();

    public UserDB(String filePath) {
        this.filePath = Path.of(filePath);
        loadFromFile();
    }

    public Optional<String> findGroupByChatId(long chatId) {
        return Optional.ofNullable(users.get(chatId));
    }

    public synchronized void saveGroup(long chatId, String groupNumber) {
        users.put(chatId, groupNumber);
        saveToFile();
    }

    private void loadFromFile() {
        if (!Files.exists(filePath)) {
            return;
        }
        try {
            Map<Long, String> loaded = mapper.readValue(
                filePath.toFile(),
                new TypeReference<>() {}
            );
            users.putAll(loaded);
        } catch (IOException e) {
            throw new RuntimeException("Не удалось прочитать " + filePath, e);
        }
    }

    private void saveToFile() {
        try {
            mapper
                .writerWithDefaultPrettyPrinter()
                .writeValue(filePath.toFile(), users);
        } catch (IOException e) {
            throw new RuntimeException("Не удалось сохранить " + filePath, e);
        }
    }
}
