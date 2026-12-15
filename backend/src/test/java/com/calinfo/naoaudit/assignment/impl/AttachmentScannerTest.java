package com.calinfo.naoaudit.assignment.impl;

import com.calinfo.naoaudit.assignment.AssignmentException;
import java.io.DataInputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.provider.CsvSource;
import static org.junit.jupiter.api.Assertions.*;

/** Un démon simulé vérifie le cadrage binaire et couvre les refus sans manipuler de fichier dangereux. */
class AttachmentScannerTest {
    /** Le DNS Docker retire le nom d'un conteneur absent, situation différente d'un refus TCP sur un hôte connu. */
    @Test
    void treatsAnUnresolvableScannerAsAnOutage() {
        var scanner = new AttachmentScanner(true, "missing-scanner.invalid", 3310);
        assertEquals("audit.file.scanner-unavailable",
                assertThrows(AssignmentException.class, () -> scanner.check(new byte[]{1})).getCode());
    }

    @ParameterizedTest
    @CsvSource({"'stream: OK',accepted", "'stream: TestMarker FOUND',audit.file.detected",
            "'unavailable ERROR',audit.file.scanner-unavailable", "'',audit.file.scanner-unavailable"})
    void requiresAnExplicitCleanVerdict(String response, String expected) throws Exception {
        try (var server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
             var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            server.setSoTimeout(5000);
            byte[] sample = {0, 1, 2, 3};
            var exchange = executor.submit(() -> {
                try (var socket = server.accept(); var input = new DataInputStream(socket.getInputStream())) {
                    socket.setSoTimeout(5000);
                    assertArrayEquals("zINSTREAM\0".getBytes(StandardCharsets.US_ASCII), input.readNBytes(10));
                    assertEquals(sample.length, input.readInt());
                    assertArrayEquals(sample, input.readNBytes(sample.length));
                    assertEquals(0, input.readInt());
                    if (!response.isEmpty()) socket.getOutputStream().write((response + "\0").getBytes(StandardCharsets.US_ASCII));
                }
                return null;
            });
            var scanner = new AttachmentScanner(true, server.getInetAddress().getHostAddress(), server.getLocalPort());
            if ("accepted".equals(expected)) scanner.check(sample);
            else assertEquals(expected, assertThrows(AssignmentException.class, () -> scanner.check(sample)).getCode());
            exchange.get(5, TimeUnit.SECONDS);
        }
    }
}
