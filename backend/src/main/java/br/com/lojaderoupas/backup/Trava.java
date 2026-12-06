package br.com.lojaderoupas.backup;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/** Impede duas execuções simultâneas (backup ou restauração) na mesma pasta de trabalho. */
final class Trava implements AutoCloseable {

    private final FileChannel canal;
    private final FileLock trava;

    private Trava(FileChannel canal, FileLock trava) {
        this.canal = canal;
        this.trava = trava;
    }

    static Trava obter(Path pasta) {
        try {
            Files.createDirectories(pasta);
            var canal = FileChannel.open(pasta.resolve("backup.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
            FileLock trava;
            try {
                trava = canal.tryLock();
            } catch (java.nio.channels.OverlappingFileLockException e) {
                trava = null;
            }
            if (trava == null) {
                canal.close();
                throw new BackupException("Já existe um backup ou restauração em andamento.");
            }
            return new Trava(canal, trava);
        } catch (IOException e) {
            throw new BackupException("Não foi possível obter a trava de execução.", e);
        }
    }

    @Override
    public void close() throws IOException {
        trava.release();
        canal.close();
    }
}
