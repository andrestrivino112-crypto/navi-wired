package ec.edu.naviwired;

import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import java.util.stream.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Prueba ejecutable de la arquitectura en tres capas de clientes y del sistema externo. Lee los imports del código fuente:
 * <pre>
 *   PRESENTACIÓN  cliente/controller · externo/soap · externo/filter · externo/config   → solo conoce los servicios por su interfaz
 *   NEGOCIO       cliente/service                                                      → no conoce HTTP, SOAP, XML ni JDBC
 *   DATOS         cliente/repository (+ mappers MyBatis)                               → no conoce el negocio ni la presentación
 * </pre>
 * Los dos caminos de entrada (Servlet y SOAP) tienen que terminar en el mismo ClienteService.
 */
class ArquitecturaTest {
    static final String BASE = "ec.edu.naviwired.";
    static final Path FUENTES = Files.isDirectory(Path.of("src/main/java")) ? Path.of("src/main/java") : Path.of("backend/src/main/java");
    static final Path RAIZ = FUENTES.resolve("ec/edu/naviwired");
    static final Pattern IMPORT = Pattern.compile("^import\\s+(?:static\\s+)?([\\w.]+?)(?:\\.\\*)?;", Pattern.MULTILINE);

    /** archivo → imports; falla si el paquete no tiene archivos para que la prueba no pase en vacío. */
    static Map<String, List<String>> imports(String paquete) throws IOException {
        Path dir = RAIZ.resolve(paquete);
        assertTrue(Files.isDirectory(dir), "falta el paquete " + paquete);
        try (Stream<Path> archivos = Files.walk(dir)) {
            Map<String, List<String>> resultado = new TreeMap<>();
            for (Path archivo : archivos.filter(a -> a.toString().endsWith(".java")).toList()) {
                var lista = new ArrayList<String>();
                Matcher m = IMPORT.matcher(Files.readString(archivo));
                while (m.find()) lista.add(m.group(1));
                resultado.put(RAIZ.relativize(archivo).toString(), lista);
            }
            assertFalse(resultado.isEmpty(), "paquete vacío: " + paquete);
            return resultado;
        }
    }

    static void prohibir(String paquete, String... prefijos) throws IOException {
        var infracciones = new ArrayList<String>();
        imports(paquete).forEach((archivo, lista) -> {
            for (String importado : lista)
                for (String prefijo : prefijos)
                    if (importado.startsWith(prefijo)) infracciones.add(archivo + " importa " + importado);
        });
        assertTrue(infracciones.isEmpty(), "Violación de capas:\n" + String.join("\n", infracciones));
    }

    static Set<String> archivos(String paquete) throws IOException {
        return imports(paquete).keySet().stream().map(a -> a.substring(a.lastIndexOf('/') + 1)).collect(Collectors.toCollection(TreeSet::new));
    }

    @Test void elSistemaExternoSoloTieneSoapFiltrosYConfiguracion() throws IOException {
        try (Stream<Path> hijos = Files.list(RAIZ.resolve("externo"))) {
            Set<String> paquetes = hijos.filter(Files::isDirectory).map(p -> p.getFileName().toString()).collect(Collectors.toCollection(TreeSet::new));
            assertEquals(Set.of("config", "filter", "soap"), paquetes, "el negocio y los datos viven en cliente, no en externo");
        }
    }

    @Test void elNegocioNoConoceHttpSoapXmlNiJdbc() throws IOException {
        prohibir("cliente/service", "org.springframework.ws", "jakarta.servlet", "java.sql", "javax.sql", "org.w3c.dom",
                BASE + "cliente.controller", BASE + "externo", BASE + "cliente.repository.Jdbc");
    }

    @Test void losDatosNoConocenNegocioNiPresentacion() throws IOException {
        prohibir("cliente/repository", BASE + "cliente.service", BASE + "cliente.controller", BASE + "cliente.dto", BASE + "externo",
                "org.springframework.ws", "jakarta.servlet");
    }

    @Test void laPresentacionNoLlegaDirectoAlaBaseDeDatos() throws IOException {
        for (String paquete : new String[]{"cliente/controller", "externo/soap", "externo/filter", "externo/config"})
            prohibir(paquete, BASE + "cliente.repository", "java.sql", "javax.sql", "org.springframework.jdbc");
    }

    @Test void laPresentacionSoloUsaLasInterfacesDelNegocio() throws IOException {
        for (String paquete : new String[]{"cliente/controller", "externo/soap"})
            prohibir(paquete, BASE + "cliente.service.ClienteServiceImpl", BASE + "cliente.service.ClasificadorLote",
                    BASE + "cliente.service.ValidadorClienteImpl", BASE + "cliente.service.ConsultaClientesServiceImpl");
    }

    @Test void elServletYElEndpointSoapUsanElMismoClienteService() throws IOException {
        String servicio = BASE + "cliente.service.ClienteService";
        assertTrue(imports("cliente/controller").get("cliente/controller/ClienteServlet.java").contains(servicio), "el Servlet usa ClienteService");
        assertTrue(imports("externo/soap").get("externo/soap/ExternoEndpoint.java").contains(servicio), "el endpoint SOAP usa ClienteService");
    }

    @Test void elModeloYLosDtoNoDependenDeNingunaCapa() throws IOException {
        prohibir("cliente/model", BASE);
        prohibir("cliente/dto", BASE + "cliente.service", BASE + "cliente.repository", BASE + "cliente.controller", BASE + "externo");
    }

    @Test void cadaRepositorioEsUnaInterfazMasSuImplementacionJdbc() throws IOException {
        assertEquals(Set.of("AccesoDatosException.java", "ClienteExternoRepository.java", "ClienteRepository.java", "ClienteSql.java",
                "JdbcClienteExternoRepository.java", "JdbcClienteRepository.java", "JdbcOrigenRepository.java", "OrigenRepository.java"), archivos("cliente/repository"));
    }

    @Test void losDtoDeEntradaDeClienteUsanBeanValidation() throws IOException {
        String fuente = Files.readString(RAIZ.resolve("cliente/dto/request/ClienteRequest.java"));
        for (String anotacion : new String[]{"@NotBlank", "@Size", "@Pattern"}) assertTrue(fuente.contains(anotacion), "ClienteRequest debe usar " + anotacion);
    }
}
