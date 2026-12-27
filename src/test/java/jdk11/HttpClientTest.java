package jdk11;

import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.URI;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

class HttpClientTest {

    /**
     * 明白四个概念： HttpServer / HttpClient / HttpRequest / HttpResponse
     */
    @Test
    void startServerAndSendRequest() throws IOException {

        // assemble HttpServer
        String path = "/get";
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        URI uri = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + path);

        // assemble HttpRequest
        HttpRequest request = HttpRequest.newBuilder().uri(uri).GET().build();

        // assemble HttpClient
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

        try {
            server.start();

            server.createContext(path, exchange -> {
                byte[] body = """
                        {"message":"jdk11-http-client"}
                        """.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });

            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            assertEquals(200, response.statusCode());
            assertTrue(response.body().contains("jdk11-http-client"));
        } catch (IOException | InterruptedException e) {
            e.printStackTrace();
        } finally {
            server.stop(0);
        }
    }
}
