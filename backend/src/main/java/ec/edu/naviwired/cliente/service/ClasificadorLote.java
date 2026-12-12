package ec.edu.naviwired.cliente.service;

import ec.edu.naviwired.cliente.dto.request.ClienteExternoRequest;
import ec.edu.naviwired.cliente.dto.response.Rechazo;
import ec.edu.naviwired.shared.exception.ValidacionException;
import org.springframework.stereotype.Component;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Separa un lote en válidos, repetidos e inválidos. Solo conoce el contrato del validador, no sus reglas. */
@Component
public class ClasificadorLote {
    public static final int MAX_DETALLE = 20;
    private final ValidadorCliente validador;

    public ClasificadorLote(ValidadorCliente validador) { this.validador = validador; }

    public LoteClasificado clasificar(List<ClienteExternoRequest> entradas) {
        Set<String> vistos = new HashSet<>();
        List<LoteClasificado.Valido> validos = new ArrayList<>(entradas.size());
        List<Rechazo> detalle = new ArrayList<>();
        int invalidos = 0, repetidos = 0;
        for (int i = 0; i < entradas.size(); i++) {
            ClienteExternoRequest entrada = entradas.get(i);
            try {
                ClienteExternoRequest limpio = validador.validarExterno(entrada);
                if (vistos.add(limpio.codigoExterno())) validos.add(new LoteClasificado.Valido(i + 1, limpio)); else repetidos++;
            } catch (ValidacionException e) {
                invalidos++;
                if (detalle.size() < MAX_DETALLE) detalle.add(new Rechazo(i + 1, entrada == null ? null : entrada.codigoExterno(), String.join("; ", e.errores().values())));
            }
        }
        return new LoteClasificado(validos, repetidos, invalidos, detalle);
    }
}
