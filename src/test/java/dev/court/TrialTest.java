package dev.court;

public class TrialTest {
    static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    public static void main(String[] args) {
        for (int i=0;i<6;i++) for (int j=0;j<6;j++) {
            check(Verdict.acquitted(i,j,"object",false)==(i!=j));
            check(!Verdict.acquitted(i,j,"admit",false));
            check(!Verdict.acquitted(i,j,"lawyer",true));
            check(Verdict.acquitted(i,j,"lawyer",false));
        }
        for(int s=1;s<=5;s++){
            check(Verdict.stars(s)<=5);
            check(Verdict.seconds(s,false)<=60);
            check(Verdict.seconds(s,false)==2*Verdict.seconds(s,true));
            check(Verdict.fine(s,true)==s);
        }
    }
}
