import javax.swing.*;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.nio.file.Paths;
import java.util.*;
import java.util.concurrent.ExecutionException;

/**
 * Secilen koku adayi icin dil modelinin aciklamasini gosteren pencere.
 * "Modele giden veri" sekmesi, modele tam olarak neyin gonderildigini gosterir.
 */
class AciklamaPenceresi extends JDialog {

    /** Ayni model ve ayni veri icin yeniden istek gondermemek uzere oturum boyunca saklanan cevaplar. */
    private static final Map<String, LlmAciklayici.Aciklama> ONBELLEK = new HashMap<>();

    private final String baglam;
    private final JTextArea aciklama = metinAlani(new Font(Font.SANS_SERIF, Font.PLAIN, 14));
    private final JLabel durum = new JLabel(" ");
    private final JProgressBar ilerleme = new JProgressBar();
    private final JButton yenile = new JButton("Yeniden dene");
    private final JButton kopyala = new JButton("Kopyala");
    private SwingWorker<LlmAciklayici.Aciklama, Void> isci;

    AciklamaPenceresi(Frame sahip, MetricsAnalyzer.ClassMetric c, MetricsAnalyzer.MethodMetric m, int fanoutProj) {
        super(sahip, "LLM açıklaması", false);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        baglam = LlmAciklayici.baglam(c, m, fanoutProj);

        JLabel baslik = new JLabel(c.name.substring(c.name.lastIndexOf('.') + 1) + "." + m.name);
        baslik.setFont(baslik.getFont().deriveFont(Font.BOLD, 16f));
        JLabel kural = new JLabel(MetotTabloModeli.kokular(m) + "   |   CC " + m.cc + "   PARAM " + m.params + "   INSN " + m.insns);
        JPanel ust = new JPanel(new GridLayout(2, 1, 0, 4));
        ust.add(baslik);
        ust.add(kural);

        JTextArea veri = metinAlani(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        veri.setText(baglam);
        veri.setCaretPosition(0);
        JTabbedPane sekmeler = new JTabbedPane();
        sekmeler.addTab("Açıklama", new JScrollPane(aciklama));
        sekmeler.addTab("Modele giden veri", new JScrollPane(veri));

        JButton kapat = new JButton("Kapat");
        kapat.addActionListener(e -> dispose());
        yenile.addActionListener(e -> iste(false));
        kopyala.addActionListener(e -> Toolkit.getDefaultToolkit().getSystemClipboard()
                .setContents(new StringSelection(aciklama.getText()), null));
        JPanel dugmeler = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        ilerleme.setIndeterminate(true);
        ilerleme.setPreferredSize(new Dimension(90, ilerleme.getPreferredSize().height));
        dugmeler.add(ilerleme);
        dugmeler.add(yenile);
        dugmeler.add(kopyala);
        dugmeler.add(kapat);
        JPanel alt = new JPanel(new BorderLayout(8, 6));
        alt.add(durum, BorderLayout.NORTH);
        alt.add(dugmeler, BorderLayout.CENTER);

        JPanel icerik = new JPanel(new BorderLayout(0, 10));
        icerik.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
        icerik.add(ust, BorderLayout.NORTH);
        icerik.add(sekmeler, BorderLayout.CENTER);
        icerik.add(alt, BorderLayout.SOUTH);
        setContentPane(icerik);
        setSize(700, 540);
        setLocationRelativeTo(sahip);
        iste(true);
    }

    private static JTextArea metinAlani(Font yazi) {
        JTextArea t = new JTextArea();
        t.setEditable(false);
        t.setLineWrap(true);
        t.setWrapStyleWord(true);
        t.setFont(yazi);
        t.setMargin(new Insets(10, 12, 10, 12));
        return t;
    }

    /** Istegi arka planda gonderir; .env her istekte yeniden okunur, anahtar degisince programi kapatmak gerekmez. */
    private void iste(boolean onbellektenOlabilir) {
        LlmAyarlari ayar;
        try {
            ayar = LlmAyarlari.oku(Paths.get(".env"));
        } catch (Exception ex) {
            hataGoster(".env dosyası okunamadı. Dosyanın UTF-8 düz metin olduğundan emin olun.");
            return;
        }
        String anahtar = ayar.adres + "\n" + ayar.model + "\n" + baglam;
        if (onbellektenOlabilir && ONBELLEK.containsKey(anahtar)) {
            sonucGoster(ONBELLEK.get(anahtar), "önceki cevap");
            return;
        }
        mesgul(true);
        aciklama.setText("Model yanıt hazırlıyor...\nCevap gecikirse sıradaki model denenir.");
        durum.setText("Denenecek modeller: " + String.join(", ", ayar.modeller()));
        long bas = System.nanoTime();
        isci = new SwingWorker<LlmAciklayici.Aciklama, Void>() {
            @Override protected LlmAciklayici.Aciklama doInBackground() throws Exception { return new LlmAciklayici(ayar).acikla(baglam); }

            @Override protected void done() {
                if (isCancelled()) return;
                try {
                    LlmAciklayici.Aciklama sonuc = get();
                    ONBELLEK.put(anahtar, sonuc);
                    sonucGoster(sonuc, String.format(Locale.ROOT, "%.1f sn", (System.nanoTime() - bas) / 1e9));
                } catch (InterruptedException | ExecutionException ex) {
                    Throwable neden = ex.getCause() != null ? ex.getCause() : ex;
                    hataGoster(neden instanceof LlmAciklayici.LlmHatasi ? neden.getMessage() : "Beklenmeyen hata: " + neden);
                }
            }
        };
        isci.execute();
    }

    private void sonucGoster(LlmAciklayici.Aciklama sonuc, String sure) {
        aciklama.setText(sonuc.metin);
        aciklama.setCaretPosition(0);
        durum.setText("Model: " + sonuc.model + "  |  " + sure + "  |  Kokuyu kural buldu, metni yapay zeka yazdı.");
        yenile.setText("Yeniden üret");
        mesgul(false);
    }

    private void hataGoster(String mesaj) {
        aciklama.setText(mesaj);
        aciklama.setCaretPosition(0);
        durum.setText("Açıklama alınamadı.");
        yenile.setText("Yeniden dene");
        mesgul(false);
        kopyala.setEnabled(false);
    }

    private void mesgul(boolean evet) {
        ilerleme.setVisible(evet);
        yenile.setEnabled(!evet);
        kopyala.setEnabled(!evet);
    }

    @Override public void dispose() {
        if (isci != null) isci.cancel(true);
        super.dispose();
    }
}
