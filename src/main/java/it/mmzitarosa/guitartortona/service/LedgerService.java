package it.mmzitarosa.guitartortona.service;

import it.mmzitarosa.guitartortona.exception.ConflictException;
import it.mmzitarosa.guitartortona.exception.NotFoundException;

import it.mmzitarosa.guitartortona.dto.ledger.CreateLedgerEntryDTO;
import it.mmzitarosa.guitartortona.dto.ledger.LedgerEntryDTO;
import it.mmzitarosa.guitartortona.dto.ledger.LedgerEntryLightDTO;
import it.mmzitarosa.guitartortona.entity.BankEntity;
import it.mmzitarosa.guitartortona.entity.LedgerEntryEntity;
import it.mmzitarosa.guitartortona.repository.LedgerRepository;
import it.mmzitarosa.guitartortona.repository.PaymentRepository;
import it.mmzitarosa.guitartortona.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static it.mmzitarosa.guitartortona.utils.Constant.MovementType;
import static it.mmzitarosa.guitartortona.utils.Constant.PaymentMethod;
import static it.mmzitarosa.guitartortona.utils.Constant.PaymentType;
import static it.mmzitarosa.guitartortona.utils.Constant.Status;

@RequiredArgsConstructor
@Service @Transactional
public class LedgerService {

	/* == CONSTANTS == */
	private final LedgerRepository repository;
	private final PaymentRepository paymentRepository;
	private final BankService bankService;
	private final CurrentUser currentUser;


	public LedgerEntryDTO createLedgerEntry(CreateLedgerEntryDTO input) {
		// Trova bank
		BankEntity bank = input.getBankId()!= null ? bankService.getBank(input.getBankId()) : null;

		// Converto il DTO in oggetto
		LedgerEntryEntity ledgerEntry = new LedgerEntryEntity();
		ledgerEntry.setDate(input.getDate());
		ledgerEntry.setInvoiceNumber(input.getInvoiceNumber());
		ledgerEntry.setInvoiceDate(input.getInvoiceDate());
		ledgerEntry.setDescription(input.getDescription());
		ledgerEntry.setReason(input.getReason());
		ledgerEntry.setPaymentMethod(input.getPaymentMethod());
		ledgerEntry.setBank(bank);
		ledgerEntry.setPaymentType(input.getPaymentType());
		ledgerEntry.setReceiptNumber(input.getReceiptNumber());
		ledgerEntry.setMovementType(input.getMovementType());
		ledgerEntry.setAmount(input.getAmount());
		ledgerEntry.setNotes(input.getNotes());

		// Una riga inserita a mano è già verificata da chi la scrive, quindi nasce COMPLETED;
		// solo le righe generate da altri documenti (vedi createAutoEntry) restano PENDING finché non vengono controllate
		ledgerEntry.setStatus(Status.COMPLETED);
		// Salvo record su DB
		ledgerEntry = repository.save(ledgerEntry);
		// Converto l'entity del record in DTO
		return LedgerEntryDTO.of(ledgerEntry);
	}

	/**
	 * Helper: riga di brogliaccio generata automaticamente da un altro documento (resta PENDING finché non viene verificata)
	 */
	protected void createAutoEntry(LocalDate date, String invoiceNumber, LocalDate invoiceDate, String description, String reason,
								   PaymentMethod paymentMethod, MovementType movementType, Double amount, Long usedReceiptId) {
		LedgerEntryEntity ledgerEntry = new LedgerEntryEntity();
		ledgerEntry.setDate(date);
		ledgerEntry.setInvoiceNumber(invoiceNumber);
		ledgerEntry.setInvoiceDate(invoiceDate);
		ledgerEntry.setDescription(description);
		ledgerEntry.setReason(reason);
		ledgerEntry.setPaymentMethod(paymentMethod);
		ledgerEntry.setMovementType(movementType);
		ledgerEntry.setAmount(amount);
		ledgerEntry.setUsedReceiptId(usedReceiptId);
		ledgerEntry.setStatus(Status.PENDING);
		repository.save(ledgerEntry);
	}

