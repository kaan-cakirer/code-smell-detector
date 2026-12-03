// Her metot, kaynak koddaki CC ile bytecode CC'sinin AYRILDIGI bir Java yapisini izole eder.
public class Tuzaklar {
    enum Renk { KIRMIZI, YESIL, MAVI }

    // Kaynak CC = 1 + 3 case = 4
    int stringSwitch(String s) {
        switch (s) {
            case "a": return 1;
            case "b": return 2;
            case "c": return 3;
            default:  return 0;
        }
    }

    // Kaynak CC = 1 + 3 case = 4
    int intSwitch(int s) {
        switch (s) {
            case 1: return 1;
            case 2: return 2;
            case 3: return 3;
            default: return 0;
        }
    }

    // Kaynak CC = 1 + 3 case = 4
    int enumSwitch(Renk r) {
        switch (r) {
            case KIRMIZI: return 1;
            case YESIL:   return 2;
            case MAVI:    return 3;
            default:      return 0;
        }
    }

    // Kaynak CC = 1 + 1(if) = 2   (finally karar degil)
    int tryFinally(int x) {
        try {
            if (x > 0) return 1;
            return 0;
        } finally {
            if (x == 42) System.out.println("x");   // kaynakta +1 -> toplam 3
        }
    }

    // Kaynak CC = 1 (assert cogu aracta sayilmaz)
    void assertOrnek(int x) {
        assert x > 0;
    }

    // Kaynak CC = 1 (dallanma yok, ama karsilastirma bir boolean'a ataniyor)
    boolean booleanAtama(int a, int b) {
        return a > b;
    }
}
