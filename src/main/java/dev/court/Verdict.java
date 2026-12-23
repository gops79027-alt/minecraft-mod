package dev.court;

final class Verdict {
  static boolean[] votes(
      boolean lawyer, boolean lie, boolean fake, boolean weak, boolean asked, boolean nap) {
    return new boolean[] {
      lawyer || fake || lie && asked,
      lawyer || lie || fake || weak,
      lawyer || lie || fake || weak && asked,
      !nap && (lawyer || lie || fake || weak)
    };
  }

  static int stars(int previous) {
    return Math.min(5, previous + 1);
  }

  static int seconds(int stars, boolean confessed) {
    return (5 + 5 * stars) * (confessed ? 1 : 2);
  }

  static int fine(int stars, boolean confessed) {
    return confessed ? stars : stars * 2;
  }
}