	/**
	 * Helper: riga di uscita generata dalla conferma di un pagamento
	 */
	protected LedgerEntryEntity createPaymentEntry(LocalDate date, String description, String reason, PaymentMethod paymentMethod, BankEntity bank,
												   PaymentType paymentType, Double amount, String notes, Status status) {
		LedgerEntryEntity ledgerEntry = new LedgerEntryEntity();
		ledgerEntry.setDate(date);
		ledgerEntry.setDescription(description);
		ledgerEntry.setReason(reason);
		ledgerEntry.setPaymentMethod(paymentMethod);
		ledgerEntry.setBank(bank);
		ledgerEntry.setPaymentType(paymentType);
		ledgerEntry.setMovementType(MovementType.EXPENSE);
		ledgerEntry.setAmount(amount);
		ledgerEntry.setNotes(notes);
		ledgerEntry.setStatus(status);
		return repository.save(ledgerEntry);
	}

	/**
	 * Helper: eliminazione fisica della riga generata da un pagamento annullato
	 */
	protected void deleteGeneratedEntry(LedgerEntryEntity ledgerEntry) {
		repository.delete(ledgerEntry);
	}

	/**
	 * Helper: riga generata da una ricevuta dell'usato (anche se archiviata: l'admin la vede, gli altri no)
	 */
	protected Optional<LedgerEntryEntity> findByUsedReceipt(long usedReceiptId) {
		return repository.findByUsedReceiptId(usedReceiptId).filter(e -> !e.isArchived() || currentUser.isAdmin());
	}

	/**
	 * Helper: porta la riga ai valori della ricevuta da cui nasce
	 */
	protected void alignEntry(LedgerEntryEntity ledgerEntry, LocalDate date, String reason, Double amount) {
		ledgerEntry.setDate(date);
		ledgerEntry.setInvoiceDate(date);
		ledgerEntry.setReason(reason);
		ledgerEntry.setAmount(amount);
		repository.save(ledgerEntry);
	}

	/**
	 * Helper: porta la riga ai valori del pagamento da cui nasce
	 */
	protected void alignPaymentEntry(LedgerEntryEntity ledgerEntry, LocalDate date, PaymentMethod paymentMethod, BankEntity bank, Double amount) {
		ledgerEntry.setDate(date);
		ledgerEntry.setPaymentMethod(paymentMethod);
		ledgerEntry.setBank(bank);
		ledgerEntry.setAmount(amount);
		repository.save(ledgerEntry);
	}

	public LedgerEntryDTO readLedgerEntry(long id) {
		LedgerEntryDTO dto = LedgerEntryDTO.of(getLedgerEntry(id));
		paymentRepository.findByLedgerEntryId(id).ifPresent(payment -> dto.setPaymentId(payment.getId()));
		return dto;
	}

	/** Le righe archiviate sono visibili solo agli admin; lo stato è un filtro facoltativo */
	public List<LedgerEntryLightDTO> readLedger(int year, boolean archived, Status status, Sort sort) {
		if (archived && !currentUser.isAdmin())
			return List.of();
		return repository.findAllByDateGreaterThanEqualAndArchived(LocalDate.of(year, 1, 1), archived, sort).stream()
				.filter(e -> status == null || e.getStatus() == status)
				.map(LedgerEntryLightDTO::of).toList();
	}

