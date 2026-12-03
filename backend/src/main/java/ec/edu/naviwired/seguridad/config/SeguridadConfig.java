package ec.edu.naviwired.seguridad.config;

import ec.edu.naviwired.seguridad.controller.AuthServlet;
import ec.edu.naviwired.seguridad.filter.SeguridadFilter;
import ec.edu.naviwired.seguridad.service.UsuarioService;
import ec.edu.naviwired.shared.http.JsonHttp;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.*;
import org.springframework.context.annotation.*;

@Configuration
public class SeguridadConfig {
    @Bean public ServletRegistrationBean<AuthServlet> authServlet(UsuarioService service,JsonHttp json) {
        return new ServletRegistrationBean<>(new AuthServlet(service,json),"/api/auth/*");
    }
    @Bean public FilterRegistrationBean<SeguridadFilter> seguridadFilter(JsonHttp json,@Value("${navi.academico:false}") boolean academico,@Value("${server.address}") String direccion) {
        if(academico && !"127.0.0.1".equals(direccion)) throw new IllegalStateException("El perfil académico requiere server.address=127.0.0.1");
        var registro=new FilterRegistrationBean<>(new SeguridadFilter(json,academico));
        registro.addUrlPatterns("/*"); registro.setOrder(1); return registro;
    }
}
