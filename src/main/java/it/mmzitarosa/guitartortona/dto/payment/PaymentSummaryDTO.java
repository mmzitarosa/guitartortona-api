package it.mmzitarosa.guitartortona.dto.payment;

import java.util.List;

/** Riepilogo per la home: scadenze scadute e in scadenza (entro 7 giorni), con le più vicine */
public record PaymentSummaryDTO(
		int overdueCount,
		double overdueAmount,
		int dueSoonCount,
		double dueSoonAmount,
		List<PaymentDTO> next
) {
}
