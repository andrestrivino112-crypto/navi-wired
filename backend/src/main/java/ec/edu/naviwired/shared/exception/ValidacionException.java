package ec.edu.naviwired.shared.exception;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Datos inválidos con un mensaje por campo. Es un IllegalArgumentException: lo que ya respondía 400 lo sigue haciendo. */
public class ValidacionException extends IllegalArgumentException {
    private final Map<String, String> errores;

    public ValidacionException(Map<String, String> errores) {
        super(primero(errores));
        this.errores = Collections.unmodifiableMap(new LinkedHashMap<>(errores));
    }

    /** campo → mensaje, en el orden en que se detectaron. */
    public Map<String, String> errores() { return errores; }

    private static String primero(Map<String, String> errores) {
        if (errores == null || errores.isEmpty()) throw new IllegalArgumentException("Una validación fallida necesita al menos un error");
        return errores.values().iterator().next();
    }
}
