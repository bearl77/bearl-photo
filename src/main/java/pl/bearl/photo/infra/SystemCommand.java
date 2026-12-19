package pl.bearl.photo.infra;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.TimeUnit;
import pl.bearl.photo.app.UserText;
import pl.bearl.photo.app.LocalizedIOException;

/** Uruchamia polecenie systemu i czeka na wynik; zgłasza błąd z jego komunikatem, gdy się nie powiodło. */
final class SystemCommand {

    private static final long TIMEOUT_SECONDS = 60;

    private SystemCommand() {
    }

    /** Polecenie uruchamiane przez odłączanie karty; w testach zastępowane atrapą. */
    @FunctionalInterface
    interface Runner {
        void run(List<String> command) throws IOException;
    }

    static void run(List<String> command) throws IOException {
        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        try {
            if (!process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                throw new LocalizedIOException(UserText.of("problem.eject.timeout", TIMEOUT_SECONDS));
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LocalizedIOException(UserText.of("problem.eject.interrupted"), e);
        }
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
        if (process.exitValue() != 0) {
            throw output.isEmpty()
                    ? new LocalizedIOException(UserText.of("problem.eject.exitCode", command.getFirst(), process.exitValue()))
                    : new IOException(output);
        }
    }
}
