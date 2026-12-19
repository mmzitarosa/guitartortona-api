package it.mmzitarosa.guitartortona.controller;

import it.mmzitarosa.guitartortona.dto.PageDTO;
import it.mmzitarosa.guitartortona.dto.payment.*;
import it.mmzitarosa.guitartortona.service.PaymentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RequiredArgsConstructor
@RestController @RequestMapping("/api/v1")
public class PaymentController {

	private final PaymentService service;

	/* == CREATE == */
	@PostMapping("/incomingInvoice/{invoiceId}/payment")
	public ResponseEntity<PaymentDTO> createInvoicePayment(@PathVariable long invoiceId, @Valid @RequestBody InvoicePaymentInput request) {
		return ResponseEntity.ok(service.createInvoicePayment(invoiceId, request));
	}

	@PostMapping("/payment/manual")
	public ResponseEntity<PaymentDTO> createManualPayment(@Valid @RequestBody ManualPaymentInput request) {
		return ResponseEntity.ok(service.createManualPayment(request));
	}

	/* == READ == */
	@GetMapping("/payments")
	public ResponseEntity<PageDTO<PaymentDTO>> getPayments(@RequestParam(defaultValue = "false") boolean includePaid,
														  @RequestParam(defaultValue = "0") int page,
														  @RequestParam(defaultValue = "50") int size) {
		return ResponseEntity.ok(service.getPayments(includePaid, page, Math.min(size, 200)));
	}

	@GetMapping("/payment/{id}")
	public ResponseEntity<PaymentDTO> getPayment(@PathVariable long id) {
		return ResponseEntity.ok(service.getPaymentDetail(id));
	}

	@GetMapping("/payments/summary")
	public ResponseEntity<PaymentSummaryDTO> getSummary() {
		return ResponseEntity.ok(service.getSummary());
	}

	@GetMapping("/archive/payments")
	public ResponseEntity<List<PaymentDTO>> getArchivedPayments() {
		return ResponseEntity.ok(service.getArchivedPayments());
	}

	/* == UPDATE == */
	@PutMapping("/payment/installment/{id}")
	public ResponseEntity<PaymentDTO> updateInvoicePayment(@PathVariable long id, @Valid @RequestBody InvoicePaymentInput request) {
		return ResponseEntity.ok(service.updateInvoicePayment(id, request));
	}

	@PutMapping("/payment/manual/{id}")
	public ResponseEntity<PaymentDTO> updateManualPayment(@PathVariable long id, @Valid @RequestBody ManualPaymentInput request) {
		return ResponseEntity.ok(service.updateManualPayment(id, request));
	}

	@PatchMapping("/payment/{id}/confirm")
	public ResponseEntity<PaymentDTO> confirmPayment(@PathVariable long id, @Valid @RequestBody ConfirmPaymentInput request) {
		return ResponseEntity.ok(service.confirmPayment(id, request));
	}

	@PatchMapping("/payment/{id}/unconfirm")
	public ResponseEntity<PaymentDTO> unconfirmPayment(@PathVariable long id) {
		return ResponseEntity.ok(service.unconfirmPayment(id));
	}

	@PatchMapping("/payment/{id}/archive")
	public ResponseEntity<Void> archivePayment(@PathVariable long id) {
		service.archivePayment(id);
		return ResponseEntity.noContent().build();
	}

	@PatchMapping("/payment/{id}/ledger/align")
	public ResponseEntity<PaymentDTO> alignLedger(@PathVariable long id) {
		return ResponseEntity.ok(service.alignLedger(id));
	}

	@PatchMapping("/payment/{id}/ledger/ignore")
	public ResponseEntity<PaymentDTO> ignoreLedger(@PathVariable long id) {
		return ResponseEntity.ok(service.ignoreLedger(id));
	}

	@PatchMapping("/payment/{id}/restore")
	public ResponseEntity<PaymentDTO> restorePayment(@PathVariable long id) {
		return ResponseEntity.ok(service.restorePayment(id));
	}

	/* == DELETE == */
	@DeleteMapping("/payment/{id}")
	public ResponseEntity<Void> deletePayment(@PathVariable long id) {
		service.deletePayment(id);
		return ResponseEntity.noContent().build();
	}

}
