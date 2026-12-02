package co.pragma.talk;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Endpoint de DEMO para la charla PragmaTalk — Caso 2 (Log4Shell).
 *
 * <p>⚠ CÓDIGO DELIBERADAMENTE VULNERABLE, SOLO PARA LA DEMO EDUCATIVA ⚠
 * Depende de log4j-core 2.14.1, afectada por Log4Shell (CVE-2021-44228, CVSS 10.0).
 *
 * <p>La vulnerabilidad NO está en estas líneas de Java: está en la librería.
 * Lo único que hace este código "mal" es lo que hace casi cualquier app real:
 * registrar en el log un dato que viene del usuario (un parámetro, una cabecera).
 * Con log4j 2.14.1, al formatear ese mensaje la librería interpreta las
 * expresiones {@code ${...}} que contenga — ahí está el problema.
 *
 * <p>Este archivo es el "sink" (el punto vulnerable). Siguiendo la línea roja del
 * guion de la charla, NO contiene ningún payload funcional ni un servidor atacante:
 * el mecanismo de explotación se explica a nivel de flujo, no se ejecuta.
 *
 * <p>Escucha solo en 127.0.0.1 (localhost). Correr con:
 * {@code .\mvnw.cmd -q compile exec:java}
 */
public final class VulnerableLogEndpoint {

    private static final Logger LOG = LogManager.getLogger(VulnerableLogEndpoint.class);

    /** Versión de log4j-core realmente cargada (del manifest del jar), para ver el antes y el después. */
    private static final String LOG4J_VERSION = java.util.Optional
            .ofNullable(org.apache.logging.log4j.core.LoggerContext.class.getPackage().getImplementationVersion())
            .orElse("desconocida");

    private VulnerableLogEndpoint() {
    }

    public static void main(String[] args) throws IOException {
        // Por defecto escucha solo en localhost. Dentro del contenedor se pasa
        // BIND_ADDR=0.0.0.0 para poder publicar el puerto hacia el host.
        String bindAddr = envOr("BIND_ADDR", "127.0.0.1");
        int port = Integer.parseInt(envOr("PORT", "8083"));

        HttpServer server = HttpServer.create(new InetSocketAddress(bindAddr, port), 0);
        server.createContext("/", VulnerableLogEndpoint::handle);
        server.setExecutor(null);
        server.start();

        LOG.info("Endpoint de demo Log4Shell escuchando en {}:{} (ruta /buscar?q=hola)", bindAddr, port);
        System.out.println();
        System.out.println("  Caso 2 - endpoint de demo con log4j-core " + LOG4J_VERSION + " escuchando en:");
        System.out.println("     " + bindAddr + ":" + port + "  ->  /buscar?q=hola");
        System.out.println();
        System.out.println("  Prueba inofensiva (sin payload):");
        System.out.println("     curl \"http://127.0.0.1:" + port + "/buscar?q=portatil\"");
        System.out.println();
        System.out.println("  Ctrl+C para detener.");
        System.out.println();
    }

    private static String envOr(String name, String fallback) {
        String value = System.getenv(name);
        return (value == null || value.isBlank()) ? fallback : value;
    }

    /**
     * Maneja la petición. El fallo de diseño está en la línea marcada:
     * se pasa texto controlado por el usuario directamente al logger.
     */
    private static void handle(HttpExchange exchange) throws IOException {
        String query = parseQuery(exchange.getRequestURI().getRawQuery()).getOrDefault("q", "(vacío)");
        String userAgent = exchange.getRequestHeaders().getFirst("User-Agent");

        // --- PUNTO VULNERABLE (Log4Shell) --------------------------------
        // Con log4j 2.14.1, estos dos mensajes interpretan las expresiones
        // ${...} que vengan en 'query' o 'userAgent'. Una app segura solo
        // debería MOSTRAR el dato, no dejar que la librería lo INTERPRETE.
        LOG.info("Búsqueda recibida: {}", query);
        LOG.info("User-Agent del cliente: {}", userAgent);
        // -----------------------------------------------------------------

        String body = "Buscaste: " + escapeHtml(query) + "\n"
                + "(Revisa la consola: tu texto se registró con log4j " + LOG4J_VERSION + ")\n";
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static Map<String, String> parseQuery(String rawQuery) {
        if (rawQuery == null || rawQuery.isBlank()) {
            return Map.of();
        }
        return java.util.Arrays.stream(rawQuery.split("&"))
                .map(pair -> pair.split("=", 2))
                .filter(kv -> kv.length == 2)
                .collect(Collectors.toMap(
                        kv -> urlDecode(kv[0]),
                        kv -> urlDecode(kv[1]),
                        (a, b) -> b));
    }

    private static String urlDecode(String value) {
        return java.net.URLDecoder.decode(value, StandardCharsets.UTF_8);
    }

    /** Escapa la respuesta HTTP: eso NO protege del log, que es donde está el fallo. */
    private static String escapeHtml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
