package it.mmzitarosa.guitartortona.service;

import it.mmzitarosa.guitartortona.dto.ledger.LedgerAlignmentDTO;
import it.mmzitarosa.guitartortona.entity.AuditLogEntity;
import it.mmzitarosa.guitartortona.entity.BankEntity;
import it.mmzitarosa.guitartortona.entity.LedgerEntryEntity;
import it.mmzitarosa.guitartortona.entity.PaymentEntity;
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
 * Allineamento tra pagamento confermato e riga di brogliaccio generata: proposta, scelta dell'admin e relativo audit.
 */
@RequiredArgsConstructor
@Service @Transactional
public class PaymentLedgerService {

	private static final String LEDGER_FIELD = "ledger";

	private final LedgerService ledgerService;
	private final AuditLogRepository auditLogRepository;
	private final CurrentUser currentUser;

	/**
	 * Porta la riga di brogliaccio ai valori del pagamento.
	 */
	public void align(PaymentEntity payment) {
		LedgerAlignmentDTO alignment = pendingAlignment(payment)
				.orElseThrow(() -> new ConflictException("PAYMENT_LEDGER_ALIGNED", "Nothing to align for payment: " + payment.getId()));

		ledgerService.alignPaymentEntry(payment.getLedgerEntry(), payment.getPaymentDate(), payment.getPaymentMethod(), payment.getBank(), payment.getAmount());
		audit(payment, AuditLogEntity.ALIGN, describe(alignment));
	}

	/**
	 * Lascia la riga di brogliaccio com'è; la scelta resta nell'audit.
	 */
	public void ignore(PaymentEntity payment) {
		LedgerAlignmentDTO alignment = pendingAlignment(payment)
				.orElseThrow(() -> new ConflictException("PAYMENT_LEDGER_ALIGNED", "Nothing to ignore for payment: " + payment.getId()));

		audit(payment, AuditLogEntity.IGNORE, describe(alignment));
	}

	/**
	 * Helper: differenza tra pagamento confermato e riga collegata. Nulla da proporre se non è pagato, se la riga è eliminata
	 * o se coincide; una differenza già ignorata non viene riproposta finché pagamento o riga non cambiano ancora.
	 */
	public Optional<LedgerAlignmentDTO> pendingAlignment(PaymentEntity payment) {
		LedgerEntryEntity row = payment.getLedgerEntry();
		if (!currentUser.isAdmin() || !payment.isPaid() || payment.isArchived() || row == null || row.isArchived())
			return Optional.empty();

		LedgerAlignmentDTO.Values current = values(row.getDate(), row.getReason(), row.getAmount(), row.getPaymentMethod(), row.getBank());
		LedgerAlignmentDTO.Values proposed = values(payment.getPaymentDate(), row.getReason(), payment.getAmount(), payment.getPaymentMethod(), payment.getBank());
		boolean same = Objects.equals(current.date(), proposed.date()) && Objects.equals(current.paymentMethod(), proposed.paymentMethod())
				&& Objects.equals(current.bank(), proposed.bank())
				&& current.amount() != null && proposed.amount() != null && Math.abs(current.amount() - proposed.amount()) < 0.005;
		if (same)
			return Optional.empty();

		LedgerAlignmentDTO alignment = new LedgerAlignmentDTO(row.getId(), LedgerAlignmentDTO.Action.UPDATE, current, proposed);
		return alreadyIgnored(payment, alignment) ? Optional.empty() : Optional.of(alignment);
	}

	private boolean alreadyIgnored(PaymentEntity payment, LedgerAlignmentDTO alignment) {
		return auditLogRepository.findFirstByEntityTypeAndEntityIdAndFieldOrderByIdDesc("Payment", payment.getId(), LEDGER_FIELD)
				.filter(l -> AuditLogEntity.IGNORE.equals(l.getOperation()) && describe(alignment).equals(l.getNewValue()))
				.isPresent();
	}

	private static LedgerAlignmentDTO.Values values(java.time.LocalDate date, String reason, Double amount,
													it.mmzitarosa.guitartortona.utils.Constant.PaymentMethod method, BankEntity bank) {
		return new LedgerAlignmentDTO.Values(date, reason, amount, method == null ? null : method.name(), bank == null ? null : bank.getName());
	}

	private static String describe(LedgerAlignmentDTO alignment) {
		return "Ledger entry " + alignment.ledgerEntryId() + " " + alignment.action() + ": " + alignment.current() + " -> " + alignment.proposed();
	}

	private void audit(PaymentEntity payment, String operation, String detail) {
		AuditLogEntity log = new AuditLogEntity();
		log.setCreatedDate(LocalDateTime.now());
		log.setUsername(currentUser.username());
		log.setEntityType("Payment");
		log.setEntityId(payment.getId());
		log.setOperation(operation);
		log.setField(LEDGER_FIELD);
		log.setNewValue(detail);
		auditLogRepository.save(log);
	}

}
