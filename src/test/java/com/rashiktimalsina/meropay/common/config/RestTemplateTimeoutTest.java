package com.rashiktimalsina.meropay.common.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.net.ServerSocket;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

// Bug #10: a call to a server that never answers must give up, not wait forever.
class RestTemplateTimeoutTest {

    @Test
    @DisplayName("server accepts the connection but never answers -> RestTemplate gives up")
    void hangingServer_timesOut() throws Exception {
        RestTemplate restTemplate = new SecurityConfig(null, null).restTemplate();

        // A "Khalti" that accepts the connection and then says nothing.
        try (ServerSocket silentServer = new ServerSocket(0)) {
            String url = "http://localhost:" + silentServer.getLocalPort() + "/lookup";

            assertTimeoutPreemptively(Duration.ofSeconds(20), () ->
                    assertThrows(ResourceAccessException.class,
                            () -> restTemplate.getForObject(url, String.class)),
                    "RestTemplate waited forever: no read timeout set");
        }
    }
}
