import java.util.ArrayList;
import java.util.List;

// Beklenen: WMC = 1 + 2 + 3 + 1 + 1 = 8
public class Hesap {
    private String sahip;
    private double bakiye;
    private List<Islem> hareketler = new ArrayList<>();

    public Hesap(String sahip) {                  // CC = 1
        this.sahip = sahip;
    }

    public void yatir(double miktar) {            // CC = 1 + 1(if) = 2
        if (miktar <= 0) {
            throw new IllegalArgumentException("Gecersiz miktar");
        }
        bakiye += miktar;
        hareketler.add(new Islem("YATIR", miktar));
    }

    public void cek(double miktar) {              // CC = 1 + 1(if) + 1(||) = 3
        if (miktar <= 0 || miktar > bakiye) {
            throw new IllegalArgumentException("Yetersiz bakiye");
        }
        bakiye -= miktar;
        hareketler.add(new Islem("CEK", miktar));
    }

    public double getBakiye() { return bakiye; }  // CC = 1
    public String getSahip() { return sahip; }    // CC = 1
}
