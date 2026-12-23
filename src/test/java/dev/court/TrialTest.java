package dev.court;

public class TrialTest {
  static void check(boolean ok) {
    if (!ok) throw new AssertionError();
  }

  public static void main(String[] args) {
    check(Verdict.severity(12) == 4);
    check(Verdict.severity(13) > Verdict.severity(11));
    for (int base = 1; base <= 60; base++)
      for (int severity : new int[] {50, 100, 200})
        for (int judge = 0; judge < 3; judge++)
          for (int repeat = 0; repeat < 5; repeat++) {
            int n = Verdict.adjust(base, severity, judge, repeat, false);
            check(n >= 1);
            check(n <= Verdict.adjust(base, severity, judge, repeat + 1, false));
            check(n >= Verdict.adjust(base, severity, judge, repeat, true));
          }
    for (int mask = 0; mask < 64; mask++) {
      boolean lawyer = (mask & 1) > 0, lie = (mask & 2) > 0, fake = (mask & 4) > 0;
      boolean weak = (mask & 8) > 0, asked = (mask & 16) > 0, nap = (mask & 32) > 0;
      boolean[] votes = Verdict.votes(lawyer, lie, fake, weak, asked, nap);
      int yes = 0;
      for (boolean v : votes) if (v) yes++;
      if (nap) check(!votes[3]);
      if (lawyer || lie && asked || fake || weak && asked) check(yes >= 2);
      if (!lawyer && !lie && !fake && !weak) check(yes == 0);
    }
    for (int s = 1; s <= 5; s++) {
      check(Verdict.stars(s) <= 5);
      check(Verdict.seconds(s, false) <= 60);
      check(Verdict.seconds(s, false) == 2 * Verdict.seconds(s, true));
      check(Verdict.fine(s, true) == s);
      for (boolean admit : new boolean[] {false, true})
        for (boolean cash : new boolean[] {false, true})
          for (boolean item : new boolean[] {false, true}) {
            int kind = Verdict.penalty(s, admit, cash, item);
            check((kind == 3) == (s >= 4));
            check(kind != 0 || cash);
            check(kind != 2 || item && !admit);
          }
    }
  }
}
