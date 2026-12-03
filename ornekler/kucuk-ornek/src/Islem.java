// Beklenen: WMC = 4 (her metot CC=1, hic karar yok)
public class Islem {
    private String tur;
    private double miktar;

    public Islem(String tur, double miktar) {   // CC = 1
        this.tur = tur;
        this.miktar = miktar;
    }
    public String getTur() { return tur; }        // CC = 1
    public double getMiktar() { return miktar; }  // CC = 1
    public String toString() {                    // CC = 1
        return tur + ":" + miktar;
    }
}
