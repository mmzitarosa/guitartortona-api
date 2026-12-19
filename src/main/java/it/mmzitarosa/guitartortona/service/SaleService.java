package it.mmzitarosa.guitartortona.service;

import it.mmzitarosa.guitartortona.exception.ConflictException;
import it.mmzitarosa.guitartortona.exception.NotFoundException;
import it.mmzitarosa.guitartortona.security.CurrentUser;

import it.mmzitarosa.guitartortona.dto.product.ProductDetailDTO;
import it.mmzitarosa.guitartortona.dto.sale.CartSaleInput;
import it.mmzitarosa.guitartortona.dto.sale.SaleInput;
import it.mmzitarosa.guitartortona.entity.ProductEntity;
import it.mmzitarosa.guitartortona.entity.SaleEntity;
import it.mmzitarosa.guitartortona.repository.SaleRepository;
import it.mmzitarosa.guitartortona.utils.Constant.ProductCondition;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
@Service @Transactional
public class SaleService {

	private final SaleRepository repository;
	private final ProductService productService;
	private final CurrentUser currentUser;

	private final EntityManager entityManager;

	/**
	 * POST /product/{id}/sale
	 */
	public ProductDetailDTO addProductSale(long productId, SaleInput input) {
		ProductEntity product = productService.getProduct(productId);

		// Verifica disponibilità prodotto
		if (product.getStock() < input.quantity()) {
			throw new ConflictException("PRODUCT_STOCK_NOT_ENOUGH", "Product stock is not enough: " + product.getStock());
		}

		// Crea purchase
		SaleEntity sale = new SaleEntity();
		sale.setProduct(product);
		sale.setDate(input.date());
		sale.setQuantity(input.quantity());
		sale.setVat(input.vat());
		sale.setSalePrice(input.salePrice());
		sale.setReceiptNumber(input.receiptNumber());
		sale.setNotes(input.notes());
		repository.save(sale);
		alignUsedProductPrice(product, input.salePrice());

		entityManager.flush();
		entityManager.clear();

		return productService.getProductDetail(productId);
	}

	/**
	 * POST /sales
	 * Registra in un'unica transazione le vendite di un carrello: se un prodotto non ha giacenza sufficiente non viene salvato nulla.
	 */
	public void addCartSale(CartSaleInput input) {
		// La giacenza è verificata sul totale richiesto per prodotto
		Map<Long, Integer> requested = new HashMap<>();
		input.items().forEach(item -> requested.merge(item.productId(), item.quantity(), Integer::sum));

		Map<Long, ProductEntity> products = new HashMap<>();
		requested.forEach((productId, quantity) -> {
			ProductEntity product = productService.getProduct(productId);
			if (product.getStock() < quantity) {
				throw new ConflictException("PRODUCT_STOCK_NOT_ENOUGH", "Product stock is not enough: " + product.getStock());
			}
			products.put(productId, product);
		});

		input.items().forEach(item -> {
			SaleEntity sale = new SaleEntity();
			sale.setProduct(products.get(item.productId()));
			sale.setDate(input.date());
			sale.setReceiptNumber(input.receiptNumber());
			sale.setQuantity(item.quantity());
			sale.setVat(item.vat());
			sale.setSalePrice(item.salePrice());
			sale.setNotes(item.notes());
			repository.save(sale);
			alignUsedProductPrice(products.get(item.productId()), item.salePrice());
		});
	}

	/**
	 * PUT /sale/{id}
	 * L'admin modifica sempre; l'operatore solo le vendite di oggi. La giacenza si riallinea sulla differenza di quantità.
	 */
	public ProductDetailDTO updateSale(long id, SaleInput input) {
		SaleEntity sale = getSale(id);
		ProductEntity product = sale.getProduct();

		checkModifiable(sale);

		int newStock = product.getStock() + sale.getQuantity() - input.quantity();
		if (newStock < 0)
			throw new ConflictException("PRODUCT_STOCK_NOT_ENOUGH", "Product stock is not enough: " + (product.getStock() + sale.getQuantity()));

		sale.setDate(input.date());
		sale.setQuantity(input.quantity());
		sale.setVat(input.vat());
		sale.setSalePrice(input.salePrice());
		sale.setReceiptNumber(input.receiptNumber());
		sale.setNotes(input.notes());
		repository.save(sale);

		long productId = product.getId();
		entityManager.flush();
		entityManager.clear();
		return productService.getProductDetail(productId);
	}

	/**
	 * DELETE /sale/{id}
	 * L'admin elimina sempre; l'operatore solo le vendite di oggi. La giacenza torna a includere la quantità venduta (trigger sul database).
	 */
	public ProductDetailDTO deleteSale(long id) {
		SaleEntity sale = getSale(id);
		checkModifiable(sale);
		long productId = sale.getProduct().getId();
		repository.delete(sale);
		entityManager.flush();
		entityManager.clear();
		return productService.getProductDetail(productId);
	}

	private SaleEntity getSale(long id) {
		return repository.findById(id).orElseThrow(() -> new NotFoundException("SALE_NOT_FOUND", "Sale not found: " + id));
	}

	private void checkModifiable(SaleEntity sale) {
		if (!currentUser.isAdmin() && !LocalDate.now().equals(sale.getDate()))
			throw new ConflictException("SALE_NOT_TODAY", "Only admins can change or delete sales of previous days");
	}

	/**
	 * Helper: un prodotto usato prende il prezzo dell'ultima vendita (entrambi IVA inclusa); per il nuovo decide l'utente dall'interfaccia.
	 */
	private void alignUsedProductPrice(ProductEntity product, Double salePrice) {
		if (product.getCondition() == ProductCondition.USED && salePrice != null)
			product.setPrice(salePrice);
	}

}
