package ec.edu.naviwired.benchmark.controller;

import ec.edu.naviwired.benchmark.dto.request.BenchmarkUsuariosRequest;
import ec.edu.naviwired.benchmark.dto.response.BenchmarkUsuariosResponse;
import ec.edu.naviwired.benchmark.service.BenchmarkUsuariosService;
import ec.edu.naviwired.seguridad.controller.Sesiones;
import ec.edu.naviwired.shared.dto.response.ErrorResponse;
import ec.edu.naviwired.shared.http.ParametrosConsulta;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/benchmark/usuarios/rest")
public class BenchmarkRestController {
    private static final Logger LOG=LoggerFactory.getLogger(BenchmarkRestController.class);
    private final BenchmarkUsuariosService service;
    public BenchmarkRestController(BenchmarkUsuariosService service) { this.service=service; }
    @GetMapping(produces="application/json")
    public BenchmarkUsuariosResponse consultar(HttpServletRequest request) {
        return service.consultar(Sesiones.usuario(request),BenchmarkUsuariosRequest.desde(new ParametrosConsulta(request)));
    }
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse> consultaInvalida(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(new ErrorResponse(e.getMessage()));
    }
    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<ErrorResponse> errorInterno(RuntimeException e) {
        LOG.error("Error al consultar usuarios en el benchmark REST",e);
        return ResponseEntity.internalServerError().body(new ErrorResponse("Error interno del servidor"));
    }
}
