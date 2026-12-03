import org.objectweb.asm.*;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import java.util.stream.*;

/**
 * Bytecode (.class) uzerinden sinif metriklerini olcer:
 *   CC     : Metot bazinda McCabe Cyclomatic Complexity
 *            CC = 1 + kosullu dallanma (IF*, IFNULL, ...) + switch case sayisi + catch blogu sayisi
 *   WMC    : Weighted Methods per Class = sinifin metotlarinin CC toplami
 *   FANOUT : Sinifin bagimli oldugu (cagirdigi / alanina eristigi / olusturdugu /
 *            tip olarak kullandigi) farkli DIS sinif sayisi
 *            FANOUT_PROJ: bunlarin sadece analiz edilen projeye ait olanlari
 *   PARAM  : Metodun parametre sayisi (metot tanimlayicisindan, ornegin "(IILjava/lang/String;)V" -> 3)
 *            -> PARAM >= esik ise "Long Parameter List" adayi
 *   INSN   : Metodun bytecode talimati sayisi (javap -c ciktisindaki satirlar; etiket/satir no sayilmaz)
 *            -> INSN >= esik ise "Long Method" INCELEME adayi (derleyici ek kod uretebildigi icin kesin degil)
 *
 * Kullanim:
 *   java -cp lib/asm-9.7.jar:out MetricsAnalyzer <klasor | .jar | .class> [-v] [-csv cikti.csv]
 *                                             [-html rapor.html] [-lpl N] [-lm N]
 *   -v      : her metodun CC / PARAM / INSN degerini de yazdir
 *   -html   : sonuclari tarayicida acilan bicimli bir rapor olarak kaydet (HtmlRapor)
 *   -lpl N  : Long Parameter List esigi (varsayilan 5 -> 5 ve uzeri parametre)
 *   -lm N   : Long Method esigi, bytecode talimati (varsayilan 150)
 */
public class MetricsAnalyzer {

    static int CC_ESIK = 10;         // McCabe'nin onerdigi sinir: CC > 10 -> karmasik metot (arayuzden degistirilebilir)
    static int lplEsik = 5;          // PARAM >= 5 -> Long Parameter List adayi
    static int lmEsik = 150;         // INSN >= 150 -> Long Method adayi

    static class MethodMetric {
        String name; String desc; int cc = 1; boolean synthetic;
        int params;   // parametre sayisi
        int insns;    // bytecode talimati sayisi
        MethodMetric(String n, String d) { name = n; desc = d; params = Type.getArgumentTypes(d).length; }
        boolean lpl() { return params >= lplEsik; }
        boolean lm()  { return insns >= lmEsik; }
        boolean ccYuksek() { return cc > CC_ESIK; }
    }

    static class ClassMetric {
        String name;
        List<MethodMetric> methods = new ArrayList<>();
        Set<String> deps = new TreeSet<>();
        int wmc() { return methods.stream().mapToInt(m -> m.cc).sum(); }
        int maxCc() { return methods.stream().mapToInt(m -> m.cc).max().orElse(0); }
    }

    static final Map<String, ClassMetric> RESULTS = new TreeMap<>();
    static int hataliDosya = 0;
    static final List<String> HATALAR = new ArrayList<>();

