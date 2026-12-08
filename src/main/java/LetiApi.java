import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class LetiApi {

    private static final String BASE_URL = "https://digital.etu.ru/api/mobile";
    private static final Duration CACHE_TTL = Duration.ofMinutes(30);

    private final HttpClient httpClient;
    private final ObjectMapper mapper;
    private final Map<String, CachedSchedule> scheduleCache =
        new ConcurrentHashMap<>();
    private final Map<String, CachedExams> examCache =
        new ConcurrentHashMap<>();

    public LetiApi() {
        this.httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();
        this.mapper = new ObjectMapper();
    }

    public Map<Integer, List<Lesson>> getGroupSchedule(String groupNumber) {
        CachedSchedule cached = scheduleCache.get(groupNumber);
        if (cached != null && !cached.isExpired()) {
            return cached.days();
        }

        String encodedGroup = URLEncoder.encode(
            groupNumber,
            StandardCharsets.UTF_8
        );
        JsonNode root = fetchJson(
            BASE_URL + "/schedule?groupNumber=" + encodedGroup
        );

        JsonNode groupNode = root.get(groupNumber);
        if (groupNode == null || !groupNode.has("days")) {
            return Map.of();
        }

        Map<Integer, List<Lesson>> result = new HashMap<>();
        JsonNode daysNode = groupNode.get("days");
        var fields = daysNode.fields();
        while (fields.hasNext()) {
            var entry = fields.next();
            int dayIndex = Integer.parseInt(entry.getKey());
            List<Lesson> lessons = new ArrayList<>();
            try {
                for (JsonNode lessonNode : entry.getValue().path("lessons")) {
                    lessons.add(mapper.treeToValue(lessonNode, Lesson.class));
                }
            } catch (JsonProcessingException e) {
                throw new RuntimeException("Ошибка парсинга пары из JSON", e);
            }
            result.put(dayIndex, lessons);
        }

        scheduleCache.put(
            groupNumber,
            new CachedSchedule(result, Instant.now())
        );
        return result;
    }

    public boolean groupExists(String groupNumber) {
        return !getGroupSchedule(groupNumber).isEmpty();
    }

    public String getWeekParity(LocalDate date) {
        try {
            JsonNode semester = fetchJson(
                BASE_URL + "/semester?season=current"
            );
            String startStr = semester.path("startDate").asText(null);
            if (startStr != null && !startStr.isBlank()) {
                LocalDate startDate = LocalDate.parse(
                    startStr.substring(0, 10)
                );
                long weeks = ChronoUnit.WEEKS.between(startDate, date);
                return Math.abs(weeks) % 2 == 0 ? "1" : "2";
            }
        } catch (Exception ignored) {}
        int isoWeek = date.get(
            java.time.temporal.IsoFields.WEEK_OF_WEEK_BASED_YEAR
        );
        return isoWeek % 2 == 1 ? "1" : "2";
    }

    private JsonNode fetchJson(String url) {
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(url))
            .timeout(Duration.ofSeconds(10))
            .GET()
            .build();
        try {
            HttpResponse<String> response = httpClient.send(
                request,
                HttpResponse.BodyHandlers.ofString()
            );
            if (response.statusCode() != 200) {
                throw new RuntimeException(
                    "API ЛЭТИ вернул код " + response.statusCode()
                );
            }
            return mapper.readTree(response.body());
        } catch (IOException | InterruptedException e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            throw new RuntimeException("Ошибка запроса к API ЛЭТИ", e);
        }
    }

    private record CachedSchedule(
        Map<Integer, List<Lesson>> days,
        Instant loadedAt
    ) {
        boolean isExpired() {
            return (
                Duration.between(loadedAt, Instant.now()).compareTo(CACHE_TTL) >
                0
            );
        }
    }

    public List<Exam> getExams(String groupNumber) {
        CachedExams cached = examCache.get(groupNumber);
        if (cached != null && !cached.isExpired()) {
            return cached.exams();
        }

        String encodedGroup = URLEncoder.encode(
            groupNumber,
            StandardCharsets.UTF_8
        );
        JsonNode root = fetchJson(
            BASE_URL + "/exam?groupNumber=" + encodedGroup
        );

        JsonNode groupNode = root.get(groupNumber);
        if (groupNode == null || !groupNode.isArray()) {
            return List.of();
        }

        List<Exam> exams = new ArrayList<>();
        try {
            for (JsonNode examNode : groupNode) {
                exams.add(mapper.treeToValue(examNode, Exam.class));
            }
        } catch (JsonProcessingException e) {
            throw new RuntimeException("Ошибка парсинга экзамена из JSON", e);
        }

        examCache.put(groupNumber, new CachedExams(exams, Instant.now()));
        return exams;
    }

    private record CachedExams(List<Exam> exams, Instant loadedAt) {
        boolean isExpired() {
            return (
                Duration.between(loadedAt, Instant.now()).compareTo(CACHE_TTL) >
                0
            );
        }
    }
}
