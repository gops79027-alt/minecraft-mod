package dev.court;

public class TrialTest {
  static void check(boolean ok) {
    if (!ok) throw new AssertionError();
  }

  public static void main(String[] args) {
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
