package it.mmzitarosa.guitartortona.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import lombok.ToString.Exclude;

import java.util.ArrayList;
import java.util.List;

@Entity @Table(name = "incoming_invoice")
@Data @ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true)
public class IncomingInvoiceEntity extends PurchaseEntity {

	private String number;

	@ManyToOne @JoinColumn(name = "supplier_id") private SupplierEntity supplier;

	@Exclude @OneToMany(mappedBy = "invoice") @OrderBy("dueDate ASC, id ASC") private List<PaymentEntity> payments = new ArrayList<>();
}
