package it.mmzitarosa.guitartortona.service;

import it.mmzitarosa.guitartortona.dto.payment.ConfirmPaymentInput;
import it.mmzitarosa.guitartortona.dto.payment.InvoicePaymentInput;
import it.mmzitarosa.guitartortona.dto.payment.ManualPaymentInput;
import it.mmzitarosa.guitartortona.dto.payment.PaymentDTO;
import it.mmzitarosa.guitartortona.entity.BankEntity;
import it.mmzitarosa.guitartortona.entity.IncomingInvoiceEntity;
import it.mmzitarosa.guitartortona.entity.LedgerEntryEntity;
import it.mmzitarosa.guitartortona.entity.SupplierEntity;
import it.mmzitarosa.guitartortona.exception.ConflictException;
import it.mmzitarosa.guitartortona.repository.BankRepository;
import it.mmzitarosa.guitartortona.repository.IncomingInvoiceRepository;
import it.mmzitarosa.guitartortona.repository.LedgerRepository;
import it.mmzitarosa.guitartortona.repository.SupplierRepository;
import it.mmzitarosa.guitartortona.security.CurrentUser;
import it.mmzitarosa.guitartortona.utils.Constant.MovementType;
import it.mmzitarosa.guitartortona.utils.Constant.PaymentMethod;
import it.mmzitarosa.guitartortona.utils.Constant.PaymentStatus;
import it.mmzitarosa.guitartortona.utils.Constant.PaymentType;
import it.mmzitarosa.guitartortona.utils.Constant.Status;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.MariaDBContainer;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@DataJpaTest(properties = {
		"spring.flyway.enabled=true",
		"spring.flyway.baseline-on-migrate=true",
		"spring.sql.init.mode=never",
		"spring.jpa.hibernate.ddl-auto=none"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({PaymentService.class, PaymentLedgerService.class, LedgerService.class, BankService.class})
class PaymentServiceTest {

	static final MariaDBContainer<?> MARIADB = new MariaDBContainer<>("mariadb:11").withInitScript("db/migration/init.sql");

	static {
		MARIADB.start();
	}

	@DynamicPropertySource static void props(DynamicPropertyRegistry registry) {
		registry.add("spring.datasource.url", MARIADB::getJdbcUrl);
		registry.add("spring.datasource.username", MARIADB::getUsername);
		registry.add("spring.datasource.password", MARIADB::getPassword);
	}

	@MockitoBean CurrentUser currentUser;
	@Autowired PaymentService service;
	@Autowired BankService bankService;
	@Autowired BankRepository banks;
	@Autowired SupplierRepository suppliers;
	@Autowired IncomingInvoiceRepository invoices;
	@Autowired LedgerRepository ledger;
	@Autowired EntityManager em;

	private SupplierEntity supplier;
	private BankEntity bank;

	@BeforeEach void seed() {
		supplier = new SupplierEntity();
		supplier.setName("Fornitore");
		supplier = suppliers.save(supplier);
		bank = new BankEntity();
		bank.setName("Banca");
		bank = banks.save(bank);
		bankService.loadBanks();
		asAdmin(true);
	}

	private void asAdmin(boolean admin) {
		when(currentUser.isAdmin()).thenReturn(admin);
		when(currentUser.username()).thenReturn("tester");
	}

	private IncomingInvoiceEntity invoice(String number, Status status) {
		IncomingInvoiceEntity invoice = new IncomingInvoiceEntity();
		invoice.setSupplier(supplier);
		invoice.setNumber(number);
		invoice.setDate(LocalDate.now());
		invoice.setAmount(100.0);
		invoice.setStatus(status);
		return invoices.save(invoice);
	}

	private PaymentDTO rate(IncomingInvoiceEntity invoice, LocalDate due, double amount) {
		return service.createInvoicePayment(invoice.getId(), new InvoicePaymentInput(due, PaymentMethod.BANK, bank.getId(), amount));
	}

	private ConfirmPaymentInput confirmation(String notes) {
		return new ConfirmPaymentInput(LocalDate.now(), PaymentMethod.BANK, bank.getId(), notes);
	}

	private PaymentDTO manual(LocalDate due) {
		return service.createManualPayment(new ManualPaymentInput(due, "Affitto", "Locazione", PaymentType.BALANCE, PaymentMethod.CASH, null, 50.0, "Nota"));
	}

	@Test void bankIsMandatoryOnlyForBankPayments() {
		IncomingInvoiceEntity invoice = invoice("A1", Status.COMPLETED);

		assertThrows(ConflictException.class, () -> service.createInvoicePayment(invoice.getId(),
				new InvoicePaymentInput(LocalDate.now(), PaymentMethod.BANK, null, 10.0)));
		PaymentDTO cash = service.createInvoicePayment(invoice.getId(), new InvoicePaymentInput(LocalDate.now(), PaymentMethod.CASH, null, 10.0));
		assertNull(cash.bank());
	}

	@Test void installmentsCannotExceedTheInvoiceTotal() {
		IncomingInvoiceEntity invoice = invoice("T1", Status.COMPLETED);
		PaymentDTO first = rate(invoice, LocalDate.now().plusDays(1), 60.0);

		assertThrows(ConflictException.class, () -> rate(invoice, LocalDate.now().plusDays(2), 40.5));
		rate(invoice, LocalDate.now().plusDays(2), 40.0);
		assertThrows(ConflictException.class, () -> service.updateInvoicePayment(first.id(),
				new InvoicePaymentInput(LocalDate.now(), PaymentMethod.BANK, bank.getId(), 60.5)));
	}

	@Test void paymentDetailIncludesTheInvoiceReference() {
		IncomingInvoiceEntity invoice = invoice("T2", Status.COMPLETED);
		PaymentDTO created = rate(invoice, LocalDate.now().plusDays(1), 10.0);

		PaymentDTO detail = service.getPaymentDetail(created.id());
		assertEquals(created.id(), detail.id());
		assertEquals("T2", detail.invoiceNumber());
		assertEquals(invoice.getId(), detail.invoiceId());
	}

	@Test void deadlinesOfDraftInvoicesAreNotInTheSchedule() {
		IncomingInvoiceEntity draft = invoice("D1", Status.DRAFT);
		PaymentDTO payment = rate(draft, LocalDate.now().plusDays(3), 10.0);

		assertTrue(service.getPayments(false, 0, 50).content().isEmpty());
		assertThrows(ConflictException.class, () -> service.confirmPayment(payment.id(), confirmation(null)));
	}

	@Test void confirmingCreatesOnePendingLedgerEntryWithBalanceOnlyOnTheLastInstallment() {
		IncomingInvoiceEntity invoice = invoice("A2", Status.COMPLETED);
		PaymentDTO first = rate(invoice, LocalDate.now().plusDays(1), 40.0);
		PaymentDTO second = rate(invoice, LocalDate.now().plusDays(30), 60.0);

		PaymentDTO paid = service.confirmPayment(first.id(), confirmation("Rata uno"));
		em.flush();
		LedgerEntryEntity row = ledger.findById(paid.ledgerEntryId()).orElseThrow();
		assertEquals(Status.PENDING, row.getStatus());
		assertEquals(MovementType.EXPENSE, row.getMovementType());
		assertEquals("Pagato fatt. Fornitore", row.getDescription());
		assertEquals(PaymentType.DEPOSIT, row.getPaymentType());
		assertEquals(40.0, row.getAmount());
		assertEquals("Rata uno", row.getNotes());
		assertEquals(bank.getId(), row.getBank().getId());
		assertNull(row.getInvoiceNumber());
		assertNull(row.getInvoiceDate());

		PaymentDTO last = service.confirmPayment(second.id(), confirmation(null));
		assertEquals(PaymentType.BALANCE, last.paymentType());
		// Il saldo salvato alla conferma non viene ricalcolato
		assertEquals(PaymentType.DEPOSIT, service.getPayments(true, 0, 50).content().stream()
				.filter(p -> p.id().equals(first.id())).findFirst().orElseThrow().paymentType());
		assertThrows(ConflictException.class, () -> service.confirmPayment(first.id(), confirmation(null)));
	}

	@Test void unconfirmDeletesTheLedgerEntryAndReopensTheInstallment() {
		IncomingInvoiceEntity invoice = invoice("A3", Status.COMPLETED);
		PaymentDTO paid = service.confirmPayment(rate(invoice, LocalDate.now(), 10.0).id(), confirmation(null));

		PaymentDTO reopened = service.unconfirmPayment(paid.id());
		em.flush();

		assertNull(reopened.paymentDate());
		assertNull(reopened.ledgerEntryId());
		assertTrue(ledger.findById(paid.ledgerEntryId()).isEmpty());
		assertNotEquals(PaymentStatus.PAID, reopened.status());
	}

	@Test void deletingTheLedgerEntryDoesNotChangeThePayment() {
		IncomingInvoiceEntity invoice = invoice("A4", Status.COMPLETED);
		PaymentDTO paid = service.confirmPayment(rate(invoice, LocalDate.now(), 10.0).id(), confirmation(null));

		em.flush();
		em.clear();
		ledger.deleteById(paid.ledgerEntryId());
		em.flush();
		em.clear();

		PaymentDTO after = service.getPayments(true, 0, 50).content().get(0);
		assertEquals(PaymentStatus.PAID, after.status());
		assertEquals(paid.paymentDate(), after.paymentDate());
		assertNull(after.ledgerEntryId());
	}

	@Test void paidInstallmentsAreEditableOnlyByAdmins() {
		IncomingInvoiceEntity invoice = invoice("A5", Status.COMPLETED);
		PaymentDTO paid = service.confirmPayment(rate(invoice, LocalDate.now(), 10.0).id(), confirmation(null));
		InvoicePaymentInput change = new InvoicePaymentInput(LocalDate.now(), PaymentMethod.CASH, null, 20.0);

		asAdmin(false);
		assertThrows(ConflictException.class, () -> service.updateInvoicePayment(paid.id(), change));
		asAdmin(true);
		assertEquals(20.0, service.updateInvoicePayment(paid.id(), change).amount());
	}

	@Test void operatorManagesInstallmentsOnlyOfDraftInvoices() {
		IncomingInvoiceEntity draft = invoice("D1", Status.DRAFT);
		IncomingInvoiceEntity confirmed = invoice("D2", Status.COMPLETED);
		PaymentDTO onConfirmed = rate(confirmed, LocalDate.now(), 10.0);

		asAdmin(false);
		PaymentDTO onDraft = rate(draft, LocalDate.now(), 10.0);
		service.deletePayment(onDraft.id());
		assertThrows(ConflictException.class, () -> rate(confirmed, LocalDate.now(), 10.0));
		assertThrows(ConflictException.class, () -> service.deletePayment(onConfirmed.id()));
		assertThrows(ConflictException.class, () -> service.updateInvoicePayment(onConfirmed.id(),
				new InvoicePaymentInput(LocalDate.now(), PaymentMethod.CASH, null, 20.0)));
		asAdmin(true);
		service.deletePayment(onConfirmed.id());
	}

	@Test void operatorCannotDeleteAConfirmedManualDeadline() {
		PaymentDTO paid = service.confirmPayment(manual(LocalDate.now()).id(), confirmation(null));

		asAdmin(false);
		assertThrows(ConflictException.class, () -> service.archivePayment(paid.id()));
		asAdmin(true);
		service.archivePayment(paid.id());
	}

	@Test void editingAConfirmedPaymentProposesToAlignTheLedgerEntry() {
		IncomingInvoiceEntity invoice = invoice("L1", Status.COMPLETED);
		PaymentDTO paid = service.confirmPayment(rate(invoice, LocalDate.now(), 10.0).id(), confirmation(null));
		assertNull(paid.ledgerAlignment());

		service.updateInvoicePayment(paid.id(), new InvoicePaymentInput(LocalDate.now(), PaymentMethod.CASH, null, 20.0));
		var alignment = service.getPaymentDetail(paid.id()).ledgerAlignment();
		assertEquals(paid.ledgerEntryId(), alignment.ledgerEntryId());
		assertEquals(10.0, alignment.current().amount());
		assertEquals(20.0, alignment.proposed().amount());
		assertEquals("CASH", alignment.proposed().paymentMethod());

		asAdmin(false);
		assertNull(service.getPaymentDetail(paid.id()).ledgerAlignment());
		asAdmin(true);

		assertNull(service.alignLedger(paid.id()).ledgerAlignment());
		assertEquals(20.0, ledger.findById(paid.ledgerEntryId()).orElseThrow().getAmount());
	}

	@Test void ignoringTheAlignmentKeepsTheLedgerEntryAndIsNotProposedAgain() {
		IncomingInvoiceEntity invoice = invoice("L2", Status.COMPLETED);
		PaymentDTO paid = service.confirmPayment(rate(invoice, LocalDate.now(), 10.0).id(), confirmation(null));
		service.updateInvoicePayment(paid.id(), new InvoicePaymentInput(LocalDate.now(), PaymentMethod.BANK, bank.getId(), 20.0));

		assertNull(service.ignoreLedger(paid.id()).ledgerAlignment());
		assertEquals(10.0, ledger.findById(paid.ledgerEntryId()).orElseThrow().getAmount());
		assertNull(service.getPaymentDetail(paid.id()).ledgerAlignment());
		assertThrows(ConflictException.class, () -> service.alignLedger(paid.id()));
	}

	@Test void archivingAnInvoiceArchivesItsDeadlinesAndRestoreBringsThemBack() {
		IncomingInvoiceEntity invoice = invoice("A6", Status.COMPLETED);
		rate(invoice, LocalDate.now().plusDays(10), 10.0);

		service.followInvoice(invoice.getId(), true);
		em.flush();
		assertTrue(service.getPayments(false, 0, 50).content().isEmpty());

		service.followInvoice(invoice.getId(), false);
		em.flush();
		assertEquals(1, service.getPayments(false, 0, 50).content().size());
	}

	@Test void manualDeadlineIsConfirmedAsCompletedLedgerEntryAndCanBeArchived() {
		PaymentDTO manual = manual(LocalDate.now().plusDays(2));

		PaymentDTO paid = service.confirmPayment(manual.id(), new ConfirmPaymentInput(LocalDate.now(), PaymentMethod.CASH, null, null));
		em.flush();
		LedgerEntryEntity row = ledger.findById(paid.ledgerEntryId()).orElseThrow();
		assertEquals(Status.COMPLETED, row.getStatus());
		assertEquals("Affitto", row.getDescription());
		assertEquals("Locazione", row.getReason());
		assertEquals(PaymentType.BALANCE, row.getPaymentType());
		assertEquals("Nota", row.getNotes());

		service.archivePayment(manual.id());
		em.flush();
		assertTrue(service.getPayments(true, 0, 50).content().isEmpty());
		asAdmin(true);
		assertEquals(1, service.getArchivedPayments().size());
	}

	@Test void statusFollowsTheDueDateAndSummaryCountsOverdueAndDueSoon() {
		PaymentDTO overdue = manual(LocalDate.now().minusDays(1));
		PaymentDTO soon = manual(LocalDate.now().plusDays(7));
		PaymentDTO later = manual(LocalDate.now().plusDays(8));

		assertEquals(PaymentStatus.OVERDUE, overdue.status());
		assertEquals(PaymentStatus.DUE_SOON, soon.status());
		assertEquals(PaymentStatus.TO_PAY, later.status());
		var summary = service.getSummary();
		assertEquals(1, summary.overdueCount());
		assertEquals(1, summary.dueSoonCount());
		assertEquals(50.0, summary.overdueAmount());
		assertEquals(overdue.id(), summary.next().get(0).id());
		assertEquals(overdue.id(), service.getPayments(false, 0, 50).content().get(0).id());
	}

}