    public static void main(String[] args) throws IOException {
        if (args.length == 0) {
            System.err.println("Kullanim: MetricsAnalyzer <klasor|jar|class> [-v] [-csv dosya.csv] [-html rapor.html] [-lpl N] [-lm N]");
            System.exit(1);
        }
        boolean verbose = Arrays.asList(args).contains("-v");
        String csv = null, html = null;
        for (int i = 0; i < args.length - 1; i++) {
            if (args[i].equals("-csv")) csv = args[i + 1];
            if (args[i].equals("-html")) html = args[i + 1];
            if (args[i].equals("-lpl")) lplEsik = Integer.parseInt(args[i + 1]);
            if (args[i].equals("-lm"))  lmEsik  = Integer.parseInt(args[i + 1]);
        }

        long sure = analizEt(Paths.get(args[0]));

        // FANOUT_PROJ icin: analiz edilen siniflar kumesi
        Set<String> proje = RESULTS.keySet();

        System.out.printf("%-60s %5s %5s %6s %7s %11s%n", "SINIF", "NOM", "WMC", "MAXCC", "FANOUT", "FANOUT_PROJ");
        System.out.println("-".repeat(100));
        for (ClassMetric c : RESULTS.values()) {
            long fp = c.deps.stream().filter(proje::contains).count();
            System.out.printf("%-60s %5d %5d %6d %7d %11d%n", shorten(c.name, 60),
                    c.methods.size(), c.wmc(), c.maxCc(), c.deps.size(), fp);
            if (verbose) {
                for (MethodMetric m : c.methods)
                    System.out.printf("      CC=%-3d PARAM=%-2d INSN=%-4d %s%s%s%s%n", m.cc, m.params, m.insns, m.name, m.desc,
                            m.synthetic ? "  [synthetic/lambda]" : "", etiket(m));
                System.out.println("      bagimliliklar: " + c.deps);
            }
        }
        System.out.println("-".repeat(100));
        System.out.printf("Analiz edilen sinif: %d | metot: %d | okunamayan dosya: %d | sure: %d ms%n",
                RESULTS.size(), RESULTS.values().stream().mapToInt(c -> c.methods.size()).sum(), hataliDosya, sure);
        HATALAR.stream().limit(10).forEach(h -> System.out.println("  HATA: " + h));

        kokuOzeti();

        if (csv != null) {
            try (PrintWriter w = new PrintWriter(csv)) {
                w.println("class,nom,wmc,maxcc,fanout,fanout_proj");
                for (ClassMetric c : RESULTS.values()) {
                    long fp = c.deps.stream().filter(proje::contains).count();
                    w.printf("%s,%d,%d,%d,%d,%d%n", c.name, c.methods.size(), c.wmc(), c.maxCc(), c.deps.size(), fp);
                }
            }
            try (PrintWriter w = new PrintWriter(csv.replace(".csv", "_methods.csv"))) {
                w.println("class,method,desc,cc,params,insns,synthetic,long_param_list,long_method");
                for (ClassMetric c : RESULTS.values())
                    for (MethodMetric m : c.methods)
                        w.printf("%s,%s,\"%s\",%d,%d,%d,%b,%b,%b%n", c.name, m.name, m.desc, m.cc, m.params, m.insns,
                                m.synthetic, m.lpl(), m.lm());
            }
            System.out.println("CSV yazildi: " + csv);
        }

        if (html != null) {
            List<ClassMetric> siniflar = new ArrayList<>(RESULTS.values());
            List<ClassMetric> sahipler = new ArrayList<>();
            List<MethodMetric> metotlar = new ArrayList<>();
            for (ClassMetric c : siniflar)
                for (MethodMetric m : c.methods) { sahipler.add(c); metotlar.add(m); }
            HtmlRapor.yaz(new File(html), args[0], siniflar, sahipler, metotlar, null);
            System.out.println("HTML rapor yazildi: " + html);
        }
    }

