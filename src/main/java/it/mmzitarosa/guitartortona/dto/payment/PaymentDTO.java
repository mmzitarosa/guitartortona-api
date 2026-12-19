package it.mmzitarosa.guitartortona.dto.payment;

import com.fasterxml.jackson.annotation.JsonFormat;
import it.mmzitarosa.guitartortona.dto.bank.BankDTO;
import it.mmzitarosa.guitartortona.dto.ledger.LedgerAlignmentDTO;
import it.mmzitarosa.guitartortona.entity.PaymentEntity;
import it.mmzitarosa.guitartortona.utils.Constant;
import it.mmzitarosa.guitartortona.utils.Constant.PaymentMethod;
import it.mmzitarosa.guitartortona.utils.Constant.PaymentStatus;
import it.mmzitarosa.guitartortona.utils.Constant.PaymentType;

import java.time.LocalDate;

public record PaymentDTO(
		Long id,
		/** Fattura della rata; assente per le scadenze manuali */
		Long invoiceId,
		/** "Fattura {fornitore} {numero}" oppure la descrizione della scadenza manuale */
		String description,
		/** Fornitore della fattura; assente per le scadenze manuali */
		String supplier,
		/** Numero, data e stato della fattura; assenti per le scadenze manuali */
		String invoiceNumber,
		@JsonFormat(pattern = "dd/MM/yyyy") LocalDate invoiceDate,
		Constant.Status invoiceStatus,
		@JsonFormat(pattern = "dd/MM/yyyy") LocalDate dueDate,
		@JsonFormat(pattern = "dd/MM/yyyy") LocalDate paymentDate,
		PaymentMethod paymentMethod,
		BankDTO bank,
		Double amount,
		String reason,
		PaymentType paymentType,
		String notes,
		PaymentStatus status,
		boolean archived,
		/** Riga di brogliaccio generata dalla conferma, se ancora esistente */
		Long ledgerEntryId,
		/** La riga di brogliaccio collegata è stata eliminata */
		boolean ledgerArchived,
		/** Differenza tra pagamento e riga collegata (solo admin, solo nel dettaglio) */
		LedgerAlignmentDTO ledgerAlignment
) {
	public static PaymentDTO of(PaymentEntity entity, LocalDate today) {
		return new PaymentDTO(
				entity.getId(),
				entity.isManual() ? null : entity.getInvoice().getId(),
				description(entity),
				entity.isManual() ? null : entity.getInvoice().getSupplier().getName(),
				entity.isManual() ? null : entity.getInvoice().getNumber(),
				entity.isManual() ? null : entity.getInvoice().getDate(),
				entity.isManual() ? null : entity.getInvoice().getStatus(),
				entity.getDueDate(),
				entity.getPaymentDate(),
				entity.getPaymentMethod(),
				entity.getBank() == null ? null : BankDTO.of(entity.getBank()),
				entity.getAmount(),
				entity.getReason(),
				entity.getPaymentType(),
				entity.getNotes(),
				entity.statusOn(today),
				entity.isArchived(),
				entity.getLedgerEntry() == null ? null : entity.getLedgerEntry().getId(),
				entity.getLedgerEntry() != null && entity.getLedgerEntry().isArchived(),
				null);
	}

	public PaymentDTO withLedgerAlignment(LedgerAlignmentDTO alignment) {
		return new PaymentDTO(id, invoiceId, description, supplier, invoiceNumber, invoiceDate, invoiceStatus, dueDate, paymentDate, paymentMethod, bank, amount,
				reason, paymentType, notes, status, archived, ledgerEntryId, ledgerArchived, alignment);
	}

	public static String description(PaymentEntity entity) {
		return entity.isManual() ? entity.getDescription()
				: "Fattura " + entity.getInvoice().getSupplier().getName() + " " + entity.getInvoice().getNumber();
	}
}
