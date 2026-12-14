package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ProductCategory(val wireValue: String, val label: String) {
  HARDWARE("Hardware", "Hardware"),
  ELECTRICAL("Electrical", "Electrical"),
  PACKAGING("Packaging", "Packaging"),
  SUPPLIES("Supplies", "Supplies");

  companion object {
    fun fromString(raw: String?): ProductCategory =
      entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: HARDWARE
  }
}

enum class StockStatus {
  IN_STOCK,
  LOW_STOCK,
  OUT_OF_STOCK,
}

enum class OrderStatus(val wireValue: String, val label: String, val stepIndex: Int) {
  PENDING("PENDING", "Pending", 0),
  CONFIRMED("CONFIRMED", "Confirmed", 1),
  PACKED("PACKED", "Packed", 2),
  SHIPPED("SHIPPED", "Shipped", 3),
  DELIVERED("DELIVERED", "Delivered", 4),
  CANCELLED("CANCELLED", "Cancelled", -1);

  companion object {
    fun fromString(raw: String?): OrderStatus =
      entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: PENDING
  }
}

enum class PaymentMethod(val wireValue: String, val label: String) {
  COD("COD", "Cash on Delivery"),
  UPI("UPI", "UPI / Bank Transfer"),
  CREDIT_KHATA("CREDIT_KHATA", "Trade Credit (Khata)");

  companion object {
    fun fromString(raw: String?): PaymentMethod =
      entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: COD
  }
}

@Keep
@IgnoreExtraProperties
data class Product(
  @DocumentId val id: String = "",
  val sku: String = "",
  val name: String = "",
  val description: String = "",
  val category: String = ProductCategory.HARDWARE.wireValue,
  val unitLabel: String = "",
  val price: Double = 0.0,
  val stockQty: Long = 0L,
  val lowStockThreshold: Long = 10L,
  val imageKey: String = "hardware",
  val imageUrl: String? = null,
  val active: Boolean = true,
  val createdBy: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  val stockStatus: StockStatus
    get() = when {
      stockQty <= 0L -> StockStatus.OUT_OF_STOCK
      stockQty <= lowStockThreshold -> StockStatus.LOW_STOCK
      else -> StockStatus.IN_STOCK
    }

  val parsedCategory: ProductCategory
    get() = ProductCategory.fromString(category)
}

@Keep
@IgnoreExtraProperties
data class OrderLineItem(
  val productId: String = "",
  val sku: String = "",
  val name: String = "",
  val unitLabel: String = "",
  val unitPrice: Double = 0.0,
  val quantity: Long = 0L,
  val lineTotal: Double = 0.0,
)

@Keep
@IgnoreExtraProperties
data class Order(
  @DocumentId val id: String = "",
  val orderNumber: String = "",
  val userId: String = "",
  val customerName: String = "",
  val customerEmail: String = "",
  val customerPhone: String = "",
  val deliveryAddress: String = "",
  val paymentMethod: String = PaymentMethod.COD.wireValue,
  val notes: String? = null,
  val adminNote: String? = null,
  val status: String = OrderStatus.PENDING.wireValue,
  val items: List<OrderLineItem> = emptyList(),
  val itemCount: Long = 0L,
  val totalAmount: Double = 0.0,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  val parsedStatus: OrderStatus
    get() = OrderStatus.fromString(status)

  val parsedPaymentMethod: PaymentMethod
    get() = PaymentMethod.fromString(paymentMethod)
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
  @DocumentId val id: String = "",
  val userId: String = "",
  val displayName: String = "",
  val email: String = "",
  val phone: String? = null,
  val businessName: String? = null,
  val deliveryAddress: String? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

data class CartItem(
  val product: Product,
  val quantity: Int,
) {
  val lineTotal: Double
    get() = product.price * quantity
}
