import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

public class Money {

    public static final double MAX_AMOUNT = 1_000_000_000;

    /** Rounds to 2 decimals, which also removes tiny errors such as 0.1 + 0.2 = 0.30000000000000004. */
    public static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    /** part as a percentage of whole, to 1 decimal. */
    public static double percent(double part, double whole) {
        return whole == 0 ? 0 : Math.round(part / whole * 1000.0) / 10.0;
    }

    /** For messages, such as NT$ 1,250.5 */
    public static String text(double amount) {
        return "NT$ " + new DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(Locale.US)).format(amount);
    }

    /** For messages, such as 85% or 81.8% */
    public static String percentText(double percent) {
        return new DecimalFormat("0.#", DecimalFormatSymbols.getInstance(Locale.US)).format(percent) + "%";
    }

    /** Returns an error message, or null if the amount is valid. */
    public static String validate(String label, double amount) {
        if (!Double.isFinite(amount) || round(amount) <= 0) return label + " must be greater than 0.";
        if (amount > MAX_AMOUNT) return label + " is too large.";
        return null;
    }
}
