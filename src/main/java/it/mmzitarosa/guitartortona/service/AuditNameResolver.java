package it.mmzitarosa.guitartortona.service;

import it.mmzitarosa.guitartortona.entity.AuditLogEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Traduce gli id del registro di audit nei nomi leggibili delle entità (una query per tipo, non per riga). */
@Component @RequiredArgsConstructor
public class AuditNameResolver {

	private record Source(String table, String nameExpression) {}

	private static final Map<String, Source> SOURCES = Map.of(
			"Product", new Source("product", "description"),
			"Brand", new Source("brand", "name"),
			"Category", new Source("category", "name"),
			"Supplier", new Source("supplier", "name"),
			"Customer", new Source("customer", "TRIM(CONCAT(COALESCE(first_name, ''), ' ', COALESCE(last_name, '')))"),
			"IncomingInvoice", new Source("incoming_invoice", "number"),
			"UsedReceipt", new Source("used_receipt", "CONCAT(number, '/', year)"),
			"LedgerEntry", new Source("ledger", "description"));
	// Righe che appartengono a un prodotto: si mostra il nome del prodotto
	private static final Set<String> PRODUCT_ROWS = Set.of("Sale", "PurchaseItem", "StockAdjustment");
	// Campi che contengono l'id di un'altra entità
	private static final Map<String, String> REFERENCE_FIELDS = Map.of("brand", "Brand", "category", "Category");

	private final JdbcTemplate jdbc;

	/** Nome di ogni entità citata dalle righe, indicizzato per tipo e id (assente se l'entità non esiste più). */
	public Names resolve(List<AuditLogEntity> logs) {
		Map<String, Set<Long>> idsByType = new HashMap<>();
		for (AuditLogEntity log : logs) {
			if (PRODUCT_ROWS.contains(log.getEntityType())) addId(idsByType, "Product", log.getProductId());
			else addId(idsByType, log.getEntityType(), log.getEntityId());
			String referenced = referencedType(log);
			if (referenced != null) {
				addId(idsByType, referenced, parseId(log.getOldValue()));
				addId(idsByType, referenced, parseId(log.getNewValue()));
			}
		}
		Map<String, String> names = new HashMap<>();
		idsByType.forEach((type, ids) -> {
			Source source = SOURCES.get(type);
			if (source == null || ids.isEmpty()) return;
			String placeholders = ids.stream().map(id -> "?").collect(Collectors.joining(","));
			jdbc.query("SELECT id, " + source.nameExpression() + " AS name FROM " + source.table() + " WHERE id IN (" + placeholders + ")",
					rs -> { names.put(key(type, rs.getLong("id")), rs.getString("name")); }, ids.toArray());
		});
		return new Names(names);
	}

	public record Names(Map<String, String> byKey) {

		public String of(AuditLogEntity log) {
			if (PRODUCT_ROWS.contains(log.getEntityType())) return byKey.get(key("Product", log.getProductId()));
			return byKey.get(key(log.getEntityType(), log.getEntityId()));
		}

		/** Per i campi che puntano a un'altra entità sostituisce l'id con il nome; altrimenti restituisce il valore com'è. */
		public String value(AuditLogEntity log, String value) {
			return value(log.getField(), value);
		}

		public String value(String field, String value) {
			String referenced = field == null ? null : REFERENCE_FIELDS.get(field);
			Long id = referenced == null ? null : parseId(value);
			return id == null ? value : byKey.getOrDefault(key(referenced, id), value);
		}

	}

	// Map.of non ammette chiavi nulle: le creazioni ed eliminazioni non hanno un campo
	private static String referencedType(AuditLogEntity log) {
		return log.getField() == null ? null : REFERENCE_FIELDS.get(log.getField());
	}

	private static void addId(Map<String, Set<Long>> idsByType, String type, Long id) {
		if (id != null) idsByType.computeIfAbsent(type, t -> new java.util.HashSet<>()).add(id);
	}

	private static Long parseId(String value) {
		try {
			return value == null ? null : Long.valueOf(value);
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private static String key(String type, Long id) {
		return type + ":" + id;
	}

}
