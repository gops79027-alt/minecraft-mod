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

  static int stars(int previous) {
    return Math.min(5, previous + 1);
  }

  static int severity(int crime) {
    return switch (crime) {
      case 0, 2 -> 2;
      case 10 -> 3;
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
