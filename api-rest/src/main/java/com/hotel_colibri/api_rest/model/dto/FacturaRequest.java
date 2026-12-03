package com.hotel_colibri.api_rest.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

/** Solicitud de factura. El formato del RFC lo valida el servicio de pagos (Client.RfcInvalido). */
public record FacturaRequest(
        @Schema(example = "XAXX010101000")
        @NotBlank(message = "es obligatorio")
        String rfc,

        @Schema(example = "Público en general")
        @NotBlank(message = "es obligatoria")
        String razonSocial) {
}
