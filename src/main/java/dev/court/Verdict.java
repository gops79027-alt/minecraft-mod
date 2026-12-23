package dev.court;

final class Verdict {
    static int stars(int previous) { return Math.min(5, previous + 1); }
    static int seconds(int stars, boolean confessed) { return (5 + 5 * stars) * (confessed ? 1 : 2); }
    static int fine(int stars, boolean confessed) { return confessed ? stars : stars * 2; }
    static boolean acquitted(int witness, int crime, String plea, boolean fraud) {
        return switch (plea) {
            case "lawyer" -> !fraud;
            case "object" -> witness != crime;
            default -> false;
        };
    }
}
