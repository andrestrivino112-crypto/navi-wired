package ec.edu.naviwired.cliente.config;
import ec.edu.naviwired.cliente.controller.ClienteServlet;
import ec.edu.naviwired.cliente.service.ClienteService;
import ec.edu.naviwired.shared.http.JsonHttp;
import ec.edu.naviwired.cliente.service.ConsultaClientesService;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.annotation.*;

@Configuration
public class ClienteServletConfig {
    @Bean public ServletRegistrationBean<ClienteServlet> clienteServlet(ClienteService service, ConsultaClientesService consultas, JsonHttp json) {
        return new ServletRegistrationBean<>(new ClienteServlet(service, consultas, json), "/api/clientes/*");
    }
}