    /**
     * Verilen klasoru, .jar paketini veya tek .class dosyasini analiz eder ve sureyi (ms) dondurur.
     * Onceki analizin sonuclari silinir; sonuclar RESULTS, hataliDosya ve HATALAR icinde kalir.
     * Komut satiri (main) ve arayuz (AnalizPenceresi) ayni metodu kullanir.
     */
    static long analizEt(Path p) throws IOException {
        RESULTS.clear();
        HATALAR.clear();
        hataliDosya = 0;
        long t0 = System.currentTimeMillis();
        if (Files.isDirectory(p)) {
            try (Stream<Path> s = Files.walk(p)) {
                for (Path f : s.filter(x -> x.toString().endsWith(".class")).sorted().collect(Collectors.toList()))
                    analyze(f.toString(), Files.readAllBytes(f));
            }
        } else if (p.toString().endsWith(".jar")) {
            try (JarFile jar = new JarFile(p.toFile())) {
                for (JarEntry e : Collections.list(jar.entries())) {
                    if (!e.getName().endsWith(".class") || e.getName().contains("module-info")) continue;
                    try (InputStream in = jar.getInputStream(e)) { analyze(e.getName(), in.readAllBytes()); }
                }
            }
        } else {
            analyze(p.toString(), Files.readAllBytes(p));
        }
        return System.currentTimeMillis() - t0;
    }

    static String etiket(MethodMetric m) {
        String s = "";
        if (m.lpl()) s += "  <-- Long Parameter List adayi";
        if (m.lm())  s += "  <-- Long Method adayi (incele)";
        return s;
    }

    /** Yeni iki metrigin isaretledigi adaylari ve bunlarin kacini CC'nin zaten yakaladigini yazar. */
    static void kokuOzeti() {
        System.out.println();
        System.out.printf("KOKU ADAYLARI  (Long Parameter List: PARAM >= %d | Long Method: INSN >= %d | karmasik: CC > %d)%n",
                lplEsik, lmEsik, CC_ESIK);
        System.out.println("-".repeat(100));
        int lpl = 0, lplKacan = 0, lm = 0, lmKacan = 0;
        for (ClassMetric c : RESULTS.values())
            for (MethodMetric m : c.methods) {
                if (m.lpl()) { lpl++; if (!m.ccYuksek()) lplKacan++; }
                if (m.lm())  { lm++;  if (!m.ccYuksek()) lmKacan++; }
            }
        System.out.printf("Long Parameter List adayi: %4d metot | bunlarin %4d tanesinde CC <= %d (CC tek basina yakalayamazdi)%n",
                lpl, lplKacan, CC_ESIK);
        System.out.printf("Long Method adayi        : %4d metot | bunlarin %4d tanesinde CC <= %d (CC tek basina yakalayamazdi)%n",
                lm, lmKacan, CC_ESIK);
    }

    static String shorten(String s, int n) { return s.length() <= n ? s : "..." + s.substring(s.length() - n + 3); }

    static void analyze(String kaynak, byte[] bytes) {
        try {
            new ClassReader(bytes).accept(new MetricsClassVisitor(), ClassReader.SKIP_FRAMES);
        } catch (Exception e) {
            hataliDosya++;
            HATALAR.add(kaynak + " -> " + e);
        }
    }

    /** "java/lang/String" -> "java.lang.String"; diziler -> eleman tipi; primitifler -> null */
    static String norm(String internalOrDesc) {
        if (internalOrDesc == null) return null;
        return normType(internalOrDesc.startsWith("[") ? Type.getType(internalOrDesc) : Type.getObjectType(internalOrDesc));
    }

    static String normType(Type t) {
        while (t.getSort() == Type.ARRAY) t = t.getElementType();
        return t.getSort() == Type.OBJECT ? t.getClassName() : null;
    }

    static class MetricsClassVisitor extends ClassVisitor {
        ClassMetric cm;
        MetricsClassVisitor() { super(Opcodes.ASM9); }

        void dep(String className) {
            if (className != null && !className.equals(cm.name) && !className.equals("java.lang.Object"))
                cm.deps.add(className); // Object her sinifta super() ile gelir -> gurultu
        }
        void depDesc(String desc) {
            Type t = Type.getType(desc);
            if (t.getSort() == Type.METHOD) {
                dep(normType(t.getReturnType()));
                for (Type a : t.getArgumentTypes()) dep(normType(a));
            } else dep(normType(t));
        }

