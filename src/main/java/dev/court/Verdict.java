package dev.court;

final class Verdict {
  // A weak source needs cross-examination. Authentic documents never count as a forgery.
  static boolean[] votes(
      boolean lawyer, boolean lie, boolean fake, boolean weak, boolean asked, boolean nap) {
    return new boolean[] {
      lawyer || fake || lie && asked,
      lawyer || lie || fake || weak,
      lawyer || lie && asked || fake || weak && asked,
      !nap && (lawyer || lie || fake || weak)
    };
  }

  static int adjust(int base, int severity, int judge, int repeat, boolean admit) {
    int percent = (severity == 0 ? 100 : severity);
    int factor =
        100
            + Math.min(5, repeat) * 20
            + (judge == 0 && repeat > 0 ? 25 : judge == 1 && admit ? -25 : 0);
    return Math.max(1, (base * percent * factor + 9999) / 10000);
  }

  static int stars(int previous) {
    return Math.min(5, previous + 1);
  }

  static int severity(int crime) {
    return switch (crime) {
      case 0, 2 -> 2;
      case 10, 13 -> 3;
      case 12 -> 4;
      case 14 -> 2;
      default -> 1;
    };
  }

  static int seconds(int stars, boolean confessed) {
    return (5 + 5 * stars) * (confessed ? 1 : 2);
  }

  static int fine(int stars, boolean confessed) {
    return confessed ? stars : stars * 2;
  }

  static int penalty(int stars, boolean confessed, boolean canPay, boolean hasEvidence) {
    if (stars >= 4) return 3;
    if (stars == 3 && !confessed && hasEvidence) return 2;
    return canPay ? 0 : 1;
  }
}
