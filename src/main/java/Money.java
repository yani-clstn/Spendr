public class Money {

    public static final double MAX_AMOUNT = 1_000_000_000;

    /** Rounds to 2 decimals, which also removes tiny errors such as 0.1 + 0.2 = 0.30000000000000004. */
    public static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    /** Returns an error message, or null if the amount is valid. */
    public static String validate(String label, double amount) {
        if (!Double.isFinite(amount) || round(amount) <= 0) return label + " must be greater than 0.";
        if (amount > MAX_AMOUNT) return label + " is too large.";
        return null;
    }
}
