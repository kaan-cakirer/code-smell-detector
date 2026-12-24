import javax.swing.table.AbstractTableModel;
import java.util.*;

/**
 * Arayuzdeki "Siniflar" sekmesinin tablosu: her satir bir sinif.
 * Degerler MetricsAnalyzer'in hesapladigi ClassMetric nesnelerinden okunur, burada yeniden hesaplanmaz.
 */
class SinifTabloModeli extends AbstractTableModel {

    static final String[] SUTUNLAR = {"Sınıf", "NOM", "WMC", "MAXCC", "FANOUT", "FANOUT_PROJ", "Koku adayı"};

    private List<MetricsAnalyzer.ClassMetric> siniflar = new ArrayList<>();
    private int[] fanoutProj = new int[0];

    /** Yeni analiz sonucunu tabloya yukler. FANOUT_PROJ, komut satiri araciyla ayni sekilde hesaplanir. */
    void yukle(Collection<MetricsAnalyzer.ClassMetric> yeni) {
        siniflar = new ArrayList<>(yeni);
        Set<String> proje = new HashSet<>();
        for (MetricsAnalyzer.ClassMetric c : siniflar) proje.add(c.name);
        fanoutProj = new int[siniflar.size()];
        for (int i = 0; i < siniflar.size(); i++)
            fanoutProj[i] = (int) siniflar.get(i).deps.stream().filter(proje::contains).count();
        fireTableDataChanged();
    }

    MetricsAnalyzer.ClassMetric sinif(int satir) { return siniflar.get(satir); }

    int fanoutProj(MetricsAnalyzer.ClassMetric c) { return fanoutProj[siniflar.indexOf(c)]; }

    List<MetricsAnalyzer.ClassMetric> tumSiniflar() { return siniflar; }

    /** Sinifta en az bir kurali tetikleyen metot sayisi (esikler degisince yeniden hesaplanir). */
    static int kokuAdayiSayisi(MetricsAnalyzer.ClassMetric c) {
        int n = 0;
        for (MetricsAnalyzer.MethodMetric m : c.methods) if (MetotTabloModeli.kokuluMu(m)) n++;
        return n;
    }

    @Override public int getRowCount() { return siniflar.size(); }
    @Override public int getColumnCount() { return SUTUNLAR.length; }
    @Override public String getColumnName(int sutun) { return SUTUNLAR[sutun]; }
    @Override public Class<?> getColumnClass(int sutun) { return sutun == 0 ? String.class : Integer.class; }

    @Override
    public Object getValueAt(int satir, int sutun) {
        MetricsAnalyzer.ClassMetric c = siniflar.get(satir);
        switch (sutun) {
            case 0: return c.name;
            case 1: return c.methods.size();
            case 2: return c.wmc();
            case 3: return c.maxCc();
            case 4: return c.deps.size();
            case 5: return fanoutProj[satir];
            default: return kokuAdayiSayisi(c);
        }
    }
}
