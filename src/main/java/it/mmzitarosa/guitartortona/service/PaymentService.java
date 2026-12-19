package it.mmzitarosa.guitartortona.service;

import it.mmzitarosa.guitartortona.dto.PageDTO;
import it.mmzitarosa.guitartortona.dto.payment.*;
import it.mmzitarosa.guitartortona.entity.BankEntity;
import it.mmzitarosa.guitartortona.entity.IncomingInvoiceEntity;
import it.mmzitarosa.guitartortona.entity.LedgerEntryEntity;
import it.mmzitarosa.guitartortona.entity.PaymentEntity;
import it.mmzitarosa.guitartortona.exception.ConflictException;
import it.mmzitarosa.guitartortona.exception.NotFoundException;
import it.mmzitarosa.guitartortona.repository.IncomingInvoiceRepository;
import it.mmzitarosa.guitartortona.repository.PaymentRepository;
import it.mmzitarosa.guitartortona.security.CurrentUser;
import it.mmzitarosa.guitartortona.utils.Constant.PaymentMethod;
import it.mmzitarosa.guitartortona.utils.Constant.PaymentStatus;
import it.mmzitarosa.guitartortona.utils.Constant.PaymentType;
import it.mmzitarosa.guitartortona.utils.Constant.Status;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/**
 * Scadenze di pagamento: rate delle fatture in entrata e scadenze manuali (solo uscite).
 * La conferma di un pagamento genera nella stessa transazione una riga di brogliaccio; da quel momento
 * pagamento e riga sono indipendenti (modificare o eliminare la riga non cambia il pagamento).
 */
@RequiredArgsConstructor
@Service @Transactional
public class PaymentService {

	private static final int SUMMARY_ITEMS = 5;

	private final PaymentRepository repository;
	private final IncomingInvoiceRepository invoiceRepository;
	private final LedgerService ledgerService;
	private final BankService bankService;
	private final PaymentLedgerService ledgerAlignment;
	private final CurrentUser currentUser;

	/**
	 * GET /payments
	 * Scadenziario per scadenza più vicina: di default solo le rimanenti
	 */
	@Transactional(readOnly = true) public PageDTO<PaymentDTO> getPayments(boolean includePaid, int page, int size) {
		LocalDate today = LocalDate.now();
		return PageDTO.of(repository.findDeadlines(includePaid, Status.COMPLETED, PageRequest.of(page, size))
				.map(payment -> PaymentDTO.of(payment, today)));
	}

	/**
	 * GET /payment/{id}
	 */
	@Transactional(readOnly = true) public PaymentDTO getPaymentDetail(long id) {
		return toDTO(getPayment(id));
	}

	/**
	 * GET /payments/summary
	 */
	@Transactional(readOnly = true) public PaymentSummaryDTO getSummary() {
		LocalDate today = LocalDate.now();
		List<PaymentEntity> unpaid = repository.findUnpaidUntil(today.plusDays(PaymentEntity.DUE_SOON_DAYS), Status.COMPLETED).stream()
				.sorted(java.util.Comparator.comparing(PaymentEntity::getDueDate).thenComparing(PaymentEntity::getId))
				.toList();
		List<PaymentEntity> overdue = unpaid.stream().filter(p -> p.statusOn(today) == PaymentStatus.OVERDUE).toList();
		List<PaymentEntity> dueSoon = unpaid.stream().filter(p -> p.statusOn(today) == PaymentStatus.DUE_SOON).toList();
		return new PaymentSummaryDTO(overdue.size(), total(overdue), dueSoon.size(), total(dueSoon),
				unpaid.stream().limit(SUMMARY_ITEMS).map(p -> PaymentDTO.of(p, today)).toList());
	}

