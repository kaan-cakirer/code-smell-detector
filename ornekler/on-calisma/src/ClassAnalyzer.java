import org.objectweb.asm.*;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;

public class ClassAnalyzer {
    public static void main(String[] args) throws IOException {
        byte[] bytes = Files.readAllBytes(Paths.get(args[0]));
        ClassReader reader = new ClassReader(bytes);
        reader.accept(new ClassPrinter(), 0);
    }
}

class ClassPrinter extends ClassVisitor {
    private int metotSayisi = 0;
    private int alanSayisi = 0;

    public ClassPrinter() {
        super(Opcodes.ASM9);
    }

    @Override
    public void visit(int version, int access, String name,
                      String signature, String superName, String[] interfaces) {
        System.out.println("SINIF: " + name.replace('/', '.'));
        System.out.println("Ust sinif: " + (superName == null ? "-" : superName.replace('/', '.')));
        System.out.println();
    }

    @Override
    public FieldVisitor visitField(int access, String name, String descriptor,
                                   String signature, Object value) {
        alanSayisi++;
        System.out.println("  ALAN: " + name
                + "  (tip: " + Type.getType(descriptor).getClassName() + ")");
        return null;
    }

    @Override
    public MethodVisitor visitMethod(int access, String name, String descriptor,
                                     String signature, String[] exceptions) {
        metotSayisi++;
        Type[] parametreler = Type.getArgumentTypes(descriptor);
        Type donusTipi = Type.getReturnType(descriptor);

        System.out.println("  METOT: " + name
                + "  | parametre sayisi: " + parametreler.length
                + "  | donus tipi: " + donusTipi.getClassName());

        for (Type p : parametreler) {
            System.out.println("        - parametre tipi: " + p.getClassName());
        }
        return null;
    }

    @Override
    public void visitEnd() {
        System.out.println();
        System.out.println("------------------------");
        System.out.println("Toplam metot sayisi : " + metotSayisi + "   (WMC'nin basit hali)");
        System.out.println("Toplam alan sayisi  : " + alanSayisi);
    }
}
