package ec.edu.naviwired.config;
import ec.edu.naviwired.shared.service.EstadoService;
import ec.edu.naviwired.shared.http.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.annotation.*;
@Configuration
public class EstadoConfig {
    @Bean public ServletRegistrationBean<JsonServlet> estadoServlet(EstadoService service,JsonHttp json) {
        return new ServletRegistrationBean<>(new JsonServlet(json) {
            @Override protected void doGet(HttpServletRequest q,HttpServletResponse r) throws IOException {
                var estado=service.obtener();json.escribir(r,estado.conectado()?200:503,estado);
            }
        },"/api/estado");
    }
}
