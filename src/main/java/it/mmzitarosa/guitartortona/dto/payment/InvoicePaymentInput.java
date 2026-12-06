package it.mmzitarosa.guitartortona.dto.payment;

import com.fasterxml.jackson.annotation.JsonFormat;
import it.mmzitarosa.guitartortona.utils.Constant.PaymentMethod;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

public record InvoicePaymentInput(
		@NotNull(message = "Due date is mandatory") @JsonFormat(pattern = "dd/MM/yyyy") LocalDate dueDate,
		@NotNull(message = "Payment method is mandatory") PaymentMethod paymentMethod,
		Long bankId,
		@NotNull(message = "Amount is mandatory")
		@DecimalMin(value = "0.0", inclusive = false, message = "Amount must be greater than zero") Double amount
) {
}