        @Override
        public void visit(int version, int access, String name, String sig, String superName, String[] itfs) {
            cm = new ClassMetric();
            cm.name = name.replace('/', '.');
            RESULTS.put(cm.name, cm);
            // Kalitim (super/interface) bagimliligi FANOUT'a dahil EDILMEZ (DIT/NOC ayri metrikler)
        }

        @Override
        public FieldVisitor visitField(int access, String name, String desc, String sig, Object value) {
            depDesc(desc);
            return null;
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] exc) {
            // Kopru (bridge) metotlar derleyici uretimidir, kaynakta yoktur -> sayma
            if ((access & Opcodes.ACC_BRIDGE) != 0) return null;
            boolean synthetic = (access & Opcodes.ACC_SYNTHETIC) != 0;
            // lambda govdeleri (lambda$...) sentetik ama kaynakta gercek kod -> say; digerlerini atla
            if (synthetic && !name.startsWith("lambda$")) return null;

            MethodMetric mm = new MethodMetric(name, desc);
            mm.synthetic = synthetic;
            cm.methods.add(mm);
            depDesc(desc);
            if (exc != null) for (String e : exc) dep(norm(e));

            // INSN: asagidaki visit*Insn metotlarinin her biri bir bytecode talimatidir -> mm.insns++
            // (visitLabel, visitLineNumber, visitFrame talimat DEGILDIR, sayilmaz)
            return new MethodVisitor(Opcodes.ASM9) {
                @Override public void visitInsn(int op) { mm.insns++; }                 // IADD, RETURN, DUP ...
                @Override public void visitIntInsn(int op, int operand) { mm.insns++; } // BIPUSH, SIPUSH, NEWARRAY
                @Override public void visitVarInsn(int op, int var) { mm.insns++; }     // ILOAD, ASTORE ...
                @Override public void visitLdcInsn(Object value) { mm.insns++; }        // sabit yukleme
                @Override public void visitIincInsn(int var, int inc) { mm.insns++; }   // i++
                @Override public void visitInvokeDynamicInsn(String n, String d, Handle h, Object... a) { mm.insns++; }
                @Override public void visitMultiANewArrayInsn(String d, int dims) { mm.insns++; }
                @Override public void visitJumpInsn(int opcode, Label label) {
                    mm.insns++;
                    if (opcode != Opcodes.GOTO && opcode != Opcodes.JSR) mm.cc++; // kosullu dallanma
                }
                @Override public void visitTableSwitchInsn(int min, int max, Label dflt, Label... labels) {
                    mm.insns++;
                    mm.cc += distinctNonDefault(dflt, labels);
                }
                @Override public void visitLookupSwitchInsn(Label dflt, int[] keys, Label[] labels) {
                    mm.insns++;
                    mm.cc += distinctNonDefault(dflt, labels);
                }
                @Override public void visitTryCatchBlock(Label s, Label e, Label h, String type) {
                    if (type != null) { mm.cc++; dep(norm(type)); } // type==null -> finally, karar degil
                }
                @Override public void visitMethodInsn(int op, String owner, String n, String d, boolean itf) {
                    mm.insns++;
                    dep(norm(owner));
                }
                @Override public void visitFieldInsn(int op, String owner, String n, String d) {
                    mm.insns++;
                    dep(norm(owner));
                }
                @Override public void visitTypeInsn(int op, String type) {
                    mm.insns++;
                    dep(norm(type)); // NEW, CHECKCAST, INSTANCEOF, ANEWARRAY
                }
                @Override public void visitLocalVariable(String n, String d, String s, Label a, Label b, int i) {
                    depDesc(d); // yerel degisken tipleri (-g ile derlenmisse)
                }
            };
        }

        @Override
        public void visitEnd() { }
    }

    /** Her case etiketi +1 (kaynak tabanli araclarla ayni); default ve tableswitch bosluklari sayilmaz. */
    static int distinctNonDefault(Label dflt, Label[] labels) {
        int n = 0;
        for (Label l : labels) if (l != dflt) n++;
        return n;
    }
}
