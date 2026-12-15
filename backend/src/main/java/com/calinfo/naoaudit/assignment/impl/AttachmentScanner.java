package com.calinfo.naoaudit.assignment.impl;

import com.calinfo.naoaudit.assignment.AssignmentException;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.AsynchronousSocketChannel;
import java.nio.channels.UnresolvedAddressException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Vérifie les octets avant leur enregistrement par AssignmentServiceImpl. Le démon privé reçoit un flux
 * INSTREAM sans chemin ni nom de fichier. En exploitation, seule sa réponse positive autorise le dépôt.
 */
@Slf4j
@Component
class AttachmentScanner {
    private final boolean required;
    private final String host;
    private final int port;

    AttachmentScanner(@Value("${NAO_SCAN_REQUIRED:false}") boolean required,
                      @Value("${NAO_SCAN_HOST:clamav}") String host,
                      @Value("${NAO_SCAN_PORT:3310}") int port) {
        this.required = required;
        this.host = host;
        this.port = port;
    }

    void check(byte[] content) {
        if (!required) {
            log.debug("Analyse antivirus désactivée pour cet environnement");
            return;
        }
        // Une seule échéance couvre aussi l'écriture : un scanner saturé ne garde pas indéfiniment
        // la transaction de la réception ou du remplacement. La fermeture annule les E/S en cours.
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        try (var channel = AsynchronousSocketChannel.open()) {
            await(channel.connect(new InetSocketAddress(host, port)), deadline);
            write(channel, StandardCharsets.US_ASCII.encode("zINSTREAM\0"), deadline);
            write(channel, ByteBuffer.allocate(4).putInt(content.length).flip(), deadline);
            write(channel, ByteBuffer.wrap(content), deadline);
            write(channel, ByteBuffer.allocate(4), deadline);
            var reply = ByteBuffer.allocate(1024);
            while (reply.hasRemaining()) {
                int start = reply.position();
                if (await(channel.read(reply), deadline) < 0) break;
                for (int i = start; i < reply.position(); i++) {
                    if (reply.get(i) == 0) {
                        String result = new String(reply.array(), 0, i, StandardCharsets.US_ASCII);
                        if ("stream: OK".equals(result)) {
                            log.debug("Analyse antivirus terminée [dépôtAutorisé=true]");
                            return;
                        }
                        if (result.startsWith("stream: ") && result.endsWith(" FOUND")) {
                            log.debug("Dépôt refusé par le scanner [détection=true]");
                            throw new AssignmentException("audit.file.detected");
                        }
                        throw new IOException("Réponse antivirus indéterminée");
                    }
                }
            }
            throw new IOException("Réponse antivirus incomplète");
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new AssignmentException("audit.file.scanner-unavailable", error);
        } catch (IOException | UnresolvedAddressException | TimeoutException | ExecutionException error) {
            // Si le service Docker est arrêté, son nom peut disparaître du DNS avant même l'ouverture du canal.
            throw new AssignmentException("audit.file.scanner-unavailable", error);
        }
    }

    private static void write(AsynchronousSocketChannel channel, ByteBuffer buffer, long deadline)
            throws InterruptedException, TimeoutException, ExecutionException {
        while (buffer.hasRemaining()) await(channel.write(buffer), deadline);
    }

    private static <T> T await(Future<T> operation, long deadline)
            throws InterruptedException, TimeoutException, ExecutionException {
        return operation.get(deadline - System.nanoTime(), TimeUnit.NANOSECONDS);
    }
}
