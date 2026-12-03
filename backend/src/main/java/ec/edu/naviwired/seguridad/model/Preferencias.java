package ec.edu.naviwired.seguridad.model;
public record Preferencias(int crt, boolean sonido, String acento, Boolean animaciones) {
    // Compatible con preferencias guardadas antes de incorporar las animaciones.
    public Preferencias {
        if (animaciones == null) animaciones = true;
    }
}
