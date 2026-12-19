package it.mmzitarosa.guitartortona.repository;

import it.mmzitarosa.guitartortona.entity.PaymentEntity;
import it.mmzitarosa.guitartortona.utils.Constant.Status;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<PaymentEntity, Long> {

	String VISIBLE = "FROM PaymentEntity p LEFT JOIN p.invoice i WHERE p.archived = false AND (i IS NULL OR i.status = :completed)";

	/** Scadenziario: scadenze manuali e rate di fatture completate, per scadenza più vicina */
	@Query(value = "SELECT p " + VISIBLE + " AND (:includePaid = true OR p.paymentDate IS NULL) ORDER BY p.dueDate ASC, p.id ASC",
			countQuery = "SELECT COUNT(p) " + VISIBLE + " AND (:includePaid = true OR p.paymentDate IS NULL)")
	Page<PaymentEntity> findDeadlines(@Param("includePaid") boolean includePaid, @Param("completed") Status completed, Pageable pageable);

	/** Scadenze non pagate fino alla data indicata (per il riepilogo della home) */
	@Query("SELECT p " + VISIBLE + " AND p.paymentDate IS NULL AND p.dueDate <= :until")
	List<PaymentEntity> findUnpaidUntil(@Param("until") LocalDate until, @Param("completed") Status completed);

	Optional<PaymentEntity> findByLedgerEntryId(Long ledgerEntryId);

	List<PaymentEntity> findAllByInvoiceIdOrderByDueDateAscIdAsc(Long invoiceId);

	/** Scadenze manuali archiviate (eliminate), visibili solo agli admin */
	List<PaymentEntity> findAllByInvoiceIsNullAndArchivedTrueOrderByArchivedDateDesc();

}
