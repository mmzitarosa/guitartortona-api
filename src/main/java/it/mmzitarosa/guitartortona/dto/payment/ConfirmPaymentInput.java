package it.mmzitarosa.guitartortona.dto.payment;

import com.fasterxml.jackson.annotation.JsonFormat;
import it.mmzitarosa.guitartortona.utils.Constant.PaymentMethod;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record ConfirmPaymentInput(
		@NotNull(message = "Payment date is mandatory") @JsonFormat(pattern = "dd/MM/yyyy") LocalDate paymentDate,
		@NotNull(message = "Payment method is mandatory") PaymentMethod paymentMethod,
		Long bankId,
		@Size(max = 255, message = "Notes must be at most 255 characters") String notes
) {
}
