package ec.edu.naviwired.perfil.config;
import ec.edu.naviwired.perfil.controller.PerfilImagenServlet;
import ec.edu.naviwired.perfil.service.PerfilImagenService;
import ec.edu.naviwired.seguridad.service.UsuarioService;
import ec.edu.naviwired.shared.http.JsonHttp;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.annotation.*;
@Configuration
public class PerfilConfig {
    @Bean public ServletRegistrationBean<PerfilImagenServlet> perfilImagenServlet(PerfilImagenService service,UsuarioService usuarios,JsonHttp json) {
        return new ServletRegistrationBean<>(new PerfilImagenServlet(service,usuarios,json),"/api/perfil/imagenes/*","/api/perfiles/*");
    }
}
