package it.mmzitarosa.guitartortona;

import it.mmzitarosa.guitartortona.dto.brand.BrandInput;
import it.mmzitarosa.guitartortona.dto.category.CategoryInput;
import it.mmzitarosa.guitartortona.dto.customer.CustomerInput;
import it.mmzitarosa.guitartortona.dto.sale.SaleInput;
import it.mmzitarosa.guitartortona.dto.product.ProductInput;
import it.mmzitarosa.guitartortona.dto.purchase.incominginvoice.ProductIncomingInvoiceInput;
import it.mmzitarosa.guitartortona.dto.purchase.usedreceipt.ProductUsedReceiptInput;
import it.mmzitarosa.guitartortona.dto.purchase.usedreceipt.UsedReceiptDetailDTO;
import it.mmzitarosa.guitartortona.dto.purchase.usedreceipt.UsedReceiptInput;
import it.mmzitarosa.guitartortona.entity.CategoryEntity;
import it.mmzitarosa.guitartortona.entity.IncomingInvoiceEntity;
import it.mmzitarosa.guitartortona.entity.SaleEntity;
import it.mmzitarosa.guitartortona.entity.SupplierEntity;
import it.mmzitarosa.guitartortona.exception.ConflictException;
import it.mmzitarosa.guitartortona.repository.CategoryRepository;
import it.mmzitarosa.guitartortona.repository.IncomingInvoiceRepository;
import it.mmzitarosa.guitartortona.repository.ProductRepository;
import it.mmzitarosa.guitartortona.repository.SupplierRepository;
import it.mmzitarosa.guitartortona.security.CurrentUser;
import it.mmzitarosa.guitartortona.service.*;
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
import org.springframework.test.util.ReflectionTestUtils;
import org.testcontainers.containers.MariaDBContainer;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

/**
 * La giacenza non può mai scendere sotto 0: archiviazione e modifica righe di fatture e ricevute già completate.
 */
@DataJpaTest(properties = {
		"spring.flyway.enabled=true",
		"spring.flyway.baseline-on-migrate=true",
		"spring.sql.init.mode=never",
		"spring.jpa.hibernate.ddl-auto=none"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({UsedReceiptService.class, UsedReceiptLedgerService.class, PurchaseItemService.class, CustomerService.class, LedgerService.class, BankService.class,
		ProductService.class, CategoryService.class, BrandService.class, IncomingInvoiceService.class, SupplierService.class, PaymentService.class, PaymentLedgerService.class, SaleService.class})
class SalePriceTest {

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
	@Autowired IncomingInvoiceService invoiceService;
	@Autowired UsedReceiptService receiptService;
	@Autowired PurchaseItemService itemService;
	@Autowired CategoryService categoryService;
	@Autowired SaleService saleService;
	@Autowired IncomingInvoiceRepository invoices;
	@Autowired ProductRepository products;
	@Autowired CategoryRepository categories;
	@Autowired SupplierRepository suppliers;
	@Autowired EntityManager em;

	private CategoryEntity category;

	@BeforeEach void seed() {
		category = new CategoryEntity();
		category.setName("Chitarra");
		category = categories.save(category);
		ReflectionTestUtils.invokeMethod(categoryService, "loadCategories");
		when(currentUser.isAdmin()).thenReturn(true);
		when(currentUser.canSeeCosts()).thenReturn(true);
	}

	private ProductInput productInput(String code, String description) {
		return new ProductInput(null, code, new CategoryInput(category.getId()), new BrandInput(null, null), description, null, null, null);
	}

	private Long usedProductInStock() {
		Long receiptId = receiptService.createUsedReceipt(new UsedReceiptInput(LocalDate.of(2026, 3, 1), null,
				new CustomerInput(null, "Mario", "Rossi", "Via Roma 1", "15057", "Tortona", "AL", "CI", "AB123", "RSSMRA80A01L304X"), false)).id();
		Long itemId = itemService.addProductToUsedReceipt(receiptId, new ProductUsedReceiptInput(productInput(null, "Strato"), null, 100.0)).id();
		Long productId = em.createQuery("SELECT pi.product.id FROM PurchaseItemEntity pi WHERE pi.id = :id", Long.class).setParameter("id", itemId).getSingleResult();
		em.flush();
		em.clear();
		receiptService.confirmUsedReceipt(receiptId);
		em.flush();
		em.clear();
		receiptService.registerUsedReceipt(receiptId);
		em.flush();
		em.clear();
		return productId;
	}

	private Long newProductInStock() {
		SupplierEntity supplier = new SupplierEntity();
		supplier.setName("Fornitore");
		supplier = suppliers.save(supplier);
		IncomingInvoiceEntity invoice = new IncomingInvoiceEntity();
		invoice.setSupplier(supplier);
		invoice.setNumber("F1");
		invoice.setDate(LocalDate.now());
		invoice.setAmount(10.0);
		invoice.setStatus(Status.COMPLETED);
		invoice = invoices.save(invoice);
		Long itemId = itemService.addProductToIncomingInvoice(invoice.getId(), new ProductIncomingInvoiceInput(productInput("P1", "Prodotto"), 22.0, 10.0, 3)).id();
		Long productId = em.createQuery("SELECT pi.product.id FROM PurchaseItemEntity pi WHERE pi.id = :id", Long.class).setParameter("id", itemId).getSingleResult();
		em.flush();
		em.clear();
		return productId;
	}

	private SaleInput sale(double price) {
		return new SaleInput(null, LocalDate.now(), 1, 22.0, null, price, null);
	}

	private Double priceOf(Long productId) {
		em.flush();
		em.clear();
		return products.findById(productId).orElseThrow().getPrice();
	}

	@Test void usedProductTakesTheSalePriceWhenHigher() {
		Long productId = usedProductInStock();
		saleService.addProductSale(productId, sale(500.0));
		assertEquals(500.0, priceOf(productId));
	}

	@Test void usedProductTakesTheSalePriceWhenLower() {
		Long productId = usedProductInStock();
		products.findById(productId).orElseThrow().setPrice(800.0);
		em.flush();
		em.clear();
		saleService.addProductSale(productId, sale(300.0));
		assertEquals(300.0, priceOf(productId));
	}

	@Test void newProductKeepsItsPrice() {
		Long productId = newProductInStock();
		products.findById(productId).orElseThrow().setPrice(800.0);
		em.flush();
		em.clear();
		saleService.addProductSale(productId, sale(900.0));
		assertEquals(800.0, priceOf(productId));
	}

}
