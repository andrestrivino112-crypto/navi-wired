package ec.edu.naviwired.publicacion.config;
import ec.edu.naviwired.publicacion.controller.PublicacionServlet;
import ec.edu.naviwired.publicacion.service.PublicacionService;
import ec.edu.naviwired.shared.http.JsonHttp;
import ec.edu.naviwired.publicacion.service.ConsultaPublicacionesService;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.annotation.*;
@Configuration
public class PublicacionConfig {
    @Bean public ServletRegistrationBean<PublicacionServlet> publicacionServlet(PublicacionService s,ConsultaPublicacionesService consultas,JsonHttp j) { return new ServletRegistrationBean<>(new PublicacionServlet(s,consultas,j),"/api/publicaciones/*"); }
}
