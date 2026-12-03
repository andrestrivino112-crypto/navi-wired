package ec.edu.naviwired.benchmark.config;

import ec.edu.naviwired.benchmark.controller.BenchmarkUsuariosServlet;
import ec.edu.naviwired.benchmark.service.BenchmarkUsuariosService;
import ec.edu.naviwired.shared.http.JsonHttp;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.annotation.*;

@Configuration
public class BenchmarkConfig {
    @Bean public ServletRegistrationBean<BenchmarkUsuariosServlet> benchmarkUsuariosServlet(BenchmarkUsuariosService service,JsonHttp json) {
        return new ServletRegistrationBean<>(new BenchmarkUsuariosServlet(service,json),"/api/benchmark/usuarios/servlet");
    }
}
