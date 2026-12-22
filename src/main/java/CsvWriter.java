import java.math.BigDecimal;
import java.util.List;

/** Writes the expense history for Excel. */
public class CsvWriter {

    // Excel needs this marker to read Chinese text correctly
    private static final String UTF8_MARKER = "\uFEFF";

    public static String write(List<FinanceStore.Expense> expenses) {
        StringBuilder csv = new StringBuilder(UTF8_MARKER);
        csv.append("Date,Time,Category,Description,Amount (NTD)\r\n");
        for (FinanceStore.Expense e : expenses) {
            csv.append(String.join(",",
                    text(e.expenseDate()), text(e.expenseTime()), text(e.category()), text(e.description()),
                    BigDecimal.valueOf(e.amount()).toPlainString()));
            csv.append("\r\n");
        }
        return csv.toString();
    }

    static String text(String value) {
        if (value == null) return "";
        // Excel runs text that starts like this as a formula, so an apostrophe turns it back into text
        if (value.matches("(?s)^[=+\\-@\\t\\r].*")) value = "'" + value;
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }
}
