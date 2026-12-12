package ec.edu.naviwired.cliente.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Un cliente que envía un sistema externo: el código con el que ese sistema lo conoce más los mismos datos de ClienteRequest. */
public record ClienteExternoRequest(
        @NotBlank(message = "El código externo es obligatorio")
        @Size(max = 40, message = "El código externo admite hasta 40 caracteres")
        @Pattern(regexp = "[A-Za-z0-9._-]*", message = "El código externo solo admite letras, números, punto, guion y guion bajo") String codigoExterno,
        @NotNull(message = "Los datos del cliente son obligatorios") @Valid ClienteRequest datos) {}
