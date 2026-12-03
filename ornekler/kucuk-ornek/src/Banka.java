import java.util.ArrayList;
import java.util.List;

// Beklenen: WMC = 1 + 1 + 2 + 3 + 2 + 1 + 2(lambda) = 12
public class Banka {
    private List<Hesap> hesaplar = new ArrayList<>();

    public Banka() { }                                   // CC = 1

    public Hesap hesapAc(String sahip) {                 // CC = 1
        Hesap h = new Hesap(sahip);
        hesaplar.add(h);
        return h;
    }

    public double toplamBakiye() {                       // CC = 1 + 1(for) = 2
        double toplam = 0;
        for (Hesap h : hesaplar) {
            toplam += h.getBakiye();
        }
        return toplam;
    }

    public Hesap bul(String sahip) {                     // CC = 1 + 1(for) + 1(if) = 3
        for (Hesap h : hesaplar) {
            if (h.getSahip().equals(sahip)) {
                return h;
            }
        }
        return null;
    }

    public boolean transfer(Hesap a, Hesap b, double m) { // CC = 1 + 1(catch) = 2
        try {
            a.cek(m);
            b.yatir(m);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    public long zenginSayisi() {                         // CC = 1
        return hesaplar.stream()
                .filter(h -> h.getBakiye() > 1000)       // lambda govdesi: CC = 1 + 1 = 2
                .count();
    }
}
