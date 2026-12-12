package ec.edu.naviwired.cliente.service;

import ec.edu.naviwired.cliente.dto.request.ClienteExternoRequest;
import ec.edu.naviwired.cliente.dto.request.ClienteRequest;
import ec.edu.naviwired.shared.exception.ValidacionException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Path;
import jakarta.validation.Validator;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.stereotype.Component;
import java.lang.annotation.Annotation;
import java.util.*;
import java.util.function.Predicate;

/** Normaliza y ejecuta las anotaciones de Bean Validation de los DTO, dejando un solo mensaje por campo. */
@Component
public class ValidadorClienteImpl implements ValidadorCliente {
    /** Si un campo incumple varias reglas se informa la primera: obligatorio, luego longitud, luego formato. */
    private static final List<Class<? extends Annotation>> PRIORIDAD = List.of(NotNull.class, NotBlank.class, Size.class, Pattern.class);
    private final Validator validator;

    public ValidadorClienteImpl(Validator validator) { this.validator = validator; }

    @Override public ClienteRequest validar(ClienteRequest datos, String telefonoAnterior) {
        if (datos == null) throw new ValidacionException(Map.of("cliente", "Los datos del cliente son obligatorios"));
        ClienteRequest limpio = normalizar(datos);
        boolean telefonoSinCambios = !limpio.telefono().isEmpty() && limpio.telefono().equals(telefonoAnterior);
        revisar(limpio, v -> telefonoSinCambios && campo(v).equals("telefono") && tipo(v) == Pattern.class);
        return limpio;
    }

    @Override public ClienteExternoRequest validarExterno(ClienteExternoRequest registro) {
        if (registro == null) throw new ValidacionException(Map.of("registro", "El registro es obligatorio"));
        ClienteExternoRequest limpio = new ClienteExternoRequest(registro.codigoExterno() == null ? "" : registro.codigoExterno().strip(),
                registro.datos() == null ? null : normalizar(registro.datos()));
        revisar(limpio, v -> false);
        return limpio;
    }

    private void revisar(Object objeto, Predicate<ConstraintViolation<?>> ignorar) {
        Map<String, ConstraintViolation<?>> primeros = new LinkedHashMap<>();
        for (ConstraintViolation<?> v : validator.validate(objeto)) {
            if (ignorar.test(v)) continue;
            primeros.merge(campo(v), v, (a, b) -> prioridad(b) < prioridad(a) ? b : a);
        }
        if (primeros.isEmpty()) return;
        Map<String, String> errores = new LinkedHashMap<>();
        primeros.entrySet().stream().sorted(Map.Entry.comparingByKey(Comparator.comparingInt(ValidadorClienteImpl::orden)))
                .forEach(e -> errores.put(e.getKey(), e.getValue().getMessage()));
        throw new ValidacionException(errores);
    }

    private static ClienteRequest normalizar(ClienteRequest d) {
        return new ClienteRequest(limpio(d.nombre()), limpio(d.apellido()), limpio(d.correo()).toLowerCase(Locale.ROOT), limpio(d.telefono()));
    }

    private static String limpio(String valor) { return valor == null ? "" : valor.strip(); }

    private static String campo(ConstraintViolation<?> v) {
        String ultimo = "";
        for (Path.Node nodo : v.getPropertyPath()) ultimo = nodo.getName();
        return ultimo;
    }

    private static Class<? extends Annotation> tipo(ConstraintViolation<?> v) { return v.getConstraintDescriptor().getAnnotation().annotationType(); }

    private static int prioridad(ConstraintViolation<?> v) { return PRIORIDAD.indexOf(tipo(v)); }

    /** Los errores salen en el orden en que aparecen los campos en el formulario. */
    private static int orden(String campo) {
        int i = List.of("codigoExterno", "nombre", "apellido", "correo", "telefono").indexOf(campo);
        return i < 0 ? 99 : i;
    }
}
