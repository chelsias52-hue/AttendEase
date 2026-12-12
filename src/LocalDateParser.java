import java.time.LocalDate;
import java.time.format.DateTimeParseException;

public final class LocalDateParser {
    private LocalDateParser() { }

    public static LocalDate requireNotFuture(String value) {
        try {
            LocalDate date = LocalDate.parse(value);
            if (date.isAfter(LocalDate.now())) {
                throw new IllegalArgumentException("Future dates are not allowed.");
            }
            return date;
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("Date must use YYYY-MM-DD format.", ex);
        }
    }
}
