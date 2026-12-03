public class Ornek {
    private int sayi;
    private String ad;

    public Ornek(int sayi, String ad) {
        this.sayi = sayi;
        this.ad = ad;
    }

    public int topla(int a, int b) {
        return a + b;
    }

    public void yazdir() {
        System.out.println(ad + ": " + sayi);
    }

    private String birlestir(String x, String y, String z) {
        return x + y + z;
    }
}