	/**
	 * GET /archive/payments (solo admin): scadenze manuali eliminate
	 */
	@Transactional(readOnly = true) public List<PaymentDTO> getArchivedPayments() {
		if (!currentUser.isAdmin())
			return List.of();
		LocalDate today = LocalDate.now();
		return repository.findAllByInvoiceIsNullAndArchivedTrueOrderByArchivedDateDesc().stream()
				.map(payment -> PaymentDTO.of(payment, today))
				.toList();
	}

	/**
	 * POST /incomingInvoice/{id}/payment
	 */
	public PaymentDTO createInvoicePayment(long invoiceId, InvoicePaymentInput input) {
		IncomingInvoiceEntity invoice = invoiceRepository.findById(invoiceId)
				.filter(i -> !i.isArchived() || currentUser.isAdmin())
				.orElseThrow(() -> new NotFoundException("INVOICE_NOT_FOUND", "Invoice not found: " + invoiceId));
		if (invoice.isArchived())
			throw new ConflictException("INVOICE_ARCHIVED", "Archived invoice cannot have new payments: " + invoiceId);

		ensureInvoiceInstallmentsEditable(invoice);
		PaymentEntity payment = new PaymentEntity();
		payment.setInvoice(invoice);
		ensureWithinInvoiceTotal(invoice, null, input.amount());
		fill(payment, input.dueDate(), input.paymentMethod(), input.bankId(), input.amount());
		return toDTO(repository.save(payment));
	}

	/**
	 * PUT /payment/{id}: rata di fattura
	 */
	public PaymentDTO updateInvoicePayment(long id, InvoicePaymentInput input) {
		PaymentEntity payment = getEditablePayment(id);
		if (payment.isManual())
			throw new ConflictException("PAYMENT_NOT_INVOICE", "Payment is not an invoice installment: " + id);
		ensureInvoiceInstallmentsEditable(payment.getInvoice());
		ensureWithinInvoiceTotal(payment.getInvoice(), payment.getId(), input.amount());

		fill(payment, input.dueDate(), input.paymentMethod(), input.bankId(), input.amount());
		return toDTO(repository.save(payment));
	}

	/**
	 * POST /payment: scadenza manuale
	 */
	public PaymentDTO createManualPayment(ManualPaymentInput input) {
		PaymentEntity payment = new PaymentEntity();
		fillManual(payment, input);
		return toDTO(repository.save(payment));
	}

	/**
	 * PUT /payment/manual/{id}
	 */
	public PaymentDTO updateManualPayment(long id, ManualPaymentInput input) {
		PaymentEntity payment = getEditablePayment(id);
		if (!payment.isManual())
			throw new ConflictException("PAYMENT_NOT_MANUAL", "Payment is not a manual deadline: " + id);

		fillManual(payment, input);
		return toDTO(repository.save(payment));
	}

	/**
	 * PATCH /payment/{id}/confirm
	 * Registra il pagamento e crea la riga di brogliaccio: da confermare per le rate di fattura, già completata per le scadenze manuali.
	 * S/A delle rate si calcola ora e non cambia più.
	 */
	public PaymentDTO confirmPayment(long id, ConfirmPaymentInput input) {
		PaymentEntity payment = getPayment(id);
		if (payment.isArchived())
			throw new ConflictException("PAYMENT_ARCHIVED", "Archived payment cannot be confirmed: " + id);
		if (payment.isPaid())
			throw new ConflictException("PAYMENT_ALREADY_PAID", "Payment is already confirmed: " + id);
		if (!payment.isManual() && !payment.getInvoice().isCompleted())
			throw new ConflictException("INVOICE_NOT_COMPLETED", "Payments of a draft invoice cannot be confirmed: " + id);

		BankEntity bank = bankFor(input.paymentMethod(), input.bankId());
		payment.setPaymentDate(input.paymentDate());
		payment.setPaymentMethod(input.paymentMethod());
		payment.setBank(bank);
		if (input.notes() != null && !input.notes().isBlank())
			payment.setNotes(input.notes());
		if (!payment.isManual())
			payment.setPaymentType(otherUnpaid(payment) ? PaymentType.DEPOSIT : PaymentType.BALANCE);

		payment.setLedgerEntry(ledgerService.createPaymentEntry(
				input.paymentDate(),
				payment.isManual() ? payment.getDescription() : "Pagato fatt. " + payment.getInvoice().getSupplier().getName(),
				payment.isManual() ? payment.getReason() : "",
				payment.getPaymentMethod(), bank, payment.getPaymentType(), payment.getAmount(), payment.getNotes(),
				payment.isManual() ? Status.COMPLETED : Status.PENDING));
		return toDTO(repository.save(payment));
	}

