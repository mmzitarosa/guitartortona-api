package it.mmzitarosa.guitartortona.entity;

import it.mmzitarosa.guitartortona.utils.Constant.PaymentMethod;
import it.mmzitarosa.guitartortona.utils.Constant.PaymentStatus;
import it.mmzitarosa.guitartortona.utils.Constant.PaymentType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Scadenza di pagamento: rata di una fattura in entrata oppure scadenza manuale (senza fattura, solo uscite).
 */
@Entity @Getter @Setter
@Table(name = "payment")
public class PaymentEntity extends DateEntity {

	/** Giorni prima della scadenza in cui il pagamento risulta "in scadenza" */
	public static final int DUE_SOON_DAYS = 7;

	@ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "invoice_id") private IncomingInvoiceEntity invoice;
	@Column(name = "due_date") private LocalDate dueDate;
	@Column(name = "payment_date") private LocalDate paymentDate;
	@Enumerated(EnumType.ORDINAL) @Column(name = "payment_method") private PaymentMethod paymentMethod;
	@ManyToOne @JoinColumn(name = "bank_id") private BankEntity bank;
	private Double amount;
	/** Solo scadenze manuali: per le rate la descrizione deriva da fornitore e numero della fattura */
	private String description;
	private String reason;
	/** Solo scadenze manuali: per le rate viene calcolato alla conferma */
	@Enumerated(EnumType.ORDINAL) @Column(name = "payment_type") private PaymentType paymentType;
	private String notes;
	/** Riga di brogliaccio generata alla conferma; se la riga viene eliminata il pagamento non cambia */
	@OneToOne @JoinColumn(name = "ledger_entry_id") private LedgerEntryEntity ledgerEntry;
	private boolean archived;
	@Column(name = "archived_date") private LocalDateTime archivedDate;

	@PreUpdate @Override protected void onUpdate() {
		super.onUpdate();
		if (!archived)
			archivedDate = null;
		else if (archivedDate == null)
			archivedDate = updatedDate;
	}

	public boolean isPaid() {
		return paymentDate != null;
	}

	public boolean isManual() {
		return invoice == null;
	}

	public PaymentStatus statusOn(LocalDate today) {
		if (isPaid())
			return PaymentStatus.PAID;
		if (dueDate.isBefore(today))
			return PaymentStatus.OVERDUE;
		return dueDate.isAfter(today.plusDays(DUE_SOON_DAYS)) ? PaymentStatus.TO_PAY : PaymentStatus.DUE_SOON;
	}

}
