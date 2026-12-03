package ec.edu.naviwired.social.config;
import ec.edu.naviwired.social.controller.SocialServlet;
import ec.edu.naviwired.social.service.SocialService;
import ec.edu.naviwired.shared.http.JsonHttp;
import ec.edu.naviwired.social.service.ConsultaPersonasService;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.annotation.*;
@Configuration
public class SocialConfig {
    @Bean public ServletRegistrationBean<SocialServlet> socialServlet(SocialService s,ConsultaPersonasService consultas,JsonHttp j) {
        return new ServletRegistrationBean<>(new SocialServlet(s,consultas,j),"/api/usuarios","/api/amigos/*","/api/conversaciones/*","/api/mensajes/*");
    }
}
