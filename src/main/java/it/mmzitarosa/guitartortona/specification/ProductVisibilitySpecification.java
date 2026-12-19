package it.mmzitarosa.guitartortona.specification;

import it.mmzitarosa.guitartortona.entity.ProductEntity;
import it.mmzitarosa.guitartortona.entity.PurchaseItemEntity;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;

import java.util.Collection;

public class ProductVisibilitySpecification {

	private ProductVisibilitySpecification() {}

	/**
	 * Esclude i prodotti i cui acquisti sono tutti archiviati (creati da una fattura eliminata e mai usati altrove).
	 * Serve per i non admin: i prodotti senza acquisti restano visibili.
	 */
	public static Specification<ProductEntity> notOnlyInArchivedPurchases() {
		return Specification.not(onlyInArchivedPurchases());
	}

	/** Regola di visibilità (unico punto): il prodotto ha acquisti e sono tutti archiviati, quindi lo vede solo l'admin. */
	public static Specification<ProductEntity> onlyInArchivedPurchases() {
		return (root, query, cb) -> {
			Subquery<Long> archived = query.subquery(Long.class);
			var archivedItem = archived.from(PurchaseItemEntity.class);
			archived.select(archivedItem.get("id")).where(
					cb.equal(archivedItem.get("product"), root),
					cb.isTrue(archivedItem.get("purchase").get("archived")));

			Subquery<Long> active = query.subquery(Long.class);
			var activeItem = active.from(PurchaseItemEntity.class);
			active.select(activeItem.get("id")).where(
					cb.equal(activeItem.get("product"), root),
					cb.isFalse(activeItem.get("purchase").get("archived")));

			return cb.and(cb.exists(archived), cb.not(cb.exists(active)));
		};
	}

	public static Specification<ProductEntity> hasIdIn(Collection<Long> ids) {
		return (root, query, cb) -> root.get("id").in(ids);
	}

	public static Specification<ProductEntity> hasId(Long id) {
		return (root, query, cb) -> cb.equal(root.get("id"), id);
	}

}