	/**
	 * PATCH /payment/{id}/unconfirm (solo admin)
	 * La rata torna da pagare e la riga di brogliaccio collegata viene eliminata.
	 */
	public PaymentDTO unconfirmPayment(long id) {
		PaymentEntity payment = getPayment(id);
		if (!payment.isPaid())
			throw new ConflictException("PAYMENT_NOT_PAID", "Only confirmed payments can be reverted: " + id);

		LedgerEntryEntity ledgerEntry = payment.getLedgerEntry();
		payment.setPaymentDate(null);
		payment.setLedgerEntry(null);
		if (!payment.isManual())
			payment.setPaymentType(null);
		repository.saveAndFlush(payment);
		if (ledgerEntry != null)
			ledgerService.deleteGeneratedEntry(ledgerEntry);
		return toDTO(payment);
	}

	/**
	 * DELETE /payment/{id}
	 * Rata non pagata di una fattura; una scadenza manuale si elimina solo dopo averla archiviata (solo admin).
	 */
	public void deletePayment(long id) {
		PaymentEntity payment = getPayment(id);
		if (payment.isManual()) {
			if (!payment.isArchived() || !currentUser.isAdmin())
				throw new ConflictException("PAYMENT_NOT_ARCHIVED", "Only archived manual deadlines can be permanently deleted: " + id);
		} else if (payment.isPaid() || payment.isArchived()) {
			throw new ConflictException("PAYMENT_NOT_DELETABLE", "Only unpaid installments of active invoices can be deleted: " + id);
		} else {
			ensureInvoiceInstallmentsEditable(payment.getInvoice());
		}
		repository.delete(payment);
	}

	/**
	 * PATCH /payment/{id}/archive: eliminazione apparente delle sole scadenze manuali (le rate seguono la fattura)
	 */
	public void archivePayment(long id) {
		PaymentEntity payment = getPayment(id);
		if (!payment.isManual())
			throw new ConflictException("PAYMENT_NOT_MANUAL", "Installments follow their invoice: " + id);
		if (payment.isPaid() && !currentUser.isAdmin())
			throw new ConflictException("PAYMENT_NOT_EDITABLE", "Confirmed payments can be deleted only by admins: " + id);
		payment.setArchived(true);
		repository.save(payment);
	}

	/**
	 * PATCH /payment/{id}/ledger/align (solo admin): la riga di brogliaccio prende i valori del pagamento
	 */
	public PaymentDTO alignLedger(long id) {
		PaymentEntity payment = getPayment(id);
		ledgerAlignment.align(payment);
		return toDTO(payment);
	}

	/**
	 * PATCH /payment/{id}/ledger/ignore (solo admin): la riga di brogliaccio resta com'è
	 */
	public PaymentDTO ignoreLedger(long id) {
		PaymentEntity payment = getPayment(id);
		ledgerAlignment.ignore(payment);
		return toDTO(payment);
	}

	/**
	 * PATCH /payment/{id}/restore (solo admin)
	 */
	public PaymentDTO restorePayment(long id) {
		PaymentEntity payment = getPayment(id);
		if (!payment.isManual())
			throw new ConflictException("PAYMENT_NOT_MANUAL", "Installments follow their invoice: " + id);
		payment.setArchived(false);
		return toDTO(repository.save(payment));
	}

