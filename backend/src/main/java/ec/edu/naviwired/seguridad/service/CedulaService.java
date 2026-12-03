package ec.edu.naviwired.seguridad.service;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.web.context.annotation.SessionScope;

@Service
@SessionScope
public class CedulaService {
    private static final SecureRandom AZAR = new SecureRandom();
    private record RetoPendiente(String id, int respuesta, Instant vence) {}
    public record Pregunta(String id, String texto) {}

    private RetoPendiente pendiente;

    public synchronized Optional<Pregunta> verificar(String numero) {
        if (!esValida(numero)) {
            pendiente = null;
            return Optional.empty();
        }
        int a = AZAR.nextInt(2, 10);
        int b = AZAR.nextInt(2, 10);
        String id = UUID.randomUUID().toString();
        pendiente = new RetoPendiente(id, a + b, Instant.now().plusSeconds(300));
        return Optional.of(new Pregunta(id, "¿Cuánto es " + a + " + " + b + "?"));
    }

    public synchronized void consumirReto(String id, String respuesta) {
        RetoPendiente reto = pendiente;
        if (reto == null || !reto.id().equals(id))
            throw new IllegalArgumentException("Verifica la cédula para obtener un reto nuevo.");
        pendiente = null;
        if (!Instant.now().isBefore(reto.vence()))
            throw new IllegalArgumentException("El reto caducó. Vuelve a verificar la cédula.");
        if (!Integer.toString(reto.respuesta()).equals(respuesta))
            throw new IllegalArgumentException("La respuesta al reto es incorrecta. Inténtalo de nuevo.");
    }

    synchronized void cancelarReto() {
        pendiente = null;
    }

    /** Reglas del taller, basadas en https://gist.github.com/vickoman/7800717. */
    public boolean esValida(String numero) {
        if (numero == null || !numero.matches("[0-9]{10}")) return false;
        int provincia = Integer.parseInt(numero.substring(0, 2));
        if (provincia < 1 || provincia > 24) return false;

        int suma = 0;
        for (int i = 0; i < 9; i++) {
            int digito = numero.charAt(i) - '0';
            if (i % 2 == 0) {
                digito *= 2;
                if (digito > 9) digito -= 9;
            }
            suma += digito;
        }
        return (10 - suma % 10) % 10 == numero.charAt(9) - '0';
    }
}
