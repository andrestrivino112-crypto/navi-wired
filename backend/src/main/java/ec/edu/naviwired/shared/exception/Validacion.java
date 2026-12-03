package ec.edu.naviwired.shared.exception;

import java.util.Locale;

public final class Validacion {
    private Validacion() {}
    public static String texto(String valor, String campo, int max) {
        if (valor == null || valor.isBlank()) throw new IllegalArgumentException(campo + " es obligatorio");
        String limpio = valor.strip();
        if (limpio.length() > max) throw new IllegalArgumentException(campo + " admite hasta " + max + " caracteres");
        return limpio;
    }
    public static String opcional(String valor, String campo, int max) {
        String limpio = valor == null ? "" : valor.strip();
        if (limpio.length() > max) throw new IllegalArgumentException(campo + " admite hasta " + max + " caracteres");
        return limpio;
    }
    public static String correo(String valor) {
        String correo = texto(valor, "El correo", 120).toLowerCase(Locale.ROOT);
        if (!correo.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$"))
            throw new IllegalArgumentException("El formato del correo no es válido");
        return correo;
    }
}
