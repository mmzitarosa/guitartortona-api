package it.mmzitarosa.guitartortona.controller;

import it.mmzitarosa.guitartortona.dto.PageDTO;
import it.mmzitarosa.guitartortona.dto.product.ProductDetailDTO;
import it.mmzitarosa.guitartortona.dto.product.ProductTimelineDTO;
import it.mmzitarosa.guitartortona.dto.product.ProductInput;
import it.mmzitarosa.guitartortona.dto.product.ProductListDTO;
import it.mmzitarosa.guitartortona.dto.sale.CartSaleInput;
import it.mmzitarosa.guitartortona.dto.sale.SaleInput;
import it.mmzitarosa.guitartortona.dto.stock.StockAdjustmentInput;
import it.mmzitarosa.guitartortona.service.ProductService;
import it.mmzitarosa.guitartortona.service.ProductTimelineService;
import it.mmzitarosa.guitartortona.service.SaleService;
import it.mmzitarosa.guitartortona.service.StockAdjustmentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.SortDefault;
import org.springframework.http.ResponseEntity;
import it.mmzitarosa.guitartortona.utils.Constant.ProductCondition;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RequiredArgsConstructor
@RestController @RequestMapping("/api/v1")
public class ProductController {

	private final ProductService service;
	private final SaleService saleService;
	private final StockAdjustmentService stockAdjustmentService;
	private final ProductTimelineService timelineService;

	/* == READ == */
	@GetMapping("/products")
	public ResponseEntity<PageDTO<ProductListDTO>> getProducts(
			@RequestParam(required = false) String search,
			@RequestParam(required = false) String description,
			@RequestParam(required = false) Long categoryId,
			@RequestParam(required = false) Long brandId,
			@RequestParam(required = false) ProductCondition condition,
			@RequestParam(defaultValue = "false") boolean available,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "15") int size,
			@SortDefault(sort = "id", direction = Sort.Direction.DESC) Sort sort) {
		return ResponseEntity.ok(service.getProducts(search, description, categoryId, brandId, condition, available, page, size, sort));
	}

	@GetMapping("/product/{id}") public ResponseEntity<ProductDetailDTO> getProductDetail(@PathVariable long id) {
		return ResponseEntity.ok(service.getProductDetail(id));
	}

	@GetMapping("/product/{id}/timeline") public ResponseEntity<ProductTimelineDTO> getProductTimeline(@PathVariable long id) {
		return ResponseEntity.ok(timelineService.getTimeline(id));
	}

	@GetMapping("/product") public ResponseEntity<ProductDetailDTO> getProductDetailByCode(@RequestParam String code) {
		return ResponseEntity.ok(service.getProductDetailByCode(code));
	}

	/* == UPDATE **/
	@PutMapping("/product/{id}") public ResponseEntity<ProductDetailDTO> updateProduct(@PathVariable long id, @Valid @RequestBody ProductInput request) {
		return ResponseEntity.ok(service.updateProduct(id, request));
	}

	/* == OTHERS == */
	@PostMapping("/product/{id}/sell")
	public ResponseEntity<ProductDetailDTO> addProductSale(@PathVariable long id, @Valid @RequestBody SaleInput request) {
		return ResponseEntity.ok(saleService.addProductSale(id, request));
	}

	@PostMapping("/product/{id}/stockAdjustment")
	public ResponseEntity<ProductDetailDTO> adjustStock(@PathVariable long id, @Valid @RequestBody StockAdjustmentInput request) {
		return ResponseEntity.ok(stockAdjustmentService.adjustStock(id, request));
	}

	@PutMapping("/sale/{id}")
	public ResponseEntity<ProductDetailDTO> updateSale(@PathVariable long id, @Valid @RequestBody SaleInput request) {
		return ResponseEntity.ok(saleService.updateSale(id, request));
	}

	@DeleteMapping("/sale/{id}")
	public ResponseEntity<ProductDetailDTO> deleteSale(@PathVariable long id) {
		return ResponseEntity.ok(saleService.deleteSale(id));
	}

	@PostMapping("/sales")
	public ResponseEntity<Void> addCartSale(@Valid @RequestBody CartSaleInput request) {
		saleService.addCartSale(request);
		return ResponseEntity.noContent().build();
	}
}
