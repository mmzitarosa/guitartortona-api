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
 * Modifica ed eliminazione di una vendita: ruoli e riallineamento della giacenza.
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
class SaleEditTest {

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

	private Long saleIdOn(Long productId, LocalDate date) {
		return em.createQuery("SELECT s.id FROM SaleEntity s WHERE s.product.id = :id AND s.date = :d", Long.class)
				.setParameter("id", productId).setParameter("d", date).getSingleResult();
	}

	private SaleEntity firstSale(Long productId) {
		em.flush();
		em.clear();
		return em.createQuery("SELECT s FROM SaleEntity s WHERE s.product.id = :id", SaleEntity.class).setParameter("id", productId).getResultList().get(0);
	}

	private int stockOf(Long productId) {
		em.flush();
		em.clear();
		return products.findById(productId).orElseThrow().getStock();
	}

	private SaleInput input(int quantity, double price, String notes) {
		return new SaleInput(null, LocalDate.of(2026, 5, 1), quantity, 22.0, "R1", price, notes);
	}

	@Test void adminChangesQuantityAndStockFollows() {
		Long productId = newProductInStock();
		saleService.addProductSale(productId, new SaleInput(null, LocalDate.of(2026, 5, 1), 1, 22.0, "R1", 50.0, null));
		saleService.updateSale(firstSale(productId).getId(), input(3, 40.0, "x"));
		assertEquals(0, stockOf(productId));
		assertEquals(40.0, firstSale(productId).getSalePrice());
	}

	@Test void quantityAbovePurchasedIsRejected() {
		Long productId = newProductInStock();
		saleService.addProductSale(productId, new SaleInput(null, LocalDate.of(2026, 5, 1), 1, 22.0, "R1", 50.0, null));
		Long id = firstSale(productId).getId();
		assertThrows(ConflictException.class, () -> saleService.updateSale(id, input(4, 50.0, null)));
	}

	@Test void operatorModifiesAndDeletesOnlyTodaySales() {
		Long productId = newProductInStock();
		saleService.addProductSale(productId, new SaleInput(null, LocalDate.of(2026, 5, 1), 1, 22.0, "R1", 50.0, null));
		saleService.addProductSale(productId, new SaleInput(null, LocalDate.now(), 1, 22.0, "R2", 50.0, null));
		em.flush();
		em.clear();
		Long oldId = saleIdOn(productId, LocalDate.of(2026, 5, 1));
		Long todayId = saleIdOn(productId, LocalDate.now());
		when(currentUser.isAdmin()).thenReturn(false);
		assertThrows(ConflictException.class, () -> saleService.updateSale(oldId, input(1, 50.0, null)));
		assertThrows(ConflictException.class, () -> saleService.deleteSale(oldId));
		saleService.updateSale(todayId, new SaleInput(null, LocalDate.now(), 2, 22.0, "R9", 60.0, "nota"));
		saleService.deleteSale(todayId);
	}

	@Test void deleteRestoresStock() {
		Long productId = newProductInStock();
		saleService.addProductSale(productId, new SaleInput(null, LocalDate.of(2026, 5, 1), 2, 22.0, "R1", 50.0, null));
		assertEquals(1, stockOf(productId));
		saleService.deleteSale(firstSale(productId).getId());
		assertEquals(3, stockOf(productId));
	}

}
