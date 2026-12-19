package it.mmzitarosa.guitartortona.dto.product;

import it.mmzitarosa.guitartortona.entity.ProductEntity;
import it.mmzitarosa.guitartortona.utils.Constant.ProductCondition;

public record ProductListDTO(
		Long id,
		Long brandId,
		Long categoryId,
		String description,
		ProductCondition condition,
		Double price,
		Integer stock,
		Integer stockPending,
		boolean available,
		Boolean adminOnly
) {
	public static ProductListDTO of(ProductEntity entity) {
		return of(entity, null);
	}

	/** {@code adminOnly}: valorizzato solo per l'admin, null per gli altri ruoli. */
	public static ProductListDTO of(ProductEntity entity, Boolean adminOnly) {
		return new ProductListDTO(
				entity.getId(),
				entity.getBrand() == null ? null : entity.getBrand().getId(),
				entity.getCategory().getId(),
				entity.getDescription(),
				entity.getCondition(),
				entity.getPrice(),
				entity.getStock(),
				entity.getStockPending(),
				entity.getStock() > 0 || entity.getStockPending() > 0,
				adminOnly
		);
	}
}
