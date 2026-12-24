import java.util.*;

/**
 * Dil modeli servisiyle konusmak icin gereken en kucuk JSON destegi (ek kutuphane kullanmamak icin).
 * Okunan degerler Map, List, String, Double, Boolean veya null olur.
 */
final class Json {

    private final String s;
    private int i = 0;

    private Json(String s) { this.s = s; }

    // ------------------------------------------------------------------ yazma

    /** Metni tirnaklariyla birlikte JSON dizgesine cevirir. */
    static String metin(String deger) {
        StringBuilder b = new StringBuilder("\"");
        for (char c : deger.toCharArray()) {
            switch (c) {
                case '"':  b.append("\\\""); break;
                case '\\': b.append("\\\\"); break;
                case '\n': b.append("\\n"); break;
                case '\r': b.append("\\r"); break;
                case '\t': b.append("\\t"); break;
                default:
                    if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
                    else b.append(c);
            }
        }
        return b.append('"').toString();
    }

    // ------------------------------------------------------------------ okuma

    static Object oku(String metin) {
        Json j = new Json(metin);
        Object deger = j.deger();
        j.bosluk();
        if (j.i != j.s.length()) throw j.hata("fazladan karakter");
        return deger;
    }

    private Object deger() {
        bosluk();
        if (i >= s.length()) throw hata("beklenmeyen son");
        char c = s.charAt(i);
        if (c == '{') return nesne();
        if (c == '[') return dizi();
        if (c == '"') return dizge();
        if (s.startsWith("true", i))  { i += 4; return Boolean.TRUE; }
        if (s.startsWith("false", i)) { i += 5; return Boolean.FALSE; }
        if (s.startsWith("null", i))  { i += 4; return null; }
        int bas = i;
        while (i < s.length() && "+-.eE0123456789".indexOf(s.charAt(i)) >= 0) i++;
        if (bas == i) throw hata("beklenmeyen karakter");
        return Double.valueOf(s.substring(bas, i));
    }

    private Map<String, Object> nesne() {
        Map<String, Object> m = new LinkedHashMap<>();
        i++;
        if (siradaki() == '}') { i++; return m; }
        while (true) {
            if (siradaki() != '"') throw hata("alan adi bekleniyordu");
            String ad = dizge();
            if (siradaki() != ':') throw hata("':' bekleniyordu");
            i++;
            m.put(ad, deger());
            char c = siradaki();
            i++;
            if (c == '}') return m;
            if (c != ',') throw hata("',' veya '}' bekleniyordu");
        }
    }

    private List<Object> dizi() {
        List<Object> l = new ArrayList<>();
        i++;
        if (siradaki() == ']') { i++; return l; }
        while (true) {
            l.add(deger());
            char c = siradaki();
            i++;
            if (c == ']') return l;
            if (c != ',') throw hata("',' veya ']' bekleniyordu");
        }
    }

    private String dizge() {
        StringBuilder b = new StringBuilder();
        i++;
        while (i < s.length()) {
            char c = s.charAt(i++);
            if (c == '"') return b.toString();
            if (c != '\\') { b.append(c); continue; }
            if (i >= s.length()) break;
            char k = s.charAt(i++);
            switch (k) {
                case 'n': b.append('\n'); break;
                case 't': b.append('\t'); break;
                case 'r': b.append('\r'); break;
                case 'b': b.append('\b'); break;
                case 'f': b.append('\f'); break;
                case 'u':
                    if (i + 4 > s.length()) throw hata("eksik \\u kodu");
                    b.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
                    i += 4;
                    break;
                default: b.append(k);
            }
        }
        throw hata("kapanmayan dizge");
    }

    private void bosluk() { while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++; }

    private char siradaki() {
        bosluk();
        if (i >= s.length()) throw hata("beklenmeyen son");
        return s.charAt(i);
    }

    private IllegalArgumentException hata(String neden) {
        return new IllegalArgumentException("JSON okunamadi (" + neden + ", konum " + i + ")");
    }
}