	public LedgerEntryDTO updateLedgerEntry(long id, CreateLedgerEntryDTO input) {
		LedgerEntryEntity ledgerEntry = getEditableLedgerEntry(id);

		// Trova bank
		BankEntity bank = input.getBankId()!= null ? bankService.getBank(input.getBankId()) : null;

		// Converto il DTO in oggetto
		ledgerEntry.setDate(input.getDate());
		ledgerEntry.setInvoiceNumber(input.getInvoiceNumber());
		ledgerEntry.setInvoiceDate(input.getInvoiceDate());
		ledgerEntry.setDescription(input.getDescription());
		ledgerEntry.setReason(input.getReason());
		ledgerEntry.setPaymentMethod(input.getPaymentMethod());
		ledgerEntry.setBank(bank);
		ledgerEntry.setPaymentType(input.getPaymentType());
		ledgerEntry.setReceiptNumber(input.getReceiptNumber());
		ledgerEntry.setMovementType(input.getMovementType());
		ledgerEntry.setAmount(input.getAmount());
		ledgerEntry.setNotes(input.getNotes());

		// Salvo record su DB
		ledgerEntry = repository.save(ledgerEntry);
		// Converto l'entity del record in DTO
		return LedgerEntryDTO.of(ledgerEntry);
	}

	/**
	 * PATCH /ledgerEntry/{id}/confirm
	 * PENDING -> COMPLETED: la riga generata da un altro documento è stata verificata.
	 */
	public LedgerEntryDTO confirmLedgerEntry(long id) {
		LedgerEntryEntity ledgerEntry = getLedgerEntry(id);
		if (ledgerEntry.isArchived() || !ledgerEntry.isPending())
			throw new ConflictException("LEDGER_ENTRY_NOT_PENDING", "Only pending ledger entries can be confirmed: " + id);
		ledgerEntry.setStatus(Status.COMPLETED);
		return LedgerEntryDTO.of(repository.save(ledgerEntry));
	}

	/**
	 * PATCH /ledgerEntry/{id}/archive
	 * Eliminazione apparente, consentita su qualsiasi riga: lo stato non cambia, quindi il ripristino la riporta com'era.
	 */
	public void archiveLedgerEntry(long id) {
		LedgerEntryEntity ledgerEntry = getLedgerEntry(id);
		if (ledgerEntry.isArchived())
			return;
		ledgerEntry.setArchived(true);
		repository.save(ledgerEntry);
	}

	/**
	 * PATCH /ledgerEntry/{id}/restore (solo admin)
	 */
	public LedgerEntryDTO restoreLedgerEntry(long id) {
		LedgerEntryEntity ledgerEntry = getLedgerEntry(id);
		if (ledgerEntry.isArchived()) {
			ledgerEntry.setArchived(false);
			ledgerEntry = repository.save(ledgerEntry);
		}
		return LedgerEntryDTO.of(ledgerEntry);
	}

	/**
	 * DELETE /ledgerEntry/{id} (solo admin)
	 * Cancellazione fisica, ammessa solo per righe già archiviate.
	 */
	public void deleteLedgerEntry(long id) {
		LedgerEntryEntity ledgerEntry = getLedgerEntry(id);
		if (!ledgerEntry.isArchived())
			throw new ConflictException("LEDGER_ENTRY_NOT_ARCHIVED", "Only archived ledger entries can be permanently deleted: " + id);
		repository.delete(ledgerEntry);
	}

	/**
	 * Helper: riga non archiviata, quindi modificabile
	 */
	protected LedgerEntryEntity getEditableLedgerEntry(long id) {
		LedgerEntryEntity ledgerEntry = getLedgerEntry(id);
		if (ledgerEntry.isArchived())
			throw new ConflictException("LEDGER_ENTRY_NOT_EDITABLE", "Ledger entry is not editable: " + id);
		return ledgerEntry;
	}

	/**
	 * Helper: recupera la riga. Le archiviate sono visibili solo agli admin.
	 */
	protected LedgerEntryEntity getLedgerEntry(long id) {
		return repository.findById(id)
				.filter(e -> !e.isArchived() || currentUser.isAdmin())
				.orElseThrow(() -> new NotFoundException("LEDGER_ENTRY_NOT_FOUND", "LedgerEntry not found"));
	}

}
