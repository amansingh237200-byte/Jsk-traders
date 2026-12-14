package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.CartItem
import com.example.data.model.Order
import com.example.data.model.OrderStatus
import com.example.data.model.PaymentMethod
import com.example.data.model.Product
import com.example.data.model.ProductCategory
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.random.Random

class JskRepository(
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth = Firebase.auth,
) {
  constructor(context: Context) : this(
    FirebaseFirestore.getInstance(
      context.applicationContext.getString(R.string.firestore_database_id)
    )
  )

  private fun requireUserId(): String =
    auth.currentUser?.uid
      ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

  fun observeProducts(): Flow<List<Product>> = flow {
    val uid = requireUserId()
    emitAll(
      db.collection("products")
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(
            Product::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          ).sortedWith(compareBy<Product> { !it.active }.thenBy { it.category }.thenBy { it.name })
        }
        .catch { error ->
          logStreamErrorIfActive(error, uid, OperationType.LIST, "products")
          throw error
        }
    )
  }

  fun observeMyOrders(userId: String): Flow<List<Order>> = flow {
    val uid = requireUserId()
    check(uid == userId) { "Signed-in user mismatch for order stream." }
    emitAll(
      db.collection("orders")
        .whereEqualTo("userId", userId)
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(
            Order::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          ).sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        }
        .catch { error ->
          logStreamErrorIfActive(error, uid, OperationType.LIST, "orders")
          throw error
        }
    )
  }

  fun observeAllOrders(): Flow<List<Order>> = flow {
    val uid = requireUserId()
    emitAll(
      db.collection("orders")
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(
            Order::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          ).sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        }
        .catch { error ->
          logStreamErrorIfActive(error, uid, OperationType.LIST, "orders")
          throw error
        }
    )
  }

  fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
    val uid = requireUserId()
    check(uid == userId) { "Signed-in user mismatch for profile stream." }
    val path = "users/$userId"
    emitAll(
      db.collection("users").document(userId)
        .snapshots()
        .map { snapshot ->
          if (snapshot.exists()) {
            snapshot.toObject(
              UserProfile::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )
          } else {
            null
          }
        }
        .catch { error ->
          logStreamErrorIfActive(error, uid, OperationType.GET, path)
          throw error
        }
    )
  }

  suspend fun checkIsAdmin(user: FirebaseUser): Boolean {
    val email = user.email?.trim()
    if (user.isEmailVerified && email.equals(BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true)) {
      return true
    }
    return try {
      db.collection("admins").document(user.uid).get().await().exists()
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      false
    }
  }

  suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> {
    val path = "users/${user.uid}"
    return try {
      val uid = requireUserId()
      check(uid == user.uid) { "User changed during profile sync." }
      val docRef = db.collection("users").document(uid)
      val existing = docRef.get().await()
      if (!existing.exists()) {
        val displayName = (user.displayName?.takeIf { it.isNotBlank() } ?: "JSK Customer")
          .take(80)
        val email = (user.email?.takeIf { it.isNotBlank() } ?: "customer@jsktraders.local")
          .take(120)
        val payload = mapOf(
          "userId" to uid,
          "displayName" to displayName,
          "email" to email,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
        docRef.set(payload).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  suspend fun updateUserProfile(
    displayName: String,
    phone: String,
    businessName: String,
    deliveryAddress: String,
  ): Result<Unit> {
    var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
    return try {
      val uid = requireUserId()
      val cleanName = displayName.trim().take(80)
      require(cleanName.isNotEmpty()) { "Display name cannot be empty." }
      val docRef = db.collection("users").document(uid)
      path = docRef.path
      val payload = mapOf(
        "displayName" to cleanName,
        "phone" to phone.trim().take(24),
        "businessName" to businessName.trim().take(100),
        "deliveryAddress" to deliveryAddress.trim().take(250),
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      docRef.update(payload).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun placeOrder(
    cartItems: List<CartItem>,
    customerName: String,
    customerEmail: String,
    customerPhone: String,
    deliveryAddress: String,
    paymentMethod: PaymentMethod,
    notes: String,
  ): Result<String> {
    var path = "orders"
    return try {
      val uid = requireUserId()
      require(cartItems.isNotEmpty()) { "Cart cannot be empty." }
      require(cartItems.size <= 25) { "Maximum 25 distinct products per order." }

      val cleanName = customerName.trim().take(80)
      val cleanEmail = customerEmail.trim().take(120)
      val cleanPhone = customerPhone.trim().take(24)
      val cleanAddress = deliveryAddress.trim().take(250)
      val cleanNotes = notes.trim().take(300)

      require(cleanName.isNotEmpty()) { "Please enter a recipient name." }
      require(cleanEmail.length >= 3) { "Valid account email is required." }
      require(cleanPhone.length >= 5) { "Please enter a valid contact phone number (min 5 characters)." }
      require(cleanAddress.length >= 5) { "Please enter a complete delivery address." }

      val orderRef = db.collection("orders").document()
      path = orderRef.path
      val orderNumber = "JSK-${1000 + Random.nextInt(9000)}"

      db.runTransaction { transaction ->
        // 1. Read all product snapshots first
        val productSnapshots = cartItems.map { cartItem ->
          val prodRef = db.collection("products").document(cartItem.product.id)
          val snapshot = transaction.get(prodRef)
          Triple(cartItem, prodRef, snapshot)
        }

        val lineItems = mutableListOf<Map<String, Any>>()
        var totalUnits = 0L
        var grandTotal = 0.0

        // 2. Validate availability and prepare decrements
        val pendingUpdates = mutableListOf<Pair<com.google.firebase.firestore.DocumentReference, Long>>()
        for ((cartItem, prodRef, snapshot) in productSnapshots) {
          if (!snapshot.exists()) {
            throw IllegalStateException("${cartItem.product.name} is no longer available.")
          }
          val isActive = snapshot.getBoolean("active") ?: true
          if (!isActive) {
            throw IllegalStateException("${cartItem.product.name} is currently unavailable.")
          }
          val currentStock = snapshot.getLong("stockQty") ?: 0L
          val qty = cartItem.quantity.toLong()
          if (qty <= 0L) {
            throw IllegalArgumentException("Invalid quantity for ${cartItem.product.name}.")
          }
          if (currentStock < qty) {
            throw IllegalStateException(
              "Insufficient stock for ${cartItem.product.name} ($currentStock left)."
            )
          }
          val price = snapshot.getDouble("price") ?: cartItem.product.price
          val lineTotal = price * qty
          totalUnits += qty
          grandTotal += lineTotal

          lineItems.add(
            mapOf(
              "productId" to snapshot.id,
              "sku" to (snapshot.getString("sku") ?: cartItem.product.sku),
              "name" to (snapshot.getString("name") ?: cartItem.product.name),
              "unitLabel" to (snapshot.getString("unitLabel") ?: cartItem.product.unitLabel),
              "unitPrice" to price,
              "quantity" to qty,
              "lineTotal" to lineTotal,
            )
          )
          pendingUpdates.add(prodRef to (currentStock - qty))
        }

        require(totalUnits in 1L..10000L) { "Order unit total out of allowed bounds." }
        require(grandTotal > 0.0) { "Order total must be positive." }

        // 3. Execute writes after all reads
        for ((prodRef, newStock) in pendingUpdates) {
          transaction.update(
            prodRef,
            mapOf(
              "stockQty" to newStock,
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          )
        }

        val orderPayload = buildMap<String, Any?> {
          put("orderNumber", orderNumber)
          put("userId", uid)
          put("customerName", cleanName)
          put("customerEmail", cleanEmail)
          put("customerPhone", cleanPhone)
          put("deliveryAddress", cleanAddress)
          put("paymentMethod", paymentMethod.wireValue)
          if (cleanNotes.isNotEmpty()) {
            put("notes", cleanNotes)
          }
          put("status", OrderStatus.PENDING.wireValue)
          put("items", lineItems)
          put("itemCount", totalUnits)
          put("totalAmount", grandTotal)
          put("createdAt", FieldValue.serverTimestamp())
          put("updatedAt", FieldValue.serverTimestamp())
        }.filterValues { it != null }

        transaction.set(orderRef, orderPayload)
        orderNumber
      }.await()

      // Best-effort profile update for next checkout convenience
      try {
        db.collection("users").document(uid).update(
          mapOf(
            "displayName" to cleanName,
            "phone" to cleanPhone,
            "deliveryAddress" to cleanAddress,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        ).await()
      } catch (_: Exception) {
        // Non-blocking convenience save
      }

      Result.success(orderNumber)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun cancelMyOrder(orderId: String): Result<Unit> {
    val path = "orders/$orderId"
    return try {
      requireUserId()
      require(orderId.isNotBlank()) { "Order ID cannot be blank." }
      db.collection("orders").document(orderId).update(
        mapOf(
          "status" to OrderStatus.CANCELLED.wireValue,
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      ).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun updateOrderStatus(
    orderId: String,
    newStatus: OrderStatus,
    adminNote: String,
    restoreStockOnCancel: Boolean,
  ): Result<Unit> {
    val path = "orders/$orderId"
    return try {
      requireUserId()
      require(orderId.isNotBlank()) { "Order ID cannot be blank." }
      val cleanAdminNote = adminNote.trim().take(300)
      val orderRef = db.collection("orders").document(orderId)

      if (newStatus == OrderStatus.CANCELLED && restoreStockOnCancel) {
        db.runTransaction { tx ->
          val orderSnap = tx.get(orderRef)
          val currentOrder = orderSnap.toObject(Order::class.java)
            ?: throw IllegalStateException("Order not found.")
          val previousStatus = currentOrder.parsedStatus

          val productSnaps = if (previousStatus != OrderStatus.CANCELLED) {
            currentOrder.items.mapNotNull { item ->
              if (item.productId.isBlank()) null
              else {
                val pRef = db.collection("products").document(item.productId)
                Triple(item, pRef, tx.get(pRef))
              }
            }
          } else {
            emptyList()
          }

          for ((item, pRef, pSnap) in productSnaps) {
            if (pSnap.exists()) {
              val currStock = pSnap.getLong("stockQty") ?: 0L
              tx.update(
                pRef,
                mapOf(
                  "stockQty" to (currStock + item.quantity).coerceAtMost(1000000L),
                  "updatedAt" to FieldValue.serverTimestamp(),
                )
              )
            }
          }

          val updates = buildMap<String, Any> {
            put("status", newStatus.wireValue)
            if (cleanAdminNote.isNotEmpty()) {
              put("adminNote", cleanAdminNote)
            }
            put("updatedAt", FieldValue.serverTimestamp())
          }
          tx.update(orderRef, updates)
        }.await()
      } else {
        val updates = buildMap<String, Any> {
          put("status", newStatus.wireValue)
          if (cleanAdminNote.isNotEmpty()) {
            put("adminNote", cleanAdminNote)
          }
          put("updatedAt", FieldValue.serverTimestamp())
        }
        orderRef.update(updates).await()
      }

      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun upsertProduct(
    existingProductId: String?,
    sku: String,
    name: String,
    description: String,
    category: ProductCategory,
    unitLabel: String,
    price: Double,
    stockQty: Long,
    lowStockThreshold: Long,
    imageKey: String,
    active: Boolean,
  ): Result<Unit> {
    var path = "products"
    return try {
      val uid = requireUserId()
      val cleanSku = sku.trim().uppercase().take(32)
      val cleanName = name.trim().take(100)
      val cleanDesc = description.trim().take(400)
      val cleanUnit = unitLabel.trim().take(40)
      val cleanImageKey = imageKey.trim().ifBlank { category.wireValue.lowercase() }.take(60)

      require(cleanSku.length >= 2) { "SKU must be at least 2 characters." }
      require(cleanName.length >= 2) { "Product name must be at least 2 characters." }
      require(cleanUnit.isNotEmpty()) { "Unit label is required (e.g., Box of 20)." }
      require(price > 0.0 && price <= 10000000.0) { "Price must be greater than 0." }
      require(stockQty in 0L..1000000L) { "Stock quantity must be 0 or greater." }
      require(lowStockThreshold in 0L..10000L) { "Low stock threshold out of range." }

      if (existingProductId.isNullOrBlank()) {
        val docRef = db.collection("products").document()
        path = docRef.path
        val payload = mapOf(
          "sku" to cleanSku,
          "name" to cleanName,
          "description" to cleanDesc,
          "category" to category.wireValue,
          "unitLabel" to cleanUnit,
          "price" to price,
          "stockQty" to stockQty,
          "lowStockThreshold" to lowStockThreshold,
          "imageKey" to cleanImageKey,
          "active" to active,
          "createdBy" to uid,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
        docRef.set(payload).await()
      } else {
        val docRef = db.collection("products").document(existingProductId)
        path = docRef.path
        val payload = mapOf(
          "sku" to cleanSku,
          "name" to cleanName,
          "description" to cleanDesc,
          "category" to category.wireValue,
          "unitLabel" to cleanUnit,
          "price" to price,
          "stockQty" to stockQty,
          "lowStockThreshold" to lowStockThreshold,
          "imageKey" to cleanImageKey,
          "active" to active,
          "updatedAt" to FieldValue.serverTimestamp(),
        )
        docRef.update(payload).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  suspend fun adjustProductStock(productId: String, newStockQty: Long): Result<Unit> {
    val path = "products/$productId"
    return try {
      requireUserId()
      require(productId.isNotBlank()) { "Product ID is required." }
      val clamped = newStockQty.coerceIn(0L, 1000000L)
      db.collection("products").document(productId).update(
        mapOf(
          "stockQty" to clamped,
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      ).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun seedStarterCatalogIfEmpty(): Result<Unit> {
    val path = "products"
    return try {
      val uid = requireUserId()
      val existing = db.collection("products").limit(1).get().await()
      if (!existing.isEmpty) return Result.success(Unit)

      val starterItems = listOf(
        StarterSeed(
          id = "jsk_prod_001",
          sku = "JSK-HW-101",
          name = "Chrome Vanadium Wrench Set (12-Pc)",
          description = "Drop-forged industrial metric combination spanners (8mm-22mm) with corrosion-resistant satin finish.",
          category = ProductCategory.HARDWARE.wireValue,
          unitLabel = "12-Pc Box",
          price = 1450.0,
          stockQty = 42L,
          lowStockThreshold = 10L,
          imageKey = "hardware",
        ),
        StarterSeed(
          id = "jsk_prod_002",
          sku = "JSK-HW-104",
          name = "SS304 Hex Bolts & Nut Assortment M10",
          description = "High-tensile stainless steel hex bolts with matching lock nuts and flat washers for structural assembly.",
          category = ProductCategory.HARDWARE.wireValue,
          unitLabel = "Box of 100",
          price = 890.0,
          stockQty = 8L,
          lowStockThreshold = 10L,
          imageKey = "hardware",
        ),
        StarterSeed(
          id = "jsk_prod_003",
          sku = "JSK-HW-109",
          name = "Heavy-Duty Brass Padlock 50mm",
          description = "Hardened steel shackle weatherproof security padlock with 3 precision brass keys for shutters & warehouses.",
          category = ProductCategory.HARDWARE.wireValue,
          unitLabel = "Pack of 6",
          price = 1980.0,
          stockQty = 26L,
          lowStockThreshold = 8L,
          imageKey = "hardware",
        ),
        StarterSeed(
          id = "jsk_prod_004",
          sku = "JSK-EL-201",
          name = "FR-PVC Insulated Copper Wire 2.5 sqmm",
          description = "99.97% pure electrolytic copper flame-retardant house & industrial wiring coil, IS-694 certified.",
          category = ProductCategory.ELECTRICAL.wireValue,
          unitLabel = "90m Coil",
          price = 2650.0,
          stockQty = 35L,
          lowStockThreshold = 10L,
          imageKey = "electrical",
        ),
        StarterSeed(
          id = "jsk_prod_005",
          sku = "JSK-EL-206",
          name = "32A Double-Pole MCB Circuit Breaker",
          description = "DIN-rail mount C-curve miniature circuit breaker with 10kA breaking capacity and trip indicator.",
          category = ProductCategory.ELECTRICAL.wireValue,
          unitLabel = "Box of 6",
          price = 1740.0,
          stockQty = 5L,
          lowStockThreshold = 10L,
          imageKey = "electrical",
        ),
        StarterSeed(
          id = "jsk_prod_006",
          sku = "JSK-EL-212",
          name = "18W Commercial LED Panel Light (6500K)",
          description = "Slim recessed cool-daylight aluminum housing LED panel with surge-protected constant-current driver.",
          category = ProductCategory.ELECTRICAL.wireValue,
          unitLabel = "Carton of 10",
          price = 3200.0,
          stockQty = 0L,
          lowStockThreshold = 6L,
          imageKey = "electrical",
        ),
        StarterSeed(
          id = "jsk_prod_007",
          sku = "JSK-PK-301",
          name = "5-Ply Heavy Duty Corrugated Cartons",
          description = "18x14x12 inch kraft corrugated dispatch boxes engineered for heavy wholesale & e-commerce transit.",
          category = ProductCategory.PACKAGING.wireValue,
          unitLabel = "Bundle of 25",
          price = 1125.0,
          stockQty = 64L,
          lowStockThreshold = 15L,
          imageKey = "packaging",
        ),
        StarterSeed(
          id = "jsk_prod_008",
          sku = "JSK-PK-308",
          name = "BOPP Packaging Tape & Stretch Wrap Combo",
          description = "6 rolls of 48mm high-tack brown BOPP tape paired with 2 industrial 18-inch LLDPE pallet stretch film rolls.",
          category = ProductCategory.PACKAGING.wireValue,
          unitLabel = "Combo Pack",
          price = 960.0,
          stockQty = 19L,
          lowStockThreshold = 10L,
          imageKey = "packaging",
        ),
        StarterSeed(
          id = "jsk_prod_009",
          sku = "JSK-SP-402",
          name = "Warehouse Safety Gloves & Vest Kit",
          description = "High-visibility reflective mesh vests and nitrile-coated grip work gloves for loading bay teams.",
          category = ProductCategory.SUPPLIES.wireValue,
          unitLabel = "10-Set Kit",
          price = 1580.0,
          stockQty = 14L,
          lowStockThreshold = 8L,
          imageKey = "supplies",
        ),
      )

      val batch = db.batch()
      for (item in starterItems) {
        val docRef = db.collection("products").document(item.id)
        batch.set(
          docRef,
          mapOf(
            "sku" to item.sku,
            "name" to item.name,
            "description" to item.description,
            "category" to item.category,
            "unitLabel" to item.unitLabel,
            "price" to item.price,
            "stockQty" to item.stockQty,
            "lowStockThreshold" to item.lowStockThreshold,
            "imageKey" to item.imageKey,
            "active" to true,
            "createdBy" to uid,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
      }
      batch.commit().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  private fun logStreamErrorIfActive(
    error: Throwable,
    uid: String,
    operationType: OperationType,
    path: String,
  ) {
    val firestoreError = generateSequence(error) { it.cause }
      .filterIsInstance<FirebaseFirestoreException>()
      .firstOrNull()
    if (firestoreError == null && error is CancellationException) return
    val exceptionToLog = firestoreError ?: (error as? Exception)
    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
      handleFirestoreError(exceptionToLog, operationType, path)
    }
  }

  private data class StarterSeed(
    val id: String,
    val sku: String,
    val name: String,
    val description: String,
    val category: String,
    val unitLabel: String,
    val price: Double,
    val stockQty: Long,
    val lowStockThreshold: Long,
    val imageKey: String,
  )

  companion object {
    const val BOOTSTRAPPED_ADMIN_EMAIL = "amansingh237200@gmail.com"
  }
}
