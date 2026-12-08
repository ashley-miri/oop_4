import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class BotService {

    private static final DateTimeFormatter DATE_FMT =
        DateTimeFormatter.ofPattern(
            "EEEE, d MMMM",
            Locale.forLanguageTag("ru")
        );

    private final LetiApi apiClient;

    public BotService(LetiApi apiClient) {
        this.apiClient = apiClient;
    }

    public String getFormattedSchedule(String groupNumber, LocalDate date) {
        Map<Integer, List<Lesson>> schedule = apiClient.getGroupSchedule(
            groupNumber
        );
        if (schedule.isEmpty()) {
            return (
                "Не удалось найти расписание для группы <b>" +
                escapeHtml(groupNumber) +
                "</b>."
            );
        }

        int dayIndex = date.getDayOfWeek().getValue() - 1;
        String weekParity = apiClient.getWeekParity(date);
        String weekLabel = "1".equals(weekParity)
            ? "нечётная (1)"
            : "чётная (2)";

        List<Lesson> dayLessons = schedule
            .getOrDefault(dayIndex, List.of())
            .stream()
            .filter(
                l ->
                    l.getWeek() == null ||
                    l.getWeek().isBlank() ||
                    l.getWeek().equals(weekParity)
            )
            .sorted(
                Comparator.comparing(
                    Lesson::getStartTime,
                    Comparator.nullsLast(String::compareTo)
                )
            )
            .toList();

        String header =
            "<b>" +
            capitalize(date.format(DATE_FMT)) +
            "</b>\n" +
            "Группа: <b>" +
            escapeHtml(groupNumber) +
            "</b> · Неделя: " +
            weekLabel +
            "\n\n";

        if (dayLessons.isEmpty()) {
            return header + "Пар нет)))))";
        }

        StringBuilder sb = new StringBuilder(header);
        for (Lesson lesson : dayLessons) {
            sb.append("<b>")
                .append(escapeHtml(lesson.getStartTime()))
                .append("–")
                .append(escapeHtml(lesson.getEndTime()))
                .append("</b>");

            if (
                lesson.getSubjectType() != null &&
                !lesson.getSubjectType().isBlank()
            ) {
                sb.append(" [")
                    .append(escapeHtml(lesson.getSubjectType()))
                    .append("]");
            }
            sb.append("\n").append(escapeHtml(lesson.getName())).append("\n");

            if (lesson.getRoom() != null && !lesson.getRoom().isBlank()) {
                sb.append("Ауд. ").append(escapeHtml(lesson.getRoom()));
            }
            if (
                lesson.getForm() != null &&
                !lesson.getForm().isBlank() &&
                !"standard".equalsIgnoreCase(lesson.getForm())
            ) {
                sb.append(" (")
                    .append(escapeHtml(lesson.getForm()))
                    .append(")");
            }
            if (lesson.getTeacher() != null && !lesson.getTeacher().isBlank()) {
                sb.append("\nПреподаватель ").append(
                    escapeHtml(lesson.getTeacher())
                );
            }
            sb.append("\n\n");
        }
        return sb.toString().trim();
    }

    public String getFormattedExams(String groupNumber) {
        List<Exam> exams = apiClient.getExams(groupNumber);
        if (exams.isEmpty()) {
            return (
                "Расписание сессии для группы <b>" +
                escapeHtml(groupNumber) +
                "</b> пока не опубликовано."
            );
        }

        List<Exam> sorted = exams
            .stream()
            .sorted(Comparator.comparingLong(Exam::getTimestamp))
            .toList();

        StringBuilder sb = new StringBuilder("<b>Экзамены группы ")
            .append(escapeHtml(groupNumber))
            .append("</b>\n\n");

        for (Exam exam : sorted) {
            sb.append("<b>").append(escapeHtml(exam.getDate())).append("</b>");
            if (exam.getStartTime() != null && !exam.getStartTime().isBlank()) {
                sb.append(" в ").append(escapeHtml(exam.getStartTime()));
            }
            sb.append("\n").append(escapeHtml(exam.getName())).append("\n");

            if (exam.getRoom() != null && !exam.getRoom().isBlank()) {
                sb.append("Ауд. ")
                    .append(escapeHtml(exam.getRoom()))
                    .append("\n");
            }
            if (exam.getTeacher() != null && !exam.getTeacher().isBlank()) {
                sb.append("Преподаватель ")
                    .append(escapeHtml(exam.getTeacher()))
                    .append("\n");
            }
            sb.append("\n");
        }
        return sb.toString().trim();
    }

    private static String capitalize(String s) {
        return s.isEmpty()
            ? s
            : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static String escapeHtml(String text) {
        if (text == null) return "";
        return text
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;");
    }
}
