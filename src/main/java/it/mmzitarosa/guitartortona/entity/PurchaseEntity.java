package it.mmzitarosa.guitartortona.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import lombok.ToString.Exclude;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;


@Entity @Table(name = "purchase")
@Data @ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true)
@Inheritance(strategy = InheritanceType.JOINED)
public abstract class PurchaseEntity extends StatusEntity {

	private LocalDate date;
	private Double amount;
	private String notes;

	@Exclude @OneToMany(mappedBy = "purchase") @OrderBy("id ASC") private List<PurchaseItemEntity> items = new ArrayList<>();

	/**
	 * Regola comune a fatture e ricevute: un documento archiviato è di sola lettura per tutti;
	 * gli utenti modificano solo le bozze, gli admin anche i documenti confermati o registrati.
	 */
	public boolean canBeEditedBy(boolean admin) {
		return !isArchived() && (isDraft() || admin);
	}

	/**
	 * Regola comune a fatture e ricevute: gli utenti archiviano solo le bozze, gli admin qualsiasi documento.
	 */
	public boolean canBeArchivedBy(boolean admin) {
		return isDraft() || admin;
	}

	//TODO: Aggiungere documento allegato
}
