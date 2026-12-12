package ec.edu.naviwired.externo.config;

import ec.edu.naviwired.externo.filter.ClaveFiltro;
import ec.edu.naviwired.externo.filter.ConcurrenciaFiltro;
import ec.edu.naviwired.externo.filter.TamanoFiltro;
import jakarta.servlet.Filter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import java.security.SecureRandom;
import java.util.Base64;

/** Compone la puerta de entrada de POST /api/soap/externo: SeguridadFilter (1) → clave (2) → tamaño (3) → concurrencia (4). */
@Configuration
public class ExternoConfig {
    private static final Logger LOG = LoggerFactory.getLogger(ExternoConfig.class);
    private static final String RUTA = "/api/soap/externo";
    /** Dos lotes a la vez de las seis conexiones del pool: el resto de la API conserva las suyas. */
    private static final int LOTES_SIMULTANEOS = 2;

    @Bean public FilterRegistrationBean<ClaveFiltro> claveFiltro(@Value("${NAVI_SOAP_KEY:}") String clave) {
        if (clave.isBlank()) {
            byte[] azar = new byte[32];
            new SecureRandom().nextBytes(azar);
            clave = Base64.getUrlEncoder().withoutPadding().encodeToString(azar);
            LOG.info("Clave SOAP del sistema externo (generada): {}", clave);
        }
        return registrar(new ClaveFiltro(clave), 2);
    }

    @Bean public FilterRegistrationBean<TamanoFiltro> tamanoFiltro() { return registrar(new TamanoFiltro(), 3); }

    @Bean public FilterRegistrationBean<ConcurrenciaFiltro> concurrenciaFiltro() { return registrar(new ConcurrenciaFiltro(LOTES_SIMULTANEOS), 4); }

    private static <F extends Filter> FilterRegistrationBean<F> registrar(F filtro, int orden) {
        var registro = new FilterRegistrationBean<>(filtro);
        registro.addUrlPatterns(RUTA);
        registro.setOrder(orden);
        return registro;
    }
}
