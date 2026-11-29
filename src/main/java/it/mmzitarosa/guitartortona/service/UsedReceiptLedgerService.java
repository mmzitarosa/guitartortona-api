package it.mmzitarosa.guitartortona.service;

import it.mmzitarosa.guitartortona.dto.ledger.LedgerAlignmentDTO;
import it.mmzitarosa.guitartortona.entity.AuditLogEntity;
import it.mmzitarosa.guitartortona.entity.LedgerEntryEntity;
import it.mmzitarosa.guitartortona.entity.UsedReceiptEntity;
import it.mmzitarosa.guitartortona.exception.ConflictException;
import it.mmzitarosa.guitartortona.repository.AuditLogRepository;
import it.mmzitarosa.guitartortona.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Optional;

/**
 * Allineamento tra ricevuta dell'usato e riga di brogliaccio collegata: proposta, scelta dell'admin e relativo audit.
 */
@RequiredArgsConstructor
@Service @Transactional
public class UsedReceiptLedgerService {

	private static final String LEDGER_FIELD = "ledger";

	private final LedgerService ledgerService;
	private final AuditLogRepository auditLogRepository;
	private final CurrentUser currentUser;

	/**
	 * Porta la riga di brogliaccio ai valori della ricevuta, oppure la elimina se la ricevuta è eliminata.
	 */
	public void align(UsedReceiptEntity receipt) {
		LedgerAlignmentDTO alignment = pendingAlignment(receipt)
				.orElseThrow(() -> new ConflictException("USED_RECEIPT_LEDGER_ALIGNED", "Nothing to align for receipt: " + receipt.getId()));

		if (alignment.action() == LedgerAlignmentDTO.Action.ARCHIVE)
			ledgerService.archiveLedgerEntry(alignment.ledgerEntryId());
		else
			ledgerService.alignEntry(ledgerService.getLedgerEntry(alignment.ledgerEntryId()), receipt.getDate(), ledgerReason(receipt), receipt.getAmount());
		audit(receipt, AuditLogEntity.ALIGN, describe(alignment));
	}

	/**
	 * Lascia la riga di brogliaccio com'è; la scelta resta nell'audit.
	 */
	public void ignore(UsedReceiptEntity receipt) {
		LedgerAlignmentDTO alignment = pendingAlignment(receipt)
				.orElseThrow(() -> new ConflictException("USED_RECEIPT_LEDGER_ALIGNED", "Nothing to ignore for receipt: " + receipt.getId()));

		audit(receipt, AuditLogEntity.IGNORE, describe(alignment));
	}

	/**
	 * Eliminazione definitiva: se la riga collegata è ancora visibile l'admin deve scegliere ALIGN (la elimina) o IGNORE (la lascia).
	 */
	public void resolveOnDelete(UsedReceiptEntity receipt, UsedReceiptService.LedgerChoice choice) {
		Optional<LedgerEntryEntity> row = ledgerService.findByUsedReceipt(receipt.getId()).filter(e -> !e.isArchived());
		if (row.isEmpty())
			return;
		if (choice == null)
			throw new ConflictException("USED_RECEIPT_LEDGER_CHOICE_REQUIRED", "Choose what to do with the ledger entry of receipt: " + receipt.getId());
		if (choice == UsedReceiptService.LedgerChoice.ALIGN)
			ledgerService.archiveLedgerEntry(row.get().getId());
		audit(receipt, choice == UsedReceiptService.LedgerChoice.ALIGN ? AuditLogEntity.ALIGN : AuditLogEntity.IGNORE,
				"Ledger entry " + row.get().getId() + " on receipt deletion");
	}

	/**
	 * Helper: differenza tra ricevuta registrata e riga collegata. Non c'è nulla da proporre se la riga è già eliminata
	 * o se coincide con la ricevuta; una ricevuta eliminata propone di eliminare anche la riga.
	 */
	public Optional<LedgerAlignmentDTO> pendingAlignment(UsedReceiptEntity receipt) {
		if (!currentUser.isAdmin() || !receipt.isCompleted())
			return Optional.empty();
		return proposal(receipt).filter(alignment -> !alreadyIgnored(receipt, alignment));
	}

	/**
	 * Helper: una differenza già ignorata non viene riproposta finché la ricevuta o la riga non cambiano ancora
	 */
	private boolean alreadyIgnored(UsedReceiptEntity receipt, LedgerAlignmentDTO alignment) {
		return auditLogRepository.findFirstByEntityTypeAndEntityIdAndFieldOrderByIdDesc("UsedReceipt", receipt.getId(), LEDGER_FIELD)
				.filter(l -> AuditLogEntity.IGNORE.equals(l.getOperation()) && describe(alignment).equals(l.getNewValue()))
				.isPresent();
	}

	private Optional<LedgerAlignmentDTO> proposal(UsedReceiptEntity receipt) {
		return ledgerService.findByUsedReceipt(receipt.getId()).filter(e -> !e.isArchived()).flatMap(row -> {
			LedgerAlignmentDTO.Values current = new LedgerAlignmentDTO.Values(row.getDate(), row.getReason(), row.getAmount());
			if (receipt.isArchived())
				return Optional.of(new LedgerAlignmentDTO(row.getId(), LedgerAlignmentDTO.Action.ARCHIVE, current, null));
			LedgerAlignmentDTO.Values proposed = new LedgerAlignmentDTO.Values(receipt.getDate(), ledgerReason(receipt), receipt.getAmount());
			boolean same = Objects.equals(current.date(), proposed.date()) && Objects.equals(current.reason(), proposed.reason())
					&& current.amount() != null && proposed.amount() != null && Math.abs(current.amount() - proposed.amount()) < 0.005;
			return same ? Optional.empty() : Optional.of(new LedgerAlignmentDTO(row.getId(), LedgerAlignmentDTO.Action.UPDATE, current, proposed));
		});
	}

	public static String ledgerReason(UsedReceiptEntity receipt) {
		return receipt.getCustomerFullName() == null ? "" : receipt.getCustomerFullName();
	}

	private static String describe(LedgerAlignmentDTO alignment) {
		return "Ledger entry " + alignment.ledgerEntryId() + " " + alignment.action() + ": " + alignment.current() + " -> " + alignment.proposed();
	}

	/**
	 * Helper: la scelta sul brogliaccio è una decisione dell'utente, non una modifica di un campo: va nel registro di audit
	 */
	private void audit(UsedReceiptEntity receipt, String operation, String detail) {
		AuditLogEntity log = new AuditLogEntity();
		log.setCreatedDate(LocalDateTime.now());
		log.setUsername(currentUser.username());
		log.setEntityType("UsedReceipt");
		log.setEntityId(receipt.getId());
		log.setOperation(operation);
		log.setField(LEDGER_FIELD);
		log.setNewValue(detail);
		auditLogRepository.save(log);
	}

}
