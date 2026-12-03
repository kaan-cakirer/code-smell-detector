// Beklenen: WMC = 1(varsayilan kurucu) + 4 + 8 + 2 = 15
public class Rapor {

    public String seviye(Hesap h) {                      // CC = 1 + 3(if/else if) = 4
        double b = h.getBakiye();
        if (b < 0) {
            return "EKSI";
        } else if (b < 1000) {
            return "DUSUK";
        } else if (b < 10000) {
            return "ORTA";
        } else {
            return "YUKSEK";
        }
    }

    public String gunAdi(int g) {                        // CC = 1 + 7(case) = 8
        switch (g) {
            case 1: return "Pazartesi";
            case 2: return "Sali";
            case 3: return "Carsamba";
            case 4: return "Persembe";
            case 5: return "Cuma";
            case 6: return "Cumartesi";
            case 7: return "Pazar";
            default: return "?";
        }
    }

    public String ozet(Banka banka) {                    // CC = 1 + 1(?:) = 2
        return banka.toplamBakiye() > 0 ? "POZITIF" : "SIFIR";
    }
}
