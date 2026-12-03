package ec.edu.naviwired.benchmark.controller;

import ec.edu.naviwired.benchmark.dto.request.BenchmarkUsuariosRequest;
import ec.edu.naviwired.benchmark.service.BenchmarkUsuariosService;
import ec.edu.naviwired.seguridad.controller.Sesiones;
import ec.edu.naviwired.shared.http.*;
import jakarta.servlet.http.*;
import java.io.IOException;

/** HTTP manual; comparte la consulta SQL y el DTO de respuesta con el controlador REST. */
public class BenchmarkUsuariosServlet extends JsonServlet {
    private final BenchmarkUsuariosService service;
    public BenchmarkUsuariosServlet(BenchmarkUsuariosService service,JsonHttp json) { super(json);this.service=service; }
    @Override protected void doGet(HttpServletRequest request,HttpServletResponse response) throws IOException {
        var resultado=service.consultar(Sesiones.usuario(request),BenchmarkUsuariosRequest.desde(new ParametrosConsulta(request)));
        json.escribir(response,200,resultado);
    }
}
