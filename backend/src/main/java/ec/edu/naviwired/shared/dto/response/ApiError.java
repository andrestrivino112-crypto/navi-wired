package ec.edu.naviwired.shared.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.Map;

/** Cuerpo de toda respuesta de error. «errores» (campo → mensaje) solo aparece en un 400 de validación. */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record ApiError(String mensaje, Map<String, String> errores) {
    public ApiError(String mensaje) { this(mensaje, Map.of()); }
}
