package ec.edu.naviwired.cliente.controller;

import ec.edu.naviwired.cliente.dto.request.ClienteRequest;
import ec.edu.naviwired.cliente.service.ClienteService;
import ec.edu.naviwired.cliente.service.ConsultaClientesService;
import ec.edu.naviwired.cliente.dto.request.ClienteConsultaRequest;
import ec.edu.naviwired.cliente.mapper.ClienteDtoMapper;
import ec.edu.naviwired.shared.http.*;
import jakarta.servlet.http.*;
import java.io.IOException;

public class ClienteServlet extends HttpServlet {
    private final ClienteService service;
    private final JsonHttp json;
    private final ConsultaClientesService consultas;
    public ClienteServlet(ClienteService service, ConsultaClientesService consultas, JsonHttp json) { this.service = service; this.consultas=consultas; this.json = json; }
    @Override protected void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException {
        json.atender(res, () -> {
            if ("/origenes".equals(req.getPathInfo())) {
                // Catálogo de la tabla relacionada: alimenta el filtro «Origen» del listado.
                json.escribir(res, 200, service.listarOrigenes().stream().map(ClienteDtoMapper::toResponse).toList());
                return;
            }
            Long id = json.id(req, false);
            if (id == null) {
                var parametros=new ParametrosConsulta(req);
                if(parametros.tiene("buscar","campo","orden","direccion","origen","pagina","tamano")) {
                    var pagina=consultas.consultar(ClienteConsultaRequest.desde(parametros));
                    PaginacionHttp.aplicar(res,pagina);
                    res.setHeader("X-Total-Clientes",String.valueOf(pagina.total()));
                    json.escribir(res,200,pagina.elementos().stream().map(ClienteDtoMapper::toResponse).toList());
                    return;
                }
                // Sin parámetros: el contrato académico devuelve la lista, acotada para que una tabla enorme no colapse la API.
                var clientes = service.listarClientes();
                long total = service.contarClientes();
                res.setHeader("X-Total-Clientes", String.valueOf(total));
                if (total > clientes.size()) res.setHeader("X-Lista-Truncada", "true");
                json.escribir(res, 200, clientes.stream().map(ClienteDtoMapper::toResponse).toList());
            } else json.escribir(res, 200, ClienteDtoMapper.toResponse(service.obtenerCliente(id)));
        });
    }
    @Override protected void doPost(HttpServletRequest req, HttpServletResponse res) throws IOException {
        json.atender(res, () -> {
            if (json.id(req, false) != null) {
                res.setHeader("Allow", "GET, PUT, DELETE");
                json.error(res, 405, "Para crear use POST /api/clientes (sin id)"); return;
            }
            if (!json.exigirJson(req, res)) return;
            var creado = service.registrarCliente(json.leer(req, ClienteRequest.class));
            res.setHeader("Location", "/api/clientes/" + creado.id());
            json.escribir(res, 201, ClienteDtoMapper.toResponse(creado));
        });
    }
    @Override protected void doPut(HttpServletRequest req, HttpServletResponse res) throws IOException {
        json.atender(res, () -> {
            Long id = json.id(req, true);
            if (json.exigirJson(req, res)) json.escribir(res, 200, ClienteDtoMapper.toResponse(service.actualizarCliente(id, json.leer(req, ClienteRequest.class))));
        });
    }
    @Override protected void doDelete(HttpServletRequest req, HttpServletResponse res) throws IOException {
        json.atender(res, () -> { service.eliminarCliente(json.id(req, true)); res.setStatus(204); });
    }
}
