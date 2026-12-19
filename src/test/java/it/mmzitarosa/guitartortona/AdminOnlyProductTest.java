package it.mmzitarosa.guitartortona;

import it.mmzitarosa.guitartortona.dto.brand.BrandInput;
import it.mmzitarosa.guitartortona.dto.category.CategoryInput;
import it.mmzitarosa.guitartortona.dto.customer.CustomerInput;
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

import org.springframework.data.domain.Sort;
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
		ProductService.class, CategoryService.class, BrandService.class, IncomingInvoiceService.class, SupplierService.class, PaymentService.class, PaymentLedgerService.class})
class AdminOnlyProductTest {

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
	@Autowired UsedReceiptService receiptService;
	@Autowired PurchaseItemService itemService;
	@Autowired CategoryService categoryService;
	@Autowired ProductService productService;
	@Autowired CategoryRepository categories;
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

	private Long usedProduct() {
		Long receiptId = receiptService.createUsedReceipt(new UsedReceiptInput(LocalDate.of(2026, 3, 1), null,
				new CustomerInput(null, "Mario", "Rossi", "Via Roma 1", "15057", "Tortona", "AL", "CI", "AB123", "RSSMRA80A01L304X"), false)).id();
		var input = new ProductInput(null, null, new CategoryInput(category.getId()), new BrandInput(null, null), "Strato", null, null, null);
		Long itemId = itemService.addProductToUsedReceipt(receiptId, new ProductUsedReceiptInput(input, null, 100.0)).id();
		Long productId = em.createQuery("SELECT pi.product.id FROM PurchaseItemEntity pi WHERE pi.id = :id", Long.class).setParameter("id", itemId).getSingleResult();
		em.flush();
		em.clear();
		receiptService.confirmUsedReceipt(receiptId);
		em.flush();
		em.clear();
		receiptService.registerUsedReceipt(receiptId);
		em.flush();
		em.clear();
		archivedReceiptId = receiptId;
		return productId;
	}

	private Long archivedReceiptId;

	private void archiveReceipt() {
		receiptService.archiveUsedReceipt(archivedReceiptId);
		em.flush();
		em.clear();
	}

	@Test void flagIsFalseForAdminWhenAPurchaseIsNotArchived() {
		Long productId = usedProduct();
		assertEquals(Boolean.FALSE, productService.getProductDetail(productId).adminOnly());
	}

	@Test void flagIsTrueForAdminWhenAllPurchasesAreArchived() {
		Long productId = usedProduct();
		archiveReceipt();
		assertEquals(Boolean.TRUE, productService.getProductDetail(productId).adminOnly());
		var listed = productService.getProducts(null, null, null, null, null, false, 0, 10, Sort.by("id")).content();
		assertEquals(Boolean.TRUE, listed.stream().filter(p -> p.id().equals(productId)).findFirst().orElseThrow().adminOnly());
	}

	@Test void flagIsNeverExposedToOtherRoles() {
		Long productId = usedProduct();
		when(currentUser.isAdmin()).thenReturn(false);
		assertNull(productService.getProductDetail(productId).adminOnly());
		assertTrue(productService.getProducts(null, null, null, null, null, false, 0, 10, Sort.by("id")).content().stream().allMatch(p -> p.adminOnly() == null));
	}

}
