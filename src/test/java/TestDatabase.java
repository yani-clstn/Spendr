import java.nio.file.Files;
import java.nio.file.Path;

/** Points the app at an empty temporary database, never at expenses.db. */
public class TestDatabase {

    public static Path useEmptyFile() throws Exception {
        Path file = Files.createTempFile("spendr-test", ".db");
        file.toFile().deleteOnExit();
        System.setProperty("spendr.db", file.toString());
        return file;
    }

    public static void create() throws Exception {
        useEmptyFile();
        Database.init();
    }

    public static int addUser(String email) throws Exception {
        return new AuthStore().register(new AuthStore.SignupRequest("Test", email, "secret1"), null).id();
    }
}
