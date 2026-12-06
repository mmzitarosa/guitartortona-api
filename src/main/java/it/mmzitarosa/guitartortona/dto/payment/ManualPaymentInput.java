package it.mmzitarosa.guitartortona.dto.payment;

import com.fasterxml.jackson.annotation.JsonFormat;
import it.mmzitarosa.guitartortona.utils.Constant.PaymentMethod;
import it.mmzitarosa.guitartortona.utils.Constant.PaymentType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record ManualPaymentInput(
		@NotNull(message = "Due date is mandatory") @JsonFormat(pattern = "dd/MM/yyyy") LocalDate dueDate,
		@NotEmpty(message = "Description is mandatory")
		@Size(max = 255, message = "Description must be at most 255 characters") String description,
		@Size(max = 100, message = "Reason must be at most 100 characters") String reason,
		@NotNull(message = "Payment type is mandatory") PaymentType paymentType,
		@NotNull(message = "Payment method is mandatory") PaymentMethod paymentMethod,
		Long bankId,
		@NotNull(message = "Amount is mandatory")
		@DecimalMin(value = "0.0", inclusive = false, message = "Amount must be greater than zero") Double amount,
		@Size(max = 255, message = "Notes must be at most 255 characters") String notes
) {
}