	/**
	 * Helper: archiviando o ripristinando una fattura le sue scadenze seguono lo stesso flag
	 */
	protected void followInvoice(long invoiceId, boolean archived) {
		repository.findAllByInvoiceIdOrderByDueDateAscIdAsc(invoiceId).forEach(payment -> payment.setArchived(archived));
	}

	/** Le rate di una fattura confermata le gestisce solo l'admin; l'operatore solo finché è in bozza */
	private void ensureInvoiceInstallmentsEditable(IncomingInvoiceEntity invoice) {
		if (!invoice.isDraft() && !currentUser.isAdmin())
			throw new ConflictException("INVOICE_NOT_DRAFT", "Installments of a confirmed invoice can be changed only by admins: " + invoice.getId());
	}

	/** Le rate di una fattura non possono superarne il totale */
	private void ensureWithinInvoiceTotal(IncomingInvoiceEntity invoice, Long excludedId, Double amount) {
		if (invoice.getAmount() == null || amount == null)
			return;
		double others = repository.findAllByInvoiceIdOrderByDueDateAscIdAsc(invoice.getId()).stream()
				.filter(p -> !p.isArchived() && !p.getId().equals(excludedId))
				.mapToDouble(p -> p.getAmount() == null ? 0 : p.getAmount())
				.sum();
		if (others + amount > invoice.getAmount() + 0.005)
			throw new ConflictException("PAYMENTS_EXCEED_INVOICE", "Installments exceed the invoice total: " + invoice.getId());
	}

	private boolean otherUnpaid(PaymentEntity payment) {
		return repository.findAllByInvoiceIdOrderByDueDateAscIdAsc(payment.getInvoice().getId()).stream()
				.anyMatch(other -> !other.getId().equals(payment.getId()) && !other.isPaid() && !other.isArchived());
	}

	private void fill(PaymentEntity payment, LocalDate dueDate, PaymentMethod method, Long bankId, Double amount) {
		payment.setDueDate(dueDate);
		payment.setPaymentMethod(method);
		payment.setBank(bankFor(method, bankId));
		payment.setAmount(amount);
	}

	private void fillManual(PaymentEntity payment, ManualPaymentInput input) {
		fill(payment, input.dueDate(), input.paymentMethod(), input.bankId(), input.amount());
		payment.setDescription(input.description());
		payment.setReason(input.reason());
		payment.setPaymentType(input.paymentType());
		payment.setNotes(input.notes());
	}

	/** Con metodo banca la banca è obbligatoria, con i contanti non c'è */
	private BankEntity bankFor(PaymentMethod method, Long bankId) {
		if (method != PaymentMethod.BANK)
			return null;
		if (bankId == null)
			throw new ConflictException("BANK_REQUIRED", "Bank is mandatory when the payment method is bank");
		return bankService.getBank(bankId);
	}

	/** Non archiviata; una rata già pagata è modificabile solo dagli admin */
	private PaymentEntity getEditablePayment(long id) {
		PaymentEntity payment = getPayment(id);
		if (payment.isArchived() || (payment.isPaid() && !currentUser.isAdmin()))
			throw new ConflictException("PAYMENT_NOT_EDITABLE", "Payment is not editable: " + id);
		return payment;
	}

	/** Le archiviate sono visibili solo agli admin */
	private PaymentEntity getPayment(long id) {
		return repository.findById(id)
				.filter(p -> !p.isArchived() || currentUser.isAdmin())
				.orElseThrow(() -> new NotFoundException("PAYMENT_NOT_FOUND", "Payment not found: " + id));
	}

	private PaymentDTO toDTO(PaymentEntity payment) {
		return PaymentDTO.of(payment, LocalDate.now()).withLedgerAlignment(ledgerAlignment.pendingAlignment(payment).orElse(null));
	}

	private static double total(List<PaymentEntity> payments) {
		return payments.stream().mapToDouble(PaymentEntity::getAmount).sum();
	}

}
