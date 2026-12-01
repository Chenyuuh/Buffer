import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Proves whether this JVM (i.e. java.exe) is allowed to create directories and
 * files in the given locations. Run through jvm-write-test.bat.
 *
 * Nothing here touches the app - it only writes and deletes a throwaway folder
 * inside each path you pass in.
 */
public class WriteTest {

    public static void main(String[] args) {
        System.out.println("java.home = " + System.getProperty("java.home"));
        System.out.println("java.io.tmpdir = " + System.getProperty("java.io.tmpdir"));
        System.out.println("user.dir = " + System.getProperty("user.dir"));
        System.out.println();

        int failed = 0;
        for (String arg : args) {
            Path base = Paths.get(arg).toAbsolutePath();
            Path probe = base.resolve("probe-" + System.nanoTime());
            try {
                Files.createDirectories(probe);
                Path file = probe.resolve("a.txt");
                Files.write(file, "buffer".getBytes(StandardCharsets.US_ASCII));
                String back = new String(Files.readAllBytes(file), StandardCharsets.US_ASCII);
                Files.delete(file);
                Files.delete(probe);
                System.out.println("[OK]   " + probe + "  (read back: " + back + ")");
            } catch (IOException e) {
                failed++;
                System.out.println("[FAIL] " + probe);
                System.out.println("       " + e.getClass().getName() + ": " + e.getMessage());
            }
        }

        System.out.println();
        if (failed == 0) {
            System.out.println("RESULT: java.exe can write everywhere it was asked to.");
            System.exit(0);
        } else {
            System.out.println("RESULT: " + failed + " location(s) refused writes by java.exe.");
            System.out.println("        PowerShell may still be able to write there, which means");
            System.out.println("        a security product is blocking java.exe specifically.");
            System.exit(2);
        }
    }
}
