package it.mmzitarosa.guitartortona.dto.ledger;

import com.fasterxml.jackson.annotation.JsonFormat;
import it.mmzitarosa.guitartortona.dto.bank.BankDTO;
import it.mmzitarosa.guitartortona.entity.LedgerEntryEntity;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

import static it.mmzitarosa.guitartortona.utils.Constant.*;

@Getter @Setter public class LedgerEntryDTO {
	
	private Long id;						// Id del record
	@JsonFormat(pattern = "dd/MM/yyyy")
	private LocalDate date;					// Data della fattura, già formatta: "22/09/1996"
	private String invoiceNumber;			// Numero record "A123"
	@JsonFormat(pattern = "dd/MM/yyyy")
	private LocalDate invoiceDate;				// Data della fattura, già formatta: "22/09/1996"
	private String description;				// Descrizione
	private String reason;					// Causale
	private PaymentMethod paymentMethod;	// Banca/Cassa
	private BankDTO bank;					// Banca
	private PaymentType paymentType;		// Saldo/Acconto
	private String receiptNumber;			// Ultime 3 Cifre
	private MovementType movementType;		// Entrata/Uscita
	private Double amount;					// Importo in entrata/uscita da banca/cassa
	private String notes;					// Eventuali note
	private Long usedReceiptId;				// Ricevuta dell'usato da cui nasce la riga, se generata
	private Long paymentId;					// Pagamento che ha generato la riga, se esiste
	private Status status;					// PENDING (da confermare) o COMPLETED
	private boolean archived;				// Eliminata (sola lettura)

	public static LedgerEntryDTO of(LedgerEntryEntity ledgerEntry) {
		LedgerEntryDTO dto = new LedgerEntryDTO();
		dto.setId(ledgerEntry.getId());
		dto.setDate(ledgerEntry.getDate());
		dto.setInvoiceNumber(ledgerEntry.getInvoiceNumber());
		dto.setInvoiceDate(ledgerEntry.getInvoiceDate());
		dto.setDescription(ledgerEntry.getDescription());
		dto.setReason(ledgerEntry.getReason());
		dto.setPaymentMethod(ledgerEntry.getPaymentMethod());
		dto.setBank(ledgerEntry.getBank() != null ? BankDTO.of(ledgerEntry.getBank()) : null);
		dto.setPaymentType(ledgerEntry.getPaymentType());
		dto.setReceiptNumber(ledgerEntry.getReceiptNumber());
		dto.setMovementType(ledgerEntry.getMovementType());
		dto.setAmount(ledgerEntry.getAmount());
		dto.setNotes(ledgerEntry.getNotes());
		dto.setUsedReceiptId(ledgerEntry.getUsedReceiptId());
		dto.setStatus(ledgerEntry.getStatus());
		dto.setArchived(ledgerEntry.isArchived());
		return dto;
	}

}
