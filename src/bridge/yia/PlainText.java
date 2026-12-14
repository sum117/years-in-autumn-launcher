package yia;

public final class PlainText {
    private PlainText() {}

    public static String format(String value, Object[] args) {
        if (args != null && args.length == 0 && value.indexOf('%') < 0) return value;
        return value.formatted(args);
    }
}
